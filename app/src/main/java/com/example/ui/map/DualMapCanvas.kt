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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AlertPoint
import com.example.model.AlertType
import com.example.model.CameraFocusTarget
import com.example.model.DrivingTelemetry
import com.example.model.RouteOverlayState
import com.example.ui.theme.AlertCameraRed
import com.example.ui.theme.AlertNoStopAmber
import com.example.ui.theme.AlertSpeedAzure
import com.example.ui.theme.NavRouteBlue
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker as OsmMarker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline as OsmPolyline
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

@Composable
fun DualMapCanvas(
    useGoogleMaps: Boolean,
    telemetry: DrivingTelemetry,
    alertPoints: List<AlertPoint>,
    routeState: RouteOverlayState,
    radiusMultiplier: Float,
    darkMapEnabled: Boolean,
    hasLocationPermission: Boolean,
    followVehicle: Boolean,
    cameraFocusTarget: CameraFocusTarget?,
    isInPipMode: Boolean,
    onSelectPoint: (AlertPoint) -> Unit,
    onUserDragMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (useGoogleMaps) {
        GoogleMapSurface(
            telemetry = telemetry,
            alertPoints = alertPoints,
            routeState = routeState,
            radiusMultiplier = radiusMultiplier,
            darkMapEnabled = darkMapEnabled,
            hasLocationPermission = hasLocationPermission,
            followVehicle = followVehicle,
            cameraFocusTarget = cameraFocusTarget,
            isInPipMode = isInPipMode,
            onSelectPoint = onSelectPoint,
            modifier = modifier
        )
    } else {
        OsmMapSurface(
            telemetry = telemetry,
            alertPoints = alertPoints,
            routeState = routeState,
            radiusMultiplier = radiusMultiplier,
            darkMapEnabled = darkMapEnabled,
            followVehicle = followVehicle,
            cameraFocusTarget = cameraFocusTarget,
            onSelectPoint = onSelectPoint,
            onUserDragMap = onUserDragMap,
            modifier = modifier
        )
    }
}

@Composable
private fun GoogleMapSurface(
    telemetry: DrivingTelemetry,
    alertPoints: List<AlertPoint>,
    routeState: RouteOverlayState,
    radiusMultiplier: Float,
    darkMapEnabled: Boolean,
    hasLocationPermission: Boolean,
    followVehicle: Boolean,
    cameraFocusTarget: CameraFocusTarget?,
    isInPipMode: Boolean,
    onSelectPoint: (AlertPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.Builder()
            .target(LatLng(telemetry.coordinate.lat, telemetry.coordinate.lng))
            .zoom(16f)
            .tilt(45f)
            .build()
    }

    LaunchedEffect(telemetry.coordinate, telemetry.bearing, followVehicle) {
        if (followVehicle) {
            val camPos = CameraPosition.Builder()
                .target(LatLng(telemetry.coordinate.lat, telemetry.coordinate.lng))
                .zoom(if (isInPipMode) 16.5f else 17f)
                .bearing(telemetry.bearing)
                .tilt(45f)
                .build()
            cameraPositionState.animate(
                update = CameraUpdateFactory.newCameraPosition(camPos),
                durationMs = 450
            )
        }
    }

    LaunchedEffect(cameraFocusTarget?.requestId) {
        val target = cameraFocusTarget ?: return@LaunchedEffect
        val camPos = CameraPosition.Builder()
            .target(LatLng(target.coordinate.lat, target.coordinate.lng))
            .zoom(target.zoom)
            .bearing(target.bearing)
            .tilt(35f)
            .build()
        cameraPositionState.animate(
            update = CameraUpdateFactory.newCameraPosition(camPos),
            durationMs = 600
        )
    }

    val mapStyleOptions = remember(darkMapEnabled) {
        if (darkMapEnabled) MapStyleOptions(DARK_GOOGLE_MAP_STYLE_JSON) else null
    }

    GoogleMap(
        modifier = modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            isMyLocationEnabled = hasLocationPermission && !telemetry.isSimulated,
            isTrafficEnabled = true,
            mapStyleOptions = mapStyleOptions
        ),
        uiSettings = MapUiSettings(
            compassEnabled = !isInPipMode,
            myLocationButtonEnabled = false,
            zoomControlsEnabled = false,
            mapToolbarEnabled = false
        )
    ) {
        alertPoints.forEach { point ->
            key(point.id) {
                val position = LatLng(point.lat, point.lng)
                val hue = when (point.type) {
                    AlertType.SPEED_CAMERA -> BitmapDescriptorFactory.HUE_RED
                    AlertType.NO_STOPPING -> BitmapDescriptorFactory.HUE_ORANGE
                    AlertType.SPEED_ZONE -> BitmapDescriptorFactory.HUE_AZURE
                }
                val ringColor = when (point.type) {
                    AlertType.SPEED_CAMERA -> AlertCameraRed
                    AlertType.NO_STOPPING -> AlertNoStopAmber
                    AlertType.SPEED_ZONE -> AlertSpeedAzure
                }

                Circle(
                    center = position,
                    radius = (point.alertRadiusMeters * radiusMultiplier).toDouble(),
                    fillColor = ringColor.copy(alpha = 0.14f),
                    strokeColor = ringColor.copy(alpha = 0.55f),
                    strokeWidth = 3f
                )

                Marker(
                    state = remember(point.id) { MarkerState(position = position) },
                    title = point.type.defaultTitle,
                    snippet = "${point.name} • Tối đa ${point.speedLimitKmh} km/h",
                    icon = BitmapDescriptorFactory.defaultMarker(hue),
                    onClick = {
                        onSelectPoint(point)
                        false
                    }
                )
            }
        }

        if (routeState.isVisible && routeState.waypoints.size >= 2) {
            Polyline(
                points = routeState.waypoints.map { LatLng(it.lat, it.lng) },
                color = NavRouteBlue,
                width = 14f
            )
        }

        if (telemetry.isSimulated) {
            Marker(
                state = MarkerState(
                    position = LatLng(telemetry.coordinate.lat, telemetry.coordinate.lng)
                ),
                title = "Vị trí mô phỏng",
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_CYAN)
            )
        }
    }
}

