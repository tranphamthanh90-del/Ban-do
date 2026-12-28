package com.example.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AlertFilterGroup
import com.example.model.AlertPoint
import com.example.model.CameraBoundsTarget
import com.example.model.CameraFocusTarget
import com.example.model.CardinalDirection
import com.example.model.DrivingTelemetry
import com.example.model.GeoCoordinate
import com.example.model.MapCameraView
import com.example.model.MapDataSource
import com.example.model.MapZoomCommand
import com.example.model.NavigationPhase
import com.example.model.NavigationRoute
import com.example.model.SignMarkerSize
import com.example.model.VehicleProfile
import com.example.service.OsmNavigationService
import com.example.ui.components.QcvnSignRenderer
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun OsmNavigationMap(
    telemetry: DrivingTelemetry,
    vehicleProfile: VehicleProfile,
    mapBearingDegrees: Float,
    alertPoints: List<AlertPoint>,
    alternativeRoutes: List<NavigationRoute>,
    selectedRouteIndex: Int,
    navigationPhase: NavigationPhase,
    pinnedDestination: GeoCoordinate?,
    pinnedDestinationName: String?,
    radiusMultiplier: Float,
    mapDataSource: MapDataSource,
    darkMapEnabled: Boolean,
    mapCameraView: MapCameraView,
    autoZoomBySpeed: Boolean,
    lockMapZoom: Boolean,
    signMarkerSize: SignMarkerSize,
    autoDeclutterLowZoom: Boolean,
    showCompassBeam: Boolean,
    show3dBuildingsLayer: Boolean,
    followVehicle: Boolean,
    cameraFocusTarget: CameraFocusTarget?,
    cameraBoundsTarget: CameraBoundsTarget?,
    mapZoomCommand: MapZoomCommand?,
    onSelectRoute: (Int) -> Unit,
    onSelectPoint: (AlertPoint) -> Unit,
    onMapLongPress: (GeoCoordinate) -> Unit,
    onMapSingleTap: () -> Unit,
    onUserDragMap: () -> Unit,
    onManualMapRotate: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnSelectRoute = rememberUpdatedState(onSelectRoute)
    val currentOnLongPress = rememberUpdatedState(onMapLongPress)
    val currentOnSingleTap = rememberUpdatedState(onMapSingleTap)
    val currentOnUserDrag = rememberUpdatedState(onUserDragMap)
    val currentOnSelectPoint = rememberUpdatedState(onSelectPoint)
    val currentOnManualRotate = rememberUpdatedState(onManualMapRotate)
    val currentLockMapZoom = rememberUpdatedState(lockMapZoom)

    var liveZoomLevel by remember { mutableDoubleStateOf(16.0) }
    var lockedZoomLevel by remember { mutableDoubleStateOf(16.0) }
    var isManualZoomLocked by remember { mutableStateOf(false) }
    var zoomInteractionPauseUntilMs by remember { mutableLongStateOf(0L) }
    val gestureState = remember { MapGestureGuardState() }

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

    var appliedDataSource by remember { mutableStateOf<MapDataSource?>(null) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(tileSourceFor(mapDataSource))
            appliedDataSource = mapDataSource
            setMultiTouchControls(true)
            minZoomLevel = 4.0
            maxZoomLevel = 20.0
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(16.0)
            controller.setCenter(
                GeoPoint(telemetry.coordinate.lat, telemetry.coordinate.lng)
            )
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    if (event != null &&
                        (event.x != 0 || event.y != 0) &&
                        gestureState.isUserTouching &&
                        !gestureState.isProgrammaticCameraMove
                    ) {
                        currentOnUserDrag.value()
                    }
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    val z = event?.zoomLevel ?: zoomLevelDouble
                    if (currentLockMapZoom.value && !gestureState.isProgrammaticCameraMove) {
                        if (abs(z - lockedZoomLevel) > 0.05) {
                            gestureState.isProgrammaticCameraMove = true
                            controller.setZoom(lockedZoomLevel)
                            gestureState.isProgrammaticCameraMove = false
                        }
                        return true
                    }
                    if (abs(z - liveZoomLevel) >= 0.2) {
                        liveZoomLevel = z
                    }
                    if (!gestureState.isProgrammaticCameraMove) {
                        isManualZoomLocked = true
                        zoomInteractionPauseUntilMs = System.currentTimeMillis() + 1_500L
                    }
                    return false
                }
            })
        }
    }

    // Locks map orientation steady during pinch-zoom; only rotates on deliberate two-finger twist (>= 18°)
    val rotationGestureOverlay = remember(mapView) {
        object : RotationGestureOverlay(mapView) {
            override fun onTouchEvent(event: MotionEvent?, mapView: MapView?): Boolean {
                if (event == null || mapView == null) return false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        gestureState.isUserTouching = true
                        gestureState.resetTwoFingerTracking()
                    }
                    MotionEvent.ACTION_POINTER_DOWN -> {
                        gestureState.isUserTouching = true
                        if (event.pointerCount == 2) {
                            gestureState.startTwoFinger(event)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (event.pointerCount == 2) {
                            val dx = event.getX(1) - event.getX(0)
                            val dy = event.getY(1) - event.getY(0)
                            val span = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                            val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

                            if (!gestureState.hasTwoFingerAnchor) {
                                gestureState.anchorSpan = span
                                gestureState.anchorAngleDeg = angleDeg
                                gestureState.hasTwoFingerAnchor = true
                            }

                            val spanRatio = if (gestureState.anchorSpan > 1f) {
                                abs(span - gestureState.anchorSpan) / gestureState.anchorSpan
                            } else {
                                0f
                            }
                            val angleDelta = abs(shortestAngleDeltaDegrees(angleDeg, gestureState.anchorAngleDeg))

                            if (spanRatio > 0.06f && !gestureState.rotationUnlocked) {
                                // User is pinching to zoom in/out -> keep map orientation completely fixed!
                                gestureState.isPinchZooming = true
                                isManualZoomLocked = true
                                zoomInteractionPauseUntilMs = System.currentTimeMillis() + 1_500L
                                return false
                            }
                            if (gestureState.isPinchZooming) {
                                zoomInteractionPauseUntilMs = System.currentTimeMillis() + 1_500L
                                return false
                            }
                            if (!gestureState.rotationUnlocked) {
                                if (angleDelta >= 18f && spanRatio <= 0.06f) {
                                    gestureState.rotationUnlocked = true
                                } else {
                                    return false
                                }
                            }
                        } else if (event.pointerCount != 2) {
                            return false
                        }
                    }
                    MotionEvent.ACTION_POINTER_UP -> {
                        if (event.pointerCount <= 2) {
                            gestureState.resetTwoFingerTracking()
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        gestureState.isUserTouching = false
                        gestureState.resetTwoFingerTracking()
                    }
                }
                return if (gestureState.rotationUnlocked && !gestureState.isPinchZooming) {
                    super.onTouchEvent(event, mapView)
                } else {
                    false
                }
            }

            override fun onRotate(deltaAngle: Float) {
                if (gestureState.isPinchZooming || !gestureState.rotationUnlocked) return
                super.onRotate(deltaAngle)
                val bearing = CardinalDirection.normalizeBearing(-mapView.mapOrientation)
                currentOnManualRotate.value(bearing)
            }
        }.apply {
            isEnabled = true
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

    val smoothNav = remember {
        SmoothNavState(
            initialLat = telemetry.coordinate.lat,
            initialLng = telemetry.coordinate.lng,
            initialVehicleBearing = telemetry.bearing,
            initialMapBearing = mapBearingDegrees
        )
    }
    val overlayCache = remember { OverlayRenderCache() }
    val pinCache = remember(context) { mutableMapOf<String, Drawable>() }
    val bubbleCache = remember(context) { mutableMapOf<String, Drawable>() }
    val vehicleBeamDrawable = remember(context) { createVehiclePuckDrawable(context, includeBeam = true) }
    val vehiclePuckOnlyDrawable = remember(context) { createVehiclePuckDrawable(context, includeBeam = false) }
    val destinationDrawable = remember(context) { createDestinationPinDrawable(context) }

    val vehicleMarker = remember(mapView) {
        Marker(mapView).apply {
            position = GeoPoint(telemetry.coordinate.lat, telemetry.coordinate.lng)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = if (showCompassBeam) vehicleBeamDrawable else vehiclePuckOnlyDrawable
            isFlat = true
            rotation = -CardinalDirection.normalizeBearing(telemetry.bearing)
            setInfoWindow(null)
        }
    }

    // Feed latest telemetry & map preference targets into the 60fps interpolator without triggering extra recompositions
    SideEffect {
        smoothNav.targetLat = telemetry.coordinate.lat
        smoothNav.targetLng = telemetry.coordinate.lng
        smoothNav.targetVehicleBearing = CardinalDirection.normalizeBearing(telemetry.bearing)
        smoothNav.targetMapBearing = CardinalDirection.normalizeBearing(mapBearingDegrees)
        smoothNav.targetSpeedKmh = telemetry.speedKmh
        smoothNav.followVehicle = followVehicle
        smoothNav.autoZoomBySpeed = autoZoomBySpeed
        smoothNav.lockMapZoom = lockMapZoom
        smoothNav.isManualZoomLocked = isManualZoomLocked
        smoothNav.mapCameraView = mapCameraView
        smoothNav.lockedZoomLevel = lockedZoomLevel
        smoothNav.zoomInteractionPauseUntilMs = zoomInteractionPauseUntilMs
    }

    LaunchedEffect(lockMapZoom) {
        if (lockMapZoom) {
            val capturedZoom = mapView.zoomLevelDouble.coerceIn(4.0, 20.0)
            lockedZoomLevel = capturedZoom
            liveZoomLevel = capturedZoom
            isManualZoomLocked = true
            mapView.setMultiTouchControls(false)
            mapView.minZoomLevel = capturedZoom
            mapView.maxZoomLevel = capturedZoom
            gestureState.isProgrammaticCameraMove = true
            mapView.controller.setZoom(capturedZoom)
            gestureState.isProgrammaticCameraMove = false
        } else {
            mapView.minZoomLevel = 4.0
            mapView.maxZoomLevel = 20.0
            mapView.setMultiTouchControls(true)
        }
    }

    LaunchedEffect(cameraFocusTarget?.requestId) {
        val target = cameraFocusTarget ?: return@LaunchedEffect
        gestureState.isProgrammaticCameraMove = true
        if (lockMapZoom) {
            // Keep locked zoom intact while moving camera to target for active navigation / recenter
            mapView.controller.animateTo(GeoPoint(target.coordinate.lat, target.coordinate.lng))
            kotlinx.coroutines.delay(450L)
        } else {
            isManualZoomLocked = false
            mapView.controller.animateTo(
                GeoPoint(target.coordinate.lat, target.coordinate.lng),
                target.zoom.toDouble(),
                520L
            )
            kotlinx.coroutines.delay(560L)
        }
        val settled = mapView.mapCenter
        smoothNav.cameraLat = settled.latitude
        smoothNav.cameraLng = settled.longitude
        gestureState.isProgrammaticCameraMove = false
    }

    LaunchedEffect(cameraBoundsTarget?.requestId) {
        val boundsPoints = cameraBoundsTarget?.points ?: return@LaunchedEffect
        if (boundsPoints.size >= 2) {
            gestureState.isProgrammaticCameraMove = true
            if (lockMapZoom) {
                // Never zoom out when zoom is locked; center on route start instead
                val startPt = boundsPoints.first()
                mapView.controller.animateTo(GeoPoint(startPt.lat, startPt.lng))
                kotlinx.coroutines.delay(400L)
            } else {
                isManualZoomLocked = false
                val geoPoints = boundsPoints.map { GeoPoint(it.lat, it.lng) }
                val bbox = BoundingBox.fromGeoPointsSafe(geoPoints)
                val paddingPx = (78 * context.resources.displayMetrics.density).toInt()
                mapView.post {
                    if (mapView.width > 0 && mapView.height > 0) {
                        mapView.zoomToBoundingBox(bbox, true, paddingPx)
                    }
                }
                kotlinx.coroutines.delay(500L)
            }
            val settled = mapView.mapCenter
            smoothNav.cameraLat = settled.latitude
            smoothNav.cameraLng = settled.longitude
            gestureState.isProgrammaticCameraMove = false
        }
    }

    LaunchedEffect(mapZoomCommand?.requestId) {
        val cmd = mapZoomCommand ?: return@LaunchedEffect
        val baseZoom = if (lockMapZoom) lockedZoomLevel else mapView.zoomLevelDouble
        val targetZoom = (baseZoom + cmd.delta).coerceIn(4.0, 20.0)
        isManualZoomLocked = true
        zoomInteractionPauseUntilMs = System.currentTimeMillis() + 1_500L
        liveZoomLevel = targetZoom
        gestureState.isProgrammaticCameraMove = true
        if (lockMapZoom) {
            // Allow intentional +/- step and immediately re-lock at the new zoom level
            lockedZoomLevel = targetZoom
            mapView.minZoomLevel = 4.0
            mapView.maxZoomLevel = 20.0
            mapView.controller.setZoom(targetZoom)
            mapView.minZoomLevel = targetZoom
            mapView.maxZoomLevel = targetZoom
            kotlinx.coroutines.delay(180L)
        } else {
            // Zoom strictly in place around current map center without panning or rotating
            mapView.controller.zoomTo(targetZoom, 220L)
            kotlinx.coroutines.delay(280L)
        }
        gestureState.isProgrammaticCameraMove = false
    }

    // Dedicated 60fps vsync interpolation loop for silky-smooth vehicle gliding, heading, map rotation & camera follow
    LaunchedEffect(mapView) {
        var lastFrameNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                val dt = if (lastFrameNanos == 0L) {
                    0.016
                } else {
                    ((frameNanos - lastFrameNanos) / 1_000_000_000.0).coerceIn(0.001, 0.064)
                }
                lastFrameNanos = frameNanos

                var needsRedraw = false

                // 1. Interpolate vehicle marker position at 60fps (snap on large teleport > ~280m)
                val dLat = smoothNav.targetLat - smoothNav.displayLat
                val dLng = smoothNav.targetLng - smoothNav.displayLng
                if (abs(dLat) > 0.0025 || abs(dLng) > 0.0025) {
                    smoothNav.displayLat = smoothNav.targetLat
                    smoothNav.displayLng = smoothNav.targetLng
                    needsRedraw = true
                } else if (abs(dLat) > 1e-7 || abs(dLng) > 1e-7) {
                    val posAlpha = 1.0 - exp(-6.8 * dt)
                    smoothNav.displayLat += dLat * posAlpha
                    smoothNav.displayLng += dLng * posAlpha
                    needsRedraw = true
                }

                // 2. Interpolate vehicle heading along shortest circular arc
                val headingDelta = shortestAngleDeltaDegrees(
                    smoothNav.targetVehicleBearing,
                    smoothNav.displayVehicleBearing
                )
                if (abs(headingDelta) > 0.08f) {
                    val headingAlpha = (1.0 - exp(-9.2 * dt)).toFloat()
                    smoothNav.displayVehicleBearing = CardinalDirection.normalizeBearing(
                        smoothNav.displayVehicleBearing + headingDelta * headingAlpha
                    )
                    needsRedraw = true
                }

                if (needsRedraw) {
                    vehicleMarker.position = GeoPoint(smoothNav.displayLat, smoothNav.displayLng)
                    vehicleMarker.rotation = -smoothNav.displayVehicleBearing
                }

                // 3. Smooth map bearing rotation (strictly paused while user touches or pinches)
                if (!gestureState.isUserTouching && !gestureState.isPinchZooming) {
                    val bearingDelta = shortestAngleDeltaDegrees(
                        smoothNav.targetMapBearing,
                        smoothNav.displayMapBearing
                    )
                    if (abs(bearingDelta) > 0.08f) {
                        val bearingAlpha = (1.0 - exp(-7.5 * dt)).toFloat()
                        smoothNav.displayMapBearing = CardinalDirection.normalizeBearing(
                            smoothNav.displayMapBearing + bearingDelta * bearingAlpha
                        )
                        mapView.setMapOrientation(-smoothNav.displayMapBearing)
                        needsRedraw = true
                    } else {
                        val expectedOrientation = -smoothNav.displayMapBearing
                        val orientDiff = abs(
                            shortestAngleDeltaDegrees(expectedOrientation, mapView.mapOrientation)
                        )
                        if (orientDiff > 0.5f) {
                            mapView.setMapOrientation(expectedOrientation)
                            needsRedraw = true
                        }
                    }
                } else {
                    smoothNav.displayMapBearing = CardinalDirection.normalizeBearing(-mapView.mapOrientation)
                }

                // 4. Smooth camera follow + continuous speed-adaptive auto-zoom
                val nowMs = System.currentTimeMillis()
                val canDriveCamera = !gestureState.isUserTouching &&
                    !gestureState.isPinchZooming &&
                    !gestureState.isProgrammaticCameraMove &&
                    nowMs >= smoothNav.zoomInteractionPauseUntilMs

                if (canDriveCamera && smoothNav.followVehicle) {
                    val lookAheadMeters = if (smoothNav.mapCameraView == MapCameraView.VIEW_3D && smoothNav.targetSpeedKmh >= 5) {
                        ((smoothNav.targetSpeedKmh / 45.0).coerceIn(0.35, 1.0)) * 78.0
                    } else {
                        0.0
                    }
                    val lookTarget = if (lookAheadMeters > 1.0) {
                        offsetCoordinateAhead(
                            origin = GeoCoordinate(smoothNav.displayLat, smoothNav.displayLng),
                            bearingDegrees = smoothNav.displayVehicleBearing,
                            distanceMeters = lookAheadMeters
                        )
                    } else {
                        GeoCoordinate(smoothNav.displayLat, smoothNav.displayLng)
                    }

                    val cLatDiff = lookTarget.lat - smoothNav.cameraLat
                    val cLngDiff = lookTarget.lng - smoothNav.cameraLng
                    if (abs(cLatDiff) > 0.0025 || abs(cLngDiff) > 0.0025) {
                        smoothNav.cameraLat = lookTarget.lat
                        smoothNav.cameraLng = lookTarget.lng
                        gestureState.isProgrammaticCameraMove = true
                        mapView.controller.setCenter(GeoPoint(smoothNav.cameraLat, smoothNav.cameraLng))
                        gestureState.isProgrammaticCameraMove = false
                        needsRedraw = true
                    } else if (abs(cLatDiff) > 1e-7 || abs(cLngDiff) > 1e-7) {
                        val camAlpha = 1.0 - exp(-6.2 * dt)
                        smoothNav.cameraLat += cLatDiff * camAlpha
                        smoothNav.cameraLng += cLngDiff * camAlpha
                        gestureState.isProgrammaticCameraMove = true
                        mapView.controller.setCenter(GeoPoint(smoothNav.cameraLat, smoothNav.cameraLng))
                        gestureState.isProgrammaticCameraMove = false
                        needsRedraw = true
                    }

                    if (smoothNav.lockMapZoom) {
                        if (abs(mapView.zoomLevelDouble - smoothNav.lockedZoomLevel) > 0.05) {
                            gestureState.isProgrammaticCameraMove = true
                            mapView.controller.setZoom(smoothNav.lockedZoomLevel)
                            gestureState.isProgrammaticCameraMove = false
                            needsRedraw = true
                        }
                    } else if (smoothNav.autoZoomBySpeed && !smoothNav.isManualZoomLocked) {
                        val targetZoom = when {
                            smoothNav.targetSpeedKmh < 25 -> if (smoothNav.mapCameraView == MapCameraView.VIEW_3D) 17.5 else 16.9
                            smoothNav.targetSpeedKmh <= 55 -> if (smoothNav.mapCameraView == MapCameraView.VIEW_3D) 16.8 else 16.3
                            smoothNav.targetSpeedKmh <= 80 -> 15.9
                            else -> 15.1
                        }
                        val zoomDiff = targetZoom - mapView.zoomLevelDouble
                        if (abs(zoomDiff) > 0.008) {
                            val zoomAlpha = 1.0 - exp(-2.4 * dt)
                            val nextZoom = mapView.zoomLevelDouble + zoomDiff * zoomAlpha
                            gestureState.isProgrammaticCameraMove = true
                            mapView.controller.setZoom(nextZoom)
                            gestureState.isProgrammaticCameraMove = false
                            needsRedraw = true
                        }
                    }
                } else if (!gestureState.isProgrammaticCameraMove) {
                    val center = mapView.mapCenter
                    smoothNav.cameraLat = center.latitude
                    smoothNav.cameraLng = center.longitude
                }

                if (needsRedraw) {
                    mapView.invalidate()
                }
            }
        }
    }

    val is3dActive = mapCameraView == MapCameraView.VIEW_3D
    val animatedTiltDeg by animateFloatAsState(
        targetValue = if (is3dActive) 40f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "map_3d_tilt"
    )
    val animatedScaleX by animateFloatAsState(
        targetValue = if (is3dActive) 1.24f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "map_3d_scale_x"
    )
    val animatedScaleY by animateFloatAsState(
        targetValue = if (is3dActive) 1.32f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "map_3d_scale_y"
    )

    val declutterActive = autoDeclutterLowZoom && liveZoomLevel < 13.8
    val staticOverlayKey = remember(
        alertPoints,
        alternativeRoutes,
        selectedRouteIndex,
        navigationPhase,
        pinnedDestination,
        pinnedDestinationName,
        radiusMultiplier,
        vehicleProfile,
        signMarkerSize,
        show3dBuildingsLayer,
        mapCameraView,
        declutterActive
    ) {
        StaticOverlayKey(
            alertPoints = alertPoints,
            alternativeRoutes = alternativeRoutes,
            selectedRouteIndex = selectedRouteIndex,
            navigationPhase = navigationPhase,
            pinnedDestination = pinnedDestination,
            pinnedDestinationName = pinnedDestinationName,
            radiusMultiplier = radiusMultiplier,
            vehicleProfile = vehicleProfile,
            signMarkerSize = signMarkerSize,
            show3dBuildingsLayer = show3dBuildingsLayer,
            mapCameraView = mapCameraView,
            declutterActive = declutterActive
        )
    }

    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationX = animatedTiltDeg
                    cameraDistance = 24f * density
                    scaleX = animatedScaleX
                    scaleY = animatedScaleY
                    transformOrigin = TransformOrigin(0.5f, 0.74f)
                },
            update = { view ->
                var changed = false

                if (appliedDataSource != mapDataSource) {
                    view.setTileSource(tileSourceFor(mapDataSource))
                    appliedDataSource = mapDataSource
                    changed = true
                }

                // Never invert satellite imagery; invert road maps cleanly when dark mode is active
                val shouldInvert = darkMapEnabled && mapDataSource != MapDataSource.GOOGLE_SATELLITE_OSM
                if (overlayCache.lastInverted != shouldInvert) {
                    view.overlayManager.tilesOverlay.setColorFilter(
                        if (shouldInvert) TilesOverlay.INVERT_COLORS else null
                    )
                    overlayCache.lastInverted = shouldInvert
                    changed = true
                }

                if (overlayCache.lastShowCompassBeam != showCompassBeam) {
                    vehicleMarker.icon = if (showCompassBeam) vehicleBeamDrawable else vehiclePuckOnlyDrawable
                    overlayCache.lastShowCompassBeam = showCompassBeam
                    changed = true
                }

                // Enforce locked zoom level defensively when lockMapZoom is enabled
                if (lockMapZoom) {
                    if (view.minZoomLevel != lockedZoomLevel) view.minZoomLevel = lockedZoomLevel
                    if (view.maxZoomLevel != lockedZoomLevel) view.maxZoomLevel = lockedZoomLevel
                    if (abs(view.zoomLevelDouble - lockedZoomLevel) > 0.05) {
                        gestureState.isProgrammaticCameraMove = true
                        view.controller.setZoom(lockedZoomLevel)
                        gestureState.isProgrammaticCameraMove = false
                        changed = true
                    }
                }

                // Rebuild static overlays ONLY when routes, points, or display settings actually change (NEVER on GPS/compass ticks!)
                if (overlayCache.lastStaticKey != staticOverlayKey) {
                    overlayCache.lastStaticKey = staticOverlayKey
                    view.overlays.clear()
                    view.overlays.add(mapEventsOverlay)
                    view.overlays.add(rotationGestureOverlay)

                    val activeRoute = alternativeRoutes.getOrNull(selectedRouteIndex)
                    val corridorIds = activeRoute?.corridorAlertIds.orEmpty()
                    val hasRoute = activeRoute != null
                    val isRoutePreview = navigationPhase == NavigationPhase.ROUTE_PREVIEW

                    // Auto-declutter secondary signs at low zoom (< 13.8) when enabled
                    val displayedPoints = if (declutterActive) {
                        alertPoints.filter { point ->
                            point.type.group == AlertFilterGroup.CAMERA ||
                                point.id in corridorIds ||
                                point.type.isHighPriorityDanger
                        }
                    } else {
                        alertPoints
                    }

                    // 1. Alert radius rings
                    displayedPoints.forEach { point ->
                        val onCorridor = point.id in corridorIds
                        val alphaFill = when {
                            !hasRoute -> 34
                            onCorridor -> 56
                            else -> 14
                        }
                        val alphaStroke = when {
                            !hasRoute -> 165
                            onCorridor -> 235
                            else -> 70
                        }
                        val (r, g, b) = alertGroupRgb(point.type.group)

                        val circle = Polygon(view).apply {
                            points = Polygon.pointsAsCircle(
                                GeoPoint(point.lat, point.lng),
                                (point.alertRadiusMeters * radiusMultiplier).toDouble()
                            )
                            fillPaint.color = AndroidColor.argb(alphaFill, r, g, b)
                            outlinePaint.color = AndroidColor.argb(alphaStroke, r, g, b)
                            outlinePaint.strokeWidth = if (onCorridor) 5f else 2.6f
                        }
                        view.overlays.add(circle)
                    }

                    // 2. Layered OSRM Routes
                    if (isRoutePreview && alternativeRoutes.size > 1) {
                        alternativeRoutes.forEachIndexed { idx, route ->
                            if (idx != selectedRouteIndex && route.polylinePoints.size >= 2) {
                                val geoPts = route.polylinePoints.map { GeoPoint(it.lat, it.lng) }
                                val altCasing = Polyline(view).apply {
                                    setPoints(geoPts)
                                    outlinePaint.color = AndroidColor.argb(200, 15, 23, 42)
                                    outlinePaint.strokeWidth = 15f
                                    outlinePaint.strokeCap = Paint.Cap.ROUND
                                    outlinePaint.strokeJoin = Paint.Join.ROUND
                                }
                                val altLine = Polyline(view).apply {
                                    setPoints(geoPts)
                                    outlinePaint.color = AndroidColor.parseColor("#64748B")
                                    outlinePaint.strokeWidth = 10f
                                    outlinePaint.strokeCap = Paint.Cap.ROUND
                                    outlinePaint.strokeJoin = Paint.Join.ROUND
                                }
                                val touchHitLine = Polyline(view).apply {
                                    setPoints(geoPts)
                                    outlinePaint.color = AndroidColor.TRANSPARENT
                                    outlinePaint.strokeWidth = 44f
                                    outlinePaint.strokeCap = Paint.Cap.ROUND
                                    outlinePaint.strokeJoin = Paint.Join.ROUND
                                    setOnClickListener { _, _, _ ->
                                        currentOnSelectRoute.value(idx)
                                        true
                                    }
                                }
                                view.overlays.add(altCasing)
                                view.overlays.add(altLine)
                                view.overlays.add(touchHitLine)
                            }
                        }
                    }

                    if (activeRoute != null && activeRoute.polylinePoints.size >= 2) {
                        val geoPts = activeRoute.polylinePoints.map { GeoPoint(it.lat, it.lng) }

                        if (show3dBuildingsLayer || mapCameraView == MapCameraView.VIEW_3D) {
                            val depthShadow = Polyline(view).apply {
                                setPoints(geoPts)
                                outlinePaint.color = AndroidColor.argb(if (show3dBuildingsLayer) 110 else 65, 0, 0, 0)
                                outlinePaint.strokeWidth = if (show3dBuildingsLayer) 32f else 26f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                                outlinePaint.strokeJoin = Paint.Join.ROUND
                            }
                            view.overlays.add(depthShadow)
                        }

                        val routeCasing = Polyline(view).apply {
                            setPoints(geoPts)
                            outlinePaint.color = AndroidColor.parseColor("#0D47A1")
                            outlinePaint.strokeWidth = 22f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                        }
                        val routePrimary = Polyline(view).apply {
                            setPoints(geoPts)
                            outlinePaint.color = AndroidColor.parseColor("#1A73E8")
                            outlinePaint.strokeWidth = 14f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                            setOnClickListener { _, _, _ -> true }
                        }
                        val routeHighlight = Polyline(view).apply {
                            setPoints(geoPts)
                            outlinePaint.color = AndroidColor.argb(150, 41, 182, 246)
                            outlinePaint.strokeWidth = 5f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                        }
                        view.overlays.add(routeCasing)
                        view.overlays.add(routePrimary)
                        view.overlays.add(routeHighlight)
                    }

                    // 3. QCVN 41 Alert Markers
                    if (pinCache.size > 180) pinCache.clear()
                    displayedPoints.forEach { point ->
                        val onCorridor = point.id in corridorIds
                        val effectiveLimit = point.speedLimitFor(vehicleProfile)
                        val cacheKey = "${point.type.name}_${effectiveLimit}_${onCorridor}_${signMarkerSize.name}"
                        val pinIcon = pinCache.getOrPut(cacheKey) {
                            QcvnSignRenderer.createMapPinDrawable(
                                context = context,
                                type = point.type,
                                speedLimitKmh = effectiveLimit,
                                highlighted = onCorridor,
                                sizeScale = signMarkerSize.scaleFactor
                            )
                        }

                        val marker = Marker(view).apply {
                            position = GeoPoint(point.lat, point.lng)
                            title = point.type.defaultTitle
                            snippet = "${point.name} • Tối đa $effectiveLimit km/h"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            icon = pinIcon
                            alpha = if (hasRoute && !onCorridor) 0.52f else 1f
                            setOnMarkerClickListener { _, _ ->
                                currentOnSelectPoint.value(point)
                                true
                            }
                        }
                        view.overlays.add(marker)
                    }

                    // 4. Floating Interactive Route Bubbles (shown only in ROUTE_PREVIEW)
                    if (isRoutePreview && alternativeRoutes.isNotEmpty()) {
                        if (bubbleCache.size > 48) bubbleCache.clear()
                        val fastestSeconds = alternativeRoutes.first().totalDurationSeconds

                        val orderedIndices = alternativeRoutes.indices.sortedBy { it == selectedRouteIndex }
                        orderedIndices.forEach { idx ->
                            val route = alternativeRoutes[idx]
                            val anchor = findBestBubbleAnchor(idx, alternativeRoutes) ?: return@forEach
                            val isSelected = idx == selectedRouteIndex
                            val etaText = OsmNavigationService.formatDuration(context, route.totalDurationSeconds)
                            val distText = OsmNavigationService.formatDistance(context, route.totalDistanceMeters)
                            val deltaMin = ((route.totalDurationSeconds - fastestSeconds) / 60.0).roundToInt()

                            val primaryText = if (isSelected) {
                                "$etaText • $distText"
                            } else if (deltaMin > 0) {
                                "+${deltaMin} phút"
                            } else if (deltaMin < 0) {
                                "${deltaMin} phút"
                            } else {
                                etaText
                            }
                            val cameraTag = if (route.corridorCameraCount > 0) {
                                "CAM ${route.corridorCameraCount}"
                            } else {
                                null
                            }
                            val cacheKey = "${isSelected}_${primaryText}_${cameraTag}"
                            val bubbleDrawable = bubbleCache.getOrPut(cacheKey) {
                                createRouteBubbleDrawable(
                                    context = context,
                                    primaryText = primaryText,
                                    cameraBadgeText = cameraTag,
                                    isSelected = isSelected
                                )
                            }

                            val bubbleMarker = Marker(view).apply {
                                position = GeoPoint(anchor.lat, anchor.lng)
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                icon = bubbleDrawable
                                setInfoWindow(null)
                                setOnMarkerClickListener { _, _ ->
                                    currentOnSelectRoute.value(idx)
                                    true
                                }
                            }
                            view.overlays.add(bubbleMarker)
                        }
                    }

                    // 5. Destination Pin Marker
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

                    // 6. Keep persistent smooth-interpolated vehicle marker always on top
                    view.overlays.add(vehicleMarker)
                    changed = true
                }

                if (changed) {
                    view.invalidate()
                }
            }
        )

        // Subtle 3D atmospheric horizon mist along the top edge when 3D perspective is active
        if (animatedTiltDeg > 2f) {
            val horizonColor = if (darkMapEnabled || mapDataSource == MapDataSource.GOOGLE_SATELLITE_OSM) {
                Color(0xFF0A0F1A)
            } else {
                Color(0xFFDCE8F8)
            }
            val mistAlpha = ((animatedTiltDeg / 40f) * 0.78f).coerceIn(0f, 0.78f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                horizonColor.copy(alpha = mistAlpha),
                                horizonColor.copy(alpha = mistAlpha * 0.35f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

private fun tileSourceFor(source: MapDataSource): ITileSource = when (source) {
    MapDataSource.OSM_GOOGLE_HYBRID -> GoogleRoadViTileSource
    MapDataSource.GOOGLE_SATELLITE_OSM -> GoogleSatelliteHybridViTileSource
    MapDataSource.OSM_STANDARD -> TileSourceFactory.MAPNIK
}

private object GoogleRoadViTileSource : OnlineTileSourceBase(
    "GoogleRoadVi",
    0,
    20,
    256,
    ".png",
    arrayOf(
        "https://mt0.google.com/vt/lyrs=m&hl=vi&gl=VN&",
        "https://mt1.google.com/vt/lyrs=m&hl=vi&gl=VN&",
        "https://mt2.google.com/vt/lyrs=m&hl=vi&gl=VN&",
        "https://mt3.google.com/vt/lyrs=m&hl=vi&gl=VN&"
    )
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        return "${baseUrl}x=${MapTileIndex.getX(pMapTileIndex)}" +
            "&y=${MapTileIndex.getY(pMapTileIndex)}" +
            "&z=${MapTileIndex.getZoom(pMapTileIndex)}"
    }
}

private object GoogleSatelliteHybridViTileSource : OnlineTileSourceBase(
    "GoogleSatelliteHybridVi",
    0,
    20,
    256,
    ".jpg",
    arrayOf(
        "https://mt0.google.com/vt/lyrs=y&hl=vi&gl=VN&",
        "https://mt1.google.com/vt/lyrs=y&hl=vi&gl=VN&",
        "https://mt2.google.com/vt/lyrs=y&hl=vi&gl=VN&",
        "https://mt3.google.com/vt/lyrs=y&hl=vi&gl=VN&"
    )
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        return "${baseUrl}x=${MapTileIndex.getX(pMapTileIndex)}" +
            "&y=${MapTileIndex.getY(pMapTileIndex)}" +
            "&z=${MapTileIndex.getZoom(pMapTileIndex)}"
    }
}

private class MapGestureGuardState {
    var isUserTouching: Boolean = false
    var isProgrammaticCameraMove: Boolean = false
    var hasTwoFingerAnchor: Boolean = false
    var anchorSpan: Float = 0f
    var anchorAngleDeg: Float = 0f
    var isPinchZooming: Boolean = false
    var rotationUnlocked: Boolean = false

    fun startTwoFinger(event: MotionEvent) {
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        anchorSpan = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        anchorAngleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        hasTwoFingerAnchor = true
        isPinchZooming = false
        rotationUnlocked = false
    }

    fun resetTwoFingerTracking() {
        hasTwoFingerAnchor = false
        isPinchZooming = false
        rotationUnlocked = false
    }
}

private data class StaticOverlayKey(
    val alertPoints: List<AlertPoint>,
    val alternativeRoutes: List<NavigationRoute>,
    val selectedRouteIndex: Int,
    val navigationPhase: NavigationPhase,
    val pinnedDestination: GeoCoordinate?,
    val pinnedDestinationName: String?,
    val radiusMultiplier: Float,
    val vehicleProfile: VehicleProfile,
    val signMarkerSize: SignMarkerSize,
    val show3dBuildingsLayer: Boolean,
    val mapCameraView: MapCameraView,
    val declutterActive: Boolean
)

private class OverlayRenderCache {
    var lastStaticKey: StaticOverlayKey? = null
    var lastInverted: Boolean? = null
    var lastShowCompassBeam: Boolean? = null
}

private class SmoothNavState(
    initialLat: Double,
    initialLng: Double,
    initialVehicleBearing: Float,
    initialMapBearing: Float
) {
    var targetLat: Double = initialLat
    var targetLng: Double = initialLng
    var targetVehicleBearing: Float = CardinalDirection.normalizeBearing(initialVehicleBearing)
    var targetMapBearing: Float = CardinalDirection.normalizeBearing(initialMapBearing)
    var targetSpeedKmh: Int = 0
    var followVehicle: Boolean = true
    var autoZoomBySpeed: Boolean = true
    var lockMapZoom: Boolean = false
    var isManualZoomLocked: Boolean = false
    var mapCameraView: MapCameraView = MapCameraView.VIEW_3D
    var lockedZoomLevel: Double = 16.0
    var zoomInteractionPauseUntilMs: Long = 0L

    var displayLat: Double = initialLat
    var displayLng: Double = initialLng
    var displayVehicleBearing: Float = CardinalDirection.normalizeBearing(initialVehicleBearing)
    var displayMapBearing: Float = CardinalDirection.normalizeBearing(initialMapBearing)
    var cameraLat: Double = initialLat
    var cameraLng: Double = initialLng
}

private fun shortestAngleDeltaDegrees(current: Float, anchor: Float): Float {
    var diff = (current - anchor) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return diff
}

private fun offsetCoordinateAhead(
    origin: GeoCoordinate,
    bearingDegrees: Float,
    distanceMeters: Double
): GeoCoordinate {
    val rad = Math.toRadians(bearingDegrees.toDouble())
    val dLat = (distanceMeters * cos(rad)) / 111_320.0
    val dLng = (distanceMeters * sin(rad)) / (111_320.0 * cos(Math.toRadians(origin.lat)).coerceAtLeast(0.1))
    return GeoCoordinate(origin.lat + dLat, origin.lng + dLng)
}

private fun alertGroupRgb(group: AlertFilterGroup): Triple<Int, Int, Int> = when (group) {
    AlertFilterGroup.CAMERA -> Triple(255, 59, 48)
    AlertFilterGroup.TRAFFIC_LIGHT -> Triple(255, 160, 0)
    AlertFilterGroup.SPEED_RESIDENTIAL -> Triple(41, 121, 255)
    AlertFilterGroup.PROHIBITION -> Triple(229, 57, 53)
    AlertFilterGroup.HAZARD_INFRA -> Triple(255, 179, 0)
}

private fun findBestBubbleAnchor(
    routeIndex: Int,
    routes: List<NavigationRoute>
): GeoCoordinate? {
    val routePts = routes.getOrNull(routeIndex)?.polylinePoints ?: return null
    if (routePts.isEmpty()) return null
    if (routes.size == 1 || routePts.size < 4) return routePts[routePts.size / 2]

    val otherSamples = routes.mapIndexedNotNull { idx, route ->
        if (idx == routeIndex || route.polylinePoints.isEmpty()) null
        else {
            val pts = route.polylinePoints
            val stride = max(1, pts.size / 40)
            pts.filterIndexed { i, _ -> i % stride == 0 }
        }
    }.flatten()

    if (otherSamples.isEmpty()) return routePts[routePts.size / 2]

    val startIdx = (routePts.size * 0.22).toInt().coerceIn(0, routePts.lastIndex)
    val endIdx = (routePts.size * 0.78).toInt().coerceIn(startIdx, routePts.lastIndex)
    val step = max(1, (endIdx - startIdx) / 20)

    var bestPt = routePts[routePts.size / 2]
    var bestScore = -1.0

    var i = startIdx
    while (i <= endIdx) {
        val candidate = routePts[i]
        var minDistSq = Double.MAX_VALUE
        for (other in otherSamples) {
            val dLat = candidate.lat - other.lat
            val dLng = candidate.lng - other.lng
            val distSq = dLat * dLat + dLng * dLng
            if (distSq < minDistSq) minDistSq = distSq
        }
        if (minDistSq > bestScore) {
            bestScore = minDistSq
            bestPt = candidate
        }
        i += step
    }
    return bestPt
}

private fun createRouteBubbleDrawable(
    context: Context,
    primaryText: String,
    cameraBadgeText: String?,
    isSelected: Boolean
): Drawable {
    val density = context.resources.displayMetrics.density
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textSize = (if (isSelected) 12.2f else 11.4f) * density
    }
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textSize = 10.0f * density
    }

    val hPad = 10f * density
    val vPad = 6.5f * density
    val gap = if (cameraBadgeText != null) 6f * density else 0f
    val badgePadH = 5.5f * density

    val primaryW = textPaint.measureText(primaryText)
    val badgeW = if (cameraBadgeText != null) {
        badgePaint.measureText(cameraBadgeText) + badgePadH * 2f
    } else {
        0f
    }

    val pillW = hPad * 2f + primaryW + gap + badgeW
    val pillH = (if (isSelected) 28f else 25f) * density
    val pointerH = 7f * density

    val width = (pillW + 6f * density).toInt().coerceAtLeast(32)
    val height = (pillH + pointerH + 4f * density).toInt().coerceAtLeast(32)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val left = (width - pillW) / 2f
    val top = 2f * density
    val rect = RectF(left, top, left + pillW, top + pillH)
    val cornerRadius = pillH / 2f

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(95, 0, 0, 0)
        style = Paint.Style.FILL
    }
    canvas.drawRoundRect(
        RectF(rect.left, rect.top + 2f * density, rect.right, rect.bottom + 2f * density),
        cornerRadius,
        cornerRadius,
        shadowPaint
    )

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) AndroidColor.parseColor("#1A73E8") else AndroidColor.argb(238, 15, 23, 42)
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) AndroidColor.WHITE else AndroidColor.parseColor("#94A3B8")
        style = Paint.Style.STROKE
        strokeWidth = (if (isSelected) 1.8f else 1.2f) * density
    }

    val cx = width / 2f
    val pointer = Path().apply {
        moveTo(cx - 5.5f * density, rect.bottom - 1f * density)
        lineTo(cx + 5.5f * density, rect.bottom - 1f * density)
        lineTo(cx, rect.bottom + pointerH)
        close()
    }
    canvas.drawPath(pointer, bgPaint)
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)
    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

    val textCy = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(primaryText, rect.left + hPad, textCy, textPaint)

    if (cameraBadgeText != null) {
        val badgeLeft = rect.left + hPad + primaryW + gap
        val badgeRect = RectF(
            badgeLeft,
            rect.top + vPad * 0.55f,
            badgeLeft + badgeW,
            rect.bottom - vPad * 0.55f
        )
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#E53935")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(badgeRect, badgeRect.height() / 2f, badgeRect.height() / 2f, badgeBg)
        val badgeCy = badgeRect.centerY() - (badgePaint.descent() + badgePaint.ascent()) / 2f
        canvas.drawText(cameraBadgeText, badgeRect.left + badgePadH, badgeCy, badgePaint)
    }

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

