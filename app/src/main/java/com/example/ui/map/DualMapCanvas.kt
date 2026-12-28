package com.example.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AlertPoint
import com.example.model.AlertType
import com.example.model.CameraBoundsTarget
import com.example.model.CameraFocusTarget
import com.example.model.DrivingTelemetry
import com.example.model.GeoCoordinate
import com.example.model.NavigationRoute
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

@Composable
fun OsmNavigationMap(
    telemetry: DrivingTelemetry,
    alertPoints: List<AlertPoint>,
    activeRoute: NavigationRoute?,
    pinnedDestination: GeoCoordinate?,
    pinnedDestinationName: String?,
    radiusMultiplier: Float,
    darkMapEnabled: Boolean,
    followVehicle: Boolean,
    cameraFocusTarget: CameraFocusTarget?,
    cameraBoundsTarget: CameraBoundsTarget?,
    onSelectPoint: (AlertPoint) -> Unit,
    onMapLongPress: (GeoCoordinate) -> Unit,
    onMapSingleTap: () -> Unit,
    onUserDragMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnLongPress = rememberUpdatedState(onMapLongPress)
    val currentOnSingleTap = rememberUpdatedState(onMapSingleTap)
    val currentOnUserDrag = rememberUpdatedState(onUserDragMap)
    val currentOnSelectPoint = rememberUpdatedState(onSelectPoint)

    remember(context) {
        val config = Configuration.getInstance()
        config.userAgentValue = context.packageName
        config.osmdroidBasePath = File(context.cacheDir, "osmdroid")
        config.osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        true
    }

    val mapEventsOverlay = remember {
        MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                currentOnSingleTap.value()
                return false
            }

            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p != null) {
                    currentOnLongPress.value(GeoCoordinate(p.latitude, p.longitude))
                    return true
                }
                return false
            }
        })
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(16.0)
            controller.setCenter(
                GeoPoint(telemetry.coordinate.lat, telemetry.coordinate.lng)
            )
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    if (event != null && (event.x != 0 || event.y != 0)) {
                        currentOnUserDrag.value()
                    }
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean = false
            })
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    LaunchedEffect(cameraFocusTarget?.requestId) {
        val target = cameraFocusTarget ?: return@LaunchedEffect
        mapView.controller.animateTo(
            GeoPoint(target.coordinate.lat, target.coordinate.lng),
            target.zoom.toDouble(),
            550L
        )
    }

    LaunchedEffect(cameraBoundsTarget?.requestId) {
        val boundsPoints = cameraBoundsTarget?.points ?: return@LaunchedEffect
        if (boundsPoints.size >= 2) {
            val geoPoints = boundsPoints.map { GeoPoint(it.lat, it.lng) }
            val bbox = BoundingBox.fromGeoPointsSafe(geoPoints)
            val paddingPx = (68 * context.resources.displayMetrics.density).toInt()
            mapView.post {
                if (mapView.width > 0 && mapView.height > 0) {
                    mapView.zoomToBoundingBox(bbox, true, paddingPx)
                }
            }
        }
    }

    LaunchedEffect(telemetry.coordinate, followVehicle) {
        if (followVehicle) {
            mapView.controller.animateTo(
                GeoPoint(telemetry.coordinate.lat, telemetry.coordinate.lng)
            )
        }
    }

    val pinCache = remember(context) { mutableMapOf<String, Drawable>() }
    val vehicleDrawable = remember(context) { createVehiclePuckDrawable(context) }
    val destinationDrawable = remember(context) { createDestinationPinDrawable(context) }

    AndroidView(
        factory = { mapView },
        modifier = modifier.fillMaxSize(),
        update = { view ->
            view.overlayManager.tilesOverlay.setColorFilter(
                if (darkMapEnabled) TilesOverlay.INVERT_COLORS else null
            )

            view.overlays.clear()
            // 0. Base gesture overlay for long-press destination pinning
            view.overlays.add(mapEventsOverlay)

            val corridorIds = activeRoute?.corridorAlertIds.orEmpty()
            val hasRoute = activeRoute != null

            // 1. Alert radius rings (corridor alerts highlighted strongly)
            alertPoints.forEach { point ->
                val onCorridor = point.id in corridorIds
                val alphaFill = when {
                    !hasRoute -> 38
                    onCorridor -> 56
                    else -> 18
                }
                val alphaStroke = when {
                    !hasRoute -> 175
                    onCorridor -> 235
                    else -> 80
                }
                val fillColor = when (point.type) {
                    AlertType.SPEED_CAMERA -> AndroidColor.argb(alphaFill, 229, 57, 53)
                    AlertType.NO_STOPPING -> AndroidColor.argb(alphaFill, 255, 160, 0)
                    AlertType.SPEED_ZONE -> AndroidColor.argb(alphaFill, 41, 121, 255)
                }
                val strokeColor = when (point.type) {
                    AlertType.SPEED_CAMERA -> AndroidColor.argb(alphaStroke, 255, 59, 48)
                    AlertType.NO_STOPPING -> AndroidColor.argb(alphaStroke, 255, 179, 0)
                    AlertType.SPEED_ZONE -> AndroidColor.argb(alphaStroke, 41, 121, 255)
                }

                val circle = Polygon(view).apply {
                    points = Polygon.pointsAsCircle(
                        GeoPoint(point.lat, point.lng),
                        (point.alertRadiusMeters * radiusMultiplier).toDouble()
                    )
                    fillPaint.color = fillColor
                    outlinePaint.color = strokeColor
                    outlinePaint.strokeWidth = if (onCorridor) 5f else 3f
                }
                view.overlays.add(circle)
            }

            // 2. OSRM Real Route Polyline (outer dark casing + bright electric blue + cyan core)
            if (activeRoute != null && activeRoute.polylinePoints.size >= 2) {
                val geoPts = activeRoute.polylinePoints.map { GeoPoint(it.lat, it.lng) }

                val routeCasing = Polyline(view).apply {
                    setPoints(geoPts)
                    outlinePaint.color = AndroidColor.argb(215, 10, 20, 42)
                    outlinePaint.strokeWidth = 22f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                val routePrimary = Polyline(view).apply {
                    setPoints(geoPts)
                    outlinePaint.color = AndroidColor.parseColor("#2979FF")
                    outlinePaint.strokeWidth = 14f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                val routeHighlight = Polyline(view).apply {
                    setPoints(geoPts)
                    outlinePaint.color = AndroidColor.argb(145, 0, 229, 255)
                    outlinePaint.strokeWidth = 5f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                view.overlays.add(routeCasing)
                view.overlays.add(routePrimary)
                view.overlays.add(routeHighlight)
            }

            // 3. Alert Markers
            alertPoints.forEach { point ->
                val onCorridor = point.id in corridorIds
                val cacheKey = "${point.type.name}_${point.speedLimitKmh}_$onCorridor"
                val pinIcon = pinCache.getOrPut(cacheKey) {
                    createAlertPinDrawable(
                        context = context,
                        type = point.type,
                        speedLimitKmh = point.speedLimitKmh,
                        highlighted = onCorridor
                    )
                }

                val marker = Marker(view).apply {
                    position = GeoPoint(point.lat, point.lng)
                    title = point.type.defaultTitle
                    snippet = "${point.name} • Tối đa ${point.speedLimitKmh} km/h"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = pinIcon
                    alpha = if (hasRoute && !onCorridor) 0.58f else 1f
                    setOnMarkerClickListener { _, _ ->
                        currentOnSelectPoint.value(point)
                        true
                    }
                }
                view.overlays.add(marker)
            }

            // 4. Destination Pin Marker
            val destCoord = activeRoute?.destination ?: pinnedDestination
            if (destCoord != null) {
                val destMarker = Marker(view).apply {
                    position = GeoPoint(destCoord.lat, destCoord.lng)
                    title = activeRoute?.destinationName ?: pinnedDestinationName ?: "Điểm đến"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = destinationDrawable
                    setInfoWindow(null)
                }
                view.overlays.add(destMarker)
            }

            // 5. Live Vehicle Position & Heading Puck
            val vehicleMarker = Marker(view).apply {
                position = GeoPoint(telemetry.coordinate.lat, telemetry.coordinate.lng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = vehicleDrawable
                rotation = -telemetry.bearing
                setInfoWindow(null)
            }
            view.overlays.add(vehicleMarker)

            view.invalidate()
        }
    )
}

private fun createAlertPinDrawable(
    context: Context,
    type: AlertType,
    speedLimitKmh: Int,
    highlighted: Boolean
): Drawable {
    val density = context.resources.displayMetrics.density
    val scale = if (highlighted) 1.15f else 1.0f
    val width = (38 * density * scale).toInt()
    val height = (46 * density * scale).toInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val badgeColor = when (type) {
        AlertType.SPEED_CAMERA -> AndroidColor.parseColor("#E53935")
        AlertType.NO_STOPPING -> AndroidColor.parseColor("#FB8C00")
        AlertType.SPEED_ZONE -> AndroidColor.parseColor("#1E88E5")
    }
    val glyph = when (type) {
        AlertType.SPEED_CAMERA -> "CAM"
        AlertType.NO_STOPPING -> "X"
        AlertType.SPEED_ZONE -> speedLimitKmh.toString()
    }

    val cx = width / 2f
    val radius = 15.5f * density * scale
    val cy = radius + 2f * density

    val pointerPath = Path().apply {
        moveTo(cx - 7f * density * scale, cy + radius * 0.65f)
        lineTo(cx + 7f * density * scale, cy + radius * 0.65f)
        lineTo(cx, height - 2f * density)
        close()
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = badgeColor
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (highlighted) AndroidColor.parseColor("#00E5FF") else AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = (if (highlighted) 3.2f else 2.4f) * density
    }

    canvas.drawPath(pointerPath, fillPaint)
    canvas.drawCircle(cx, cy, radius, fillPaint)
    canvas.drawCircle(cx, cy, radius - 1f * density, strokePaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = (if (type == AlertType.SPEED_CAMERA) 8.5f else 12.0f) * density * scale
    }
    val textOffset = (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(glyph, cx, cy - textOffset, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createDestinationPinDrawable(context: Context): Drawable {
    val density = context.resources.displayMetrics.density
    val width = (44 * density).toInt()
    val height = (54 * density).toInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val cx = width / 2f
    val radius = 16.5f * density
    val cy = radius + 3f * density

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(90, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawOval(
        cx - 10f * density,
        height - 7f * density,
        cx + 10f * density,
        height - 1f * density,
        shadowPaint
    )

    val pinBody = Path().apply {
        moveTo(cx - radius * 0.72f, cy + radius * 0.55f)
        lineTo(cx + radius * 0.72f, cy + radius * 0.55f)
        lineTo(cx, height - 4f * density)
        close()
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#00E676")
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    val innerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0A0F1A")
        style = Paint.Style.FILL
    }

    canvas.drawPath(pinBody, fillPaint)
    canvas.drawCircle(cx, cy, radius, fillPaint)
    canvas.drawCircle(cx, cy, radius - 1.2f * density, borderPaint)
    canvas.drawCircle(cx, cy, 6.2f * density, innerDotPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createVehiclePuckDrawable(context: Context): Drawable {
    val density = context.resources.displayMetrics.density
    val size = (42 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(72, 0, 229, 255)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 19f * density, haloPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 12.5f * density, ringPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0284C7")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 9.8f * density, corePaint)

    val arrow = Path().apply {
        moveTo(cx, cy - 6.8f * density)
        lineTo(cx + 5.2f * density, cy + 4.8f * density)
        lineTo(cx, cy + 2.2f * density)
        lineTo(cx - 5.2f * density, cy + 4.8f * density)
        close()
    }
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrow, arrowPaint)

    return BitmapDrawable(context.resources, bitmap)
}