@Composable
private fun OsmMapSurface(
    telemetry: DrivingTelemetry,
    alertPoints: List<AlertPoint>,
    routeState: RouteOverlayState,
    radiusMultiplier: Float,
    darkMapEnabled: Boolean,
    followVehicle: Boolean,
    cameraFocusTarget: CameraFocusTarget?,
    onSelectPoint: (AlertPoint) -> Unit,
    onUserDragMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember(context) {
        val config = Configuration.getInstance()
        config.userAgentValue = context.packageName
        config.osmdroidBasePath = File(context.cacheDir, "osmdroid")
        config.osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        true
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
                        onUserDragMap()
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

    LaunchedEffect(telemetry.coordinate, followVehicle) {
        if (followVehicle) {
            mapView.controller.animateTo(
                GeoPoint(telemetry.coordinate.lat, telemetry.coordinate.lng)
            )
        }
    }

    val markerDrawables = remember(context) {
        mapOf(
            AlertType.SPEED_CAMERA to createAlertPinDrawable(context, AlertType.SPEED_CAMERA),
            AlertType.NO_STOPPING to createAlertPinDrawable(context, AlertType.NO_STOPPING),
            AlertType.SPEED_ZONE to createAlertPinDrawable(context, AlertType.SPEED_ZONE)
        )
    }
    val vehicleDrawable = remember(context) { createVehiclePuckDrawable(context) }

    AndroidView(
        factory = { mapView },
        modifier = modifier.fillMaxSize(),
        update = { view ->
            view.overlayManager.tilesOverlay.setColorFilter(
                if (darkMapEnabled) TilesOverlay.INVERT_COLORS else null
            )

            view.overlays.clear()

            // 1. Alert radius rings
            alertPoints.forEach { point ->
                val fillHex = when (point.type) {
                    AlertType.SPEED_CAMERA -> AndroidColor.argb(38, 211, 47, 47)
                    AlertType.NO_STOPPING -> AndroidColor.argb(40, 255, 160, 0)
                    AlertType.SPEED_ZONE -> AndroidColor.argb(36, 41, 121, 255)
                }
                val strokeHex = when (point.type) {
                    AlertType.SPEED_CAMERA -> AndroidColor.argb(175, 255, 59, 48)
                    AlertType.NO_STOPPING -> AndroidColor.argb(180, 255, 179, 0)
                    AlertType.SPEED_ZONE -> AndroidColor.argb(175, 41, 121, 255)
                }

                val circle = Polygon(view).apply {
                    points = Polygon.pointsAsCircle(
                        GeoPoint(point.lat, point.lng),
                        (point.alertRadiusMeters * radiusMultiplier).toDouble()
                    )
                    fillPaint.color = fillHex
                    outlinePaint.color = strokeHex
                    outlinePaint.strokeWidth = 3.5f
                }
                view.overlays.add(circle)
            }

            // 2. Demo Route Polyline
            if (routeState.isVisible && routeState.waypoints.size >= 2) {
                val routeOutline = OsmPolyline(view).apply {
                    setPoints(routeState.waypoints.map { GeoPoint(it.lat, it.lng) })
                    outlinePaint.color = AndroidColor.argb(180, 10, 15, 26)
                    outlinePaint.strokeWidth = 18f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                val routeLine = OsmPolyline(view).apply {
                    setPoints(routeState.waypoints.map { GeoPoint(it.lat, it.lng) })
                    outlinePaint.color = AndroidColor.parseColor("#2979FF")
                    outlinePaint.strokeWidth = 11f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                }
                view.overlays.add(routeOutline)
                view.overlays.add(routeLine)
            }

            // 3. Alert Markers
            alertPoints.forEach { point ->
                val marker = OsmMarker(view).apply {
                    position = GeoPoint(point.lat, point.lng)
                    title = point.type.defaultTitle
                    snippet = "${point.name} • Tối đa ${point.speedLimitKmh} km/h"
                    setAnchor(OsmMarker.ANCHOR_CENTER, OsmMarker.ANCHOR_BOTTOM)
                    icon = markerDrawables[point.type]
                    setOnMarkerClickListener { _, _ ->
                        onSelectPoint(point)
                        true
                    }
                }
                view.overlays.add(marker)
            }

            // 4. Live Vehicle Position & Heading Puck
            val vehicleMarker = OsmMarker(view).apply {
                position = GeoPoint(telemetry.coordinate.lat, telemetry.coordinate.lng)
                setAnchor(OsmMarker.ANCHOR_CENTER, OsmMarker.ANCHOR_CENTER)
                icon = vehicleDrawable
                rotation = -telemetry.bearing
                setInfoWindow(null)
            }
            view.overlays.add(vehicleMarker)

            view.invalidate()
        }
    )
}

private fun createAlertPinDrawable(context: Context, type: AlertType): Drawable {
    val density = context.resources.displayMetrics.density
    val width = (38 * density).toInt()
    val height = (46 * density).toInt()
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
        AlertType.SPEED_ZONE -> "50"
    }

    val cx = width / 2f
    val radius = 15.5f * density
    val cy = radius + 2f * density

    // Pin pointer triangle
    val pointerPath = Path().apply {
        moveTo(cx - 7f * density, cy + radius * 0.65f)
        lineTo(cx + 7f * density, cy + radius * 0.65f)
        lineTo(cx, height - 2f * density)
        close()
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = badgeColor
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    canvas.drawPath(pointerPath, fillPaint)
    canvas.drawCircle(cx, cy, radius, fillPaint)
    canvas.drawCircle(cx, cy, radius - 1f * density, strokePaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = if (type == AlertType.SPEED_CAMERA) 8.5f * density else 12.5f * density
    }
    val textOffset = (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(glyph, cx, cy - textOffset, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createVehiclePuckDrawable(context: Context): Drawable {
    val density = context.resources.displayMetrics.density
    val size = (40 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    // Soft cyan radar halo
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(64, 0, 229, 255)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 18f * density, haloPaint)

    // Outer white puck border
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 12f * density, ringPaint)

    // Inner cobalt core
    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0284C7")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 9.5f * density, corePaint)

    // Forward chevron arrow
    val arrow = Path().apply {
        moveTo(cx, cy - 6.5f * density)
        lineTo(cx + 5f * density, cy + 4.5f * density)
        lineTo(cx, cy + 2f * density)
        lineTo(cx - 5f * density, cy + 4.5f * density)
        close()
    }
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrow, arrowPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private const val DARK_GOOGLE_MAP_STYLE_JSON = """
[
  {"elementType":"geometry","stylers":[{"color":"#1d2c4d"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#8ec3b9"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#1a3646"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#304a7d"}]},
  {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#2c6675"}]},
  {"featureType":"water","elementType":"geometry","stylers":[{"color":"#0e1626"}]}
]
"""