private fun createVehiclePuckDrawable(context: Context, includeBeam: Boolean): Drawable {
    val density = context.resources.displayMetrics.density
    val size = (116 * density).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    if (includeBeam) {
        val beamRadius = 54f * density
        val beamRect = RectF(cx - beamRadius, cy - beamRadius, cx + beamRadius, cy + beamRadius)
        val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx,
                cy,
                beamRadius,
                intArrayOf(
                    AndroidColor.argb(175, 41, 151, 255),
                    AndroidColor.argb(95, 0, 229, 255),
                    AndroidColor.argb(0, 0, 229, 255)
                ),
                floatArrayOf(0.15f, 0.58f, 1.0f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawArc(beamRect, -124f, 68f, true, beamPaint)
    }

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(56, 41, 151, 255)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 20f * density, haloPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 12.5f * density, ringPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#1A73E8")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 9.6f * density, corePaint)

    val arrow = Path().apply {
        moveTo(cx, cy - 6.6f * density)
        lineTo(cx + 5.0f * density, cy + 4.4f * density)
        lineTo(cx, cy + 1.8f * density)
        lineTo(cx - 5.0f * density, cy + 4.4f * density)
        close()
    }
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrow, arrowPaint)

    return BitmapDrawable(context.resources, bitmap)
}
