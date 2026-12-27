package com.example.viewmodel

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.AlertPointsRepository
import com.example.data.AlertPreferencesRepository
import com.example.model.ActiveAlert
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertType
import com.example.model.CameraFocusTarget
import com.example.model.DrivingTelemetry
import com.example.model.GeoCoordinate
import com.example.model.RouteOverlayState
import com.example.model.VoiceAnnouncement
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class TrafficAlertUiState(
    val telemetry: DrivingTelemetry = DrivingTelemetry(
        coordinate = AlertPointsRepository.defaultCenter
    ),
    val currentSpeedLimitKmh: Int = 60,
    val activeAlert: ActiveAlert? = null,
    val isOverspeeding: Boolean = false,
    val allAlertPoints: List<AlertPoint> = AlertPointsRepository.points,
    val visibleAlertPoints: List<AlertPoint> = AlertPointsRepository.points,
    val routeState: RouteOverlayState = RouteOverlayState(),
    val preferences: AlertPreferences = AlertPreferences(),
    val selectedPoint: AlertPoint? = null,
    val cameraFocusTarget: CameraFocusTarget? = null,
    val followVehicle: Boolean = true,
    val hasLocationPermission: Boolean = false,
    val useGoogleMaps: Boolean = hasConfiguredGoogleMapsKey(),
    val pendingVoiceAnnouncement: VoiceAnnouncement? = null,
    val pendingToastRes: Int? = null
) {
    companion object {
        fun hasConfiguredGoogleMapsKey(): Boolean {
            val key = BuildConfig.GOOGLE_MAPS_API_KEY
            return key.isNotBlank() &&
                key != "YOUR_GOOGLE_MAPS_API_KEY" &&
                !key.startsWith("MY_")
        }
    }
}

class TrafficAlertViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = AlertPreferencesRepository(application)
    private val _uiState = MutableStateFlow(TrafficAlertUiState())
    val uiState: StateFlow<TrafficAlertUiState> = _uiState.asStateFlow()

    private var simulationJob: Job? = null
    private var lastAnnouncedKey: String? = null
    private var lastAnnouncedTimeMs: Long = 0L

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { state ->
                    val filtered = state.allAlertPoints.filter { it.type in prefs.enabledTypes }
                    state.copy(
                        preferences = prefs,
                        visibleAlertPoints = filtered
                    )
                }
                evaluateTelemetry(_uiState.value.telemetry, emitVoice = false)
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (!granted) {
            _uiState.update { it.copy(pendingToastRes = R.string.toast_location_denied) }
        }
    }

    fun onRealLocationUpdate(location: Location) {
        if (_uiState.value.telemetry.isSimulated) return

        val speedKmh = (location.speed * 3.6f).toInt().coerceAtLeast(0)
        val bearing = if (location.hasBearing()) location.bearing else _uiState.value.telemetry.bearing
        val telemetry = DrivingTelemetry(
            coordinate = GeoCoordinate(location.latitude, location.longitude),
            speedKmh = speedKmh,
            bearing = bearing,
            hasGpsFix = true,
            isSimulated = false
        )
        evaluateTelemetry(telemetry, emitVoice = true)
    }

    fun toggleDemoRoute() {
        val current = _uiState.value
        if (current.routeState.isVisible) {
            _uiState.update {
                it.copy(
                    routeState = RouteOverlayState(),
                    pendingToastRes = R.string.toast_route_cleared
                )
            }
            return
        }

        val startCoord = if (current.telemetry.hasGpsFix && !current.telemetry.isSimulated) {
            current.telemetry.coordinate
        } else {
            null
        }

        val waypoints = buildList {
            if (startCoord != null &&
                distanceMeters(startCoord, AlertPointsRepository.demoRouteWaypoints.first()) in 50f..15_000f
            ) {
                add(startCoord)
            }
            addAll(AlertPointsRepository.demoRouteWaypoints)
        }

        val totalKm = computePolylineDistanceKm(waypoints)
        val alertsNearRoute = current.visibleAlertPoints.count { point ->
            waypoints.any { wp -> distanceMeters(wp, point.coordinate) <= 180f }
        }

        _uiState.update {
            it.copy(
                routeState = RouteOverlayState(
                    waypoints = waypoints,
                    totalDistanceKm = totalKm,
                    alertsOnRoute = alertsNearRoute,
                    isVisible = true
                ),
                cameraFocusTarget = CameraFocusTarget(
                    coordinate = AlertPointsRepository.defaultCenter,
                    zoom = 15.2f,
                    bearing = 35f
                ),
                followVehicle = false,
                pendingToastRes = R.string.toast_route_drawn
            )
        }
    }

    fun toggleSafetySimulation() {
        if (_uiState.value.telemetry.isSimulated) {
            stopSafetySimulation()
        } else {
            startSafetySimulation()
        }
    }

    private fun startSafetySimulation() {
        simulationJob?.cancel()
        if (!_uiState.value.routeState.isVisible) {
            val waypoints = AlertPointsRepository.demoRouteWaypoints
            _uiState.update {
                it.copy(
                    routeState = RouteOverlayState(
                        waypoints = waypoints,
                        totalDistanceKm = computePolylineDistanceKm(waypoints),
                        alertsOnRoute = 3,
                        isVisible = true
                    )
                )
            }
        }

        _uiState.update { it.copy(followVehicle = true) }

        simulationJob = viewModelScope.launch {
            val path = AlertPointsRepository.demoRouteWaypoints
            val totalStepsPerSegment = 24
            var segIndex = 0
            var step = 0

            while (isActive) {
                val from = path[segIndex]
                val to = path[(segIndex + 1) % path.size]

                if (segIndex == path.lastIndex) {
                    segIndex = 0
                    step = 0
                    continue
                }

                val t = step.toFloat() / totalStepsPerSegment
                val lat = from.lat + (to.lat - from.lat) * t
                val lng = from.lng + (to.lng - from.lng) * t
                val bearing = computeBearing(from, to)

                // Realistic corridor speed profile: briefly rises to 56 km/h near speed_01
                // so users can safely test overspeed alerts in Safety Simulation Mode.
                val simulatedSpeed = when (segIndex) {
                    0 -> 44 + (step % 5)
                    1 -> 48 + (step % 4)
                    2 -> 56 + (step % 4)
                    3 -> 52 + (step % 3)
                    4 -> 43 + (step % 3)
                    5 -> 45 + (step % 4)
                    else -> 38 + (step % 3)
                }

                val telemetry = DrivingTelemetry(
                    coordinate = GeoCoordinate(lat, lng),
                    speedKmh = simulatedSpeed,
                    bearing = bearing,
                    hasGpsFix = true,
                    isSimulated = true
                )
                evaluateTelemetry(telemetry, emitVoice = true)

                step++
                if (step >= totalStepsPerSegment) {
                    step = 0
                    segIndex++
                    if (segIndex >= path.lastIndex) {
                        delay(1500L)
                        segIndex = 0
                    }
                }
                delay(450L)
            }
        }
    }

    fun stopSafetySimulation() {
        simulationJob?.cancel()
        simulationJob = null
        _uiState.update { state ->
            state.copy(
                telemetry = state.telemetry.copy(
                    speedKmh = 0,
                    isSimulated = false
                ),
                isOverspeeding = false
            )
        }
    }

    private fun evaluateTelemetry(telemetry: DrivingTelemetry, emitVoice: Boolean) {
        val state = _uiState.value
        val radiusMultiplier = state.preferences.radiusMultiplier
        var nearestPoint: AlertPoint? = null
        var minDist = Float.MAX_VALUE
        var nearestRadius = 300f

        for (point in state.visibleAlertPoints) {
            val dist = distanceMeters(telemetry.coordinate, point.coordinate)
            val effectiveRadius = point.alertRadiusMeters * radiusMultiplier
            if (dist <= effectiveRadius && dist < minDist) {
                minDist = dist
                nearestPoint = point
                nearestRadius = effectiveRadius
            }
        }

        val activeAlert = nearestPoint?.let {
            ActiveAlert(
                point = it,
                distanceMeters = minDist.toInt(),
                effectiveRadiusMeters = nearestRadius
            )
        }

        val newSpeedLimit = nearestPoint?.speedLimitKmh ?: DEFAULT_SPEED_LIMIT_KMH
        val overspeeding = telemetry.speedKmh > newSpeedLimit

        var announcement: VoiceAnnouncement? = state.pendingVoiceAnnouncement
        if (emitVoice && state.preferences.voiceAlertsEnabled) {
            val context = getApplication<Application>()
            if (overspeeding) {
                announcement = buildAnnouncementIfEligible(
                    key = "overspeed_$newSpeedLimit",
                    message = context.getString(R.string.tts_overspeed, newSpeedLimit)
                ) ?: announcement
            } else if (activeAlert != null) {
                val typeTitle = context.getString(activeAlert.point.type.titleRes)
                announcement = buildAnnouncementIfEligible(
                    key = activeAlert.point.id,
                    message = context.getString(
                        R.string.tts_alert_ahead,
                        activeAlert.distanceMeters,
                        typeTitle
                    )
                ) ?: announcement
            }
        }

        _uiState.update { current ->
            current.copy(
                telemetry = telemetry,
                currentSpeedLimitKmh = newSpeedLimit,
                activeAlert = activeAlert,
                isOverspeeding = overspeeding,
                pendingVoiceAnnouncement = announcement
            )
        }
    }

    private fun buildAnnouncementIfEligible(key: String, message: String): VoiceAnnouncement? {
        val now = System.currentTimeMillis()
        if (key == lastAnnouncedKey && (now - lastAnnouncedTimeMs) < 15_000L) {
            return null
        }
        lastAnnouncedKey = key
        lastAnnouncedTimeMs = now
        return VoiceAnnouncement(key = key, message = message, timestampMs = now)
    }

    fun consumeVoiceAnnouncement() {
        _uiState.update { it.copy(pendingVoiceAnnouncement = null) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(pendingToastRes = null) }
    }

    fun selectAlertPoint(point: AlertPoint?) {
        _uiState.update { state ->
            state.copy(
                selectedPoint = point,
                followVehicle = if (point != null) false else state.followVehicle,
                cameraFocusTarget = point?.let {
                    CameraFocusTarget(
                        coordinate = it.coordinate,
                        zoom = 17.2f,
                        bearing = 0f
                    )
                } ?: state.cameraFocusTarget
            )
        }
    }

    fun recenterOnVehicle() {
        val telemetry = _uiState.value.telemetry
        _uiState.update {
            it.copy(
                followVehicle = true,
                selectedPoint = null,
                cameraFocusTarget = CameraFocusTarget(
                    coordinate = telemetry.coordinate,
                    zoom = 16.8f,
                    bearing = telemetry.bearing
                )
            )
        }
    }

    fun onMapUserDragged() {
        if (_uiState.value.followVehicle) {
            _uiState.update { it.copy(followVehicle = false) }
        }
    }

    fun toggleVoiceAlerts() {
        val next = !_uiState.value.preferences.voiceAlertsEnabled
        viewModelScope.launch { preferencesRepository.setVoiceAlertsEnabled(next) }
    }

    fun setVoiceAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceAlertsEnabled(enabled) }
    }

    fun setAutoPipEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoPipEnabled(enabled) }
    }

    fun setDarkMapEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDarkMapEnabled(enabled) }
    }

    fun setRadiusMultiplier(multiplier: Float) {
        viewModelScope.launch { preferencesRepository.setRadiusMultiplier(multiplier) }
    }

    fun toggleAlertType(type: AlertType) {
        viewModelScope.launch { preferencesRepository.toggleAlertType(type) }
    }

    fun distanceFromCurrentMeters(point: AlertPoint): Float {
        return distanceMeters(_uiState.value.telemetry.coordinate, point.coordinate)
    }

    override fun onCleared() {
        super.onCleared()
        simulationJob?.cancel()
    }

    companion object {
        const val DEFAULT_SPEED_LIMIT_KMH = 60

        fun distanceMeters(a: GeoCoordinate, b: GeoCoordinate): Float {
            val result = FloatArray(1)
            Location.distanceBetween(a.lat, a.lng, b.lat, b.lng, result)
            return result[0]
        }

        private fun computePolylineDistanceKm(points: List<GeoCoordinate>): Double {
            if (points.size < 2) return 0.0
            var totalMeters = 0.0
            for (i in 0 until points.lastIndex) {
                totalMeters += distanceMeters(points[i], points[i + 1])
            }
            return totalMeters / 1000.0
        }

        private fun computeBearing(from: GeoCoordinate, to: GeoCoordinate): Float {
            val lat1 = Math.toRadians(from.lat)
            val lat2 = Math.toRadians(to.lat)
            val dLng = Math.toRadians(to.lng - from.lng)
            val y = sin(dLng) * cos(lat2)
            val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
            val bearing = Math.toDegrees(atan2(y, x))
            return ((bearing + 360.0) % 360.0).toFloat()
        }
    }
}
