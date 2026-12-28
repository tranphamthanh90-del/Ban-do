package com.example.viewmodel

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.AlertPointsRepository
import com.example.data.AlertPreferencesRepository
import com.example.model.ActiveAlert
import com.example.model.ActiveTurnInstruction
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertType
import com.example.model.CameraBoundsTarget
import com.example.model.CameraFocusTarget
import com.example.model.CardinalDirection
import com.example.model.DrivingTelemetry
import com.example.model.GeoCoordinate
import com.example.model.ManeuverKind
import com.example.model.MapOrientationMode
import com.example.model.NavigationPhase
import com.example.model.NavigationRoute
import com.example.model.NavigationStep
import com.example.model.PlaceSuggestion
import com.example.model.VehicleProfile
import com.example.model.VoiceAnnouncement
import com.example.service.OsmNavigationService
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class TrafficAlertUiState(
    val telemetry: DrivingTelemetry = DrivingTelemetry(
        coordinate = AlertPointsRepository.defaultCenter
    ),
    val currentSpeedLimitKmh: Int = TrafficAlertViewModel.DEFAULT_SPEED_LIMIT_KMH,
    val activeAlert: ActiveAlert? = null,
    val isOverspeeding: Boolean = false,
    val allAlertPoints: List<AlertPoint> = AlertPointsRepository.points,
    val visibleAlertPoints: List<AlertPoint> = AlertPointsRepository.points,
    // Search & destination pin
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchSuggestions: List<PlaceSuggestion> = emptyList(),
    val searchErrorRes: Int? = null,
    val pinnedDestination: GeoCoordinate? = null,
    val pinnedDestinationName: String? = null,
    // OSRM Route & Turn-by-turn navigation
    val vehicleProfile: VehicleProfile = VehicleProfile.MOTORBIKE,
    val isCalculatingRoute: Boolean = false,
    val activeRoute: NavigationRoute? = null,
    val navigationPhase: NavigationPhase = NavigationPhase.IDLE,
    val activeTurnInstruction: ActiveTurnInstruction? = null,
    // Map & HUD state
    val preferences: AlertPreferences = AlertPreferences(),
    val selectedPoint: AlertPoint? = null,
    val cameraFocusTarget: CameraFocusTarget? = null,
    val cameraBoundsTarget: CameraBoundsTarget? = null,
    val followVehicle: Boolean = true,
    val orientationMode: MapOrientationMode = MapOrientationMode.NORTH_UP,
    val mapBearingDegrees: Float = 0f,
    val hasHardwareCompass: Boolean = false,
    val compassSensorEnabled: Boolean = true,
    val hasLocationPermission: Boolean = false,
    val pendingVoiceAnnouncement: VoiceAnnouncement? = null,
    val pendingToastMessage: String? = null
)

class TrafficAlertViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = AlertPreferencesRepository(application)
    private val navigationService = OsmNavigationService()

    private val _uiState = MutableStateFlow(TrafficAlertUiState())
    val uiState: StateFlow<TrafficAlertUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var routeJob: Job? = null
    private var simulationJob: Job? = null

    private var activeStepIndex: Int = 0
    private val spokenStepThresholds = mutableSetOf<String>()
    private var lastAlertSpokenKey: String? = null
    private var lastAlertSpokenTimeMs: Long = 0L

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { state ->
                    val filtered = state.allAlertPoints.filter { it.type in prefs.enabledTypes }
                    val updatedRoute = state.activeRoute?.let { route ->
                        route.copy(
                            corridorAlertIds = findCorridorAlertIds(route.polylinePoints, filtered)
                        )
                    }
                    state.copy(
                        preferences = prefs,
                        visibleAlertPoints = filtered,
                        activeRoute = updatedRoute
                    )
                }
                evaluateTelemetry(_uiState.value.telemetry, emitVoice = false)
            }
        }
    }

    // ==================== LOCATION & PERMISSION ====================

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (!granted) {
            emitToast(getApplication<Application>().getString(R.string.toast_location_denied))
        }
    }

    fun onRealLocationUpdate(location: Location) {
        if (_uiState.value.telemetry.isSimulated) return

        val speedKmh = (location.speed * 3.6f).toInt().coerceAtLeast(0)
        // Use GPS course bearing automatically when vehicle speed > 5 km/h;
        // when slow/stationary, keep hardware compass bearing.
        val bearing = if (speedKmh > 5 && location.hasBearing()) {
            CardinalDirection.normalizeBearing(location.bearing)
        } else {
            _uiState.value.telemetry.bearing
        }
        val telemetry = DrivingTelemetry(
            coordinate = GeoCoordinate(location.latitude, location.longitude),
            speedKmh = speedKmh,
            bearing = bearing,
            hasGpsFix = true,
            isSimulated = false
        )
        evaluateTelemetry(telemetry, emitVoice = true)
    }

    // ==================== COMPASS SENSOR & ORIENTATION MODES ====================

    fun onHardwareCompassAvailability(available: Boolean) {
        _uiState.update { it.copy(hasHardwareCompass = available) }
    }

    fun setCompassSensorEnabled(enabled: Boolean) {
        _uiState.update { it.copy(compassSensorEnabled = enabled) }
    }

    fun onHardwareCompassHeading(degrees: Float) {
        val state = _uiState.value
        if (!state.compassSensorEnabled) return
        if (state.telemetry.isSimulated) return
        // When driving faster than 5 km/h, GPS course bearing takes precedence over magnetic compass
        if (state.telemetry.hasGpsFix && state.telemetry.speedKmh > 5) return

        val normalized = CardinalDirection.normalizeBearing(degrees)
        _uiState.update { current ->
            current.copy(
                telemetry = current.telemetry.copy(bearing = normalized),
                mapBearingDegrees = if (current.orientationMode == MapOrientationMode.HEADING_UP) {
                    normalized
                } else {
                    current.mapBearingDegrees
                }
            )
        }
    }

    fun toggleCompassMode() {
        val state = _uiState.value
        val context = getApplication<Application>()
        val isTiltedNorthUp = state.orientationMode == MapOrientationMode.NORTH_UP &&
            kotlin.math.abs(state.mapBearingDegrees) > 2f &&
            kotlin.math.abs(state.mapBearingDegrees - 360f) > 2f

        if (state.orientationMode == MapOrientationMode.HEADING_UP || isTiltedNorthUp) {
            _uiState.update {
                it.copy(
                    orientationMode = MapOrientationMode.NORTH_UP,
                    mapBearingDegrees = 0f
                )
            }
            emitToast(context.getString(R.string.toast_compass_north_up))
        } else {
            _uiState.update {
                it.copy(
                    orientationMode = MapOrientationMode.HEADING_UP,
                    followVehicle = true,
                    mapBearingDegrees = it.telemetry.bearing,
                    cameraFocusTarget = CameraFocusTarget(
                        coordinate = it.telemetry.coordinate,
                        zoom = 17.2f,
                        bearing = it.telemetry.bearing
                    )
                )
            }
            emitToast(context.getString(R.string.toast_compass_heading_up))
        }
    }

    fun onMapManualRotation(mapBearingDegrees: Float) {
        val normalized = CardinalDirection.normalizeBearing(mapBearingDegrees)
        _uiState.update { current ->
            current.copy(
                orientationMode = MapOrientationMode.NORTH_UP,
                mapBearingDegrees = normalized
            )
        }
    }

    // ==================== ADDRESS SEARCH (PHOTON / NOMINATIM) ====================

    fun onSearchQueryChanged(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchErrorRes = null
            )
        }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(isSearching = false, searchSuggestions = emptyList()) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(350L)
            _uiState.update { it.copy(isSearching = true, searchErrorRes = null) }
            val biasCenter = _uiState.value.telemetry.coordinate
            val result = navigationService.searchPlaces(trimmed, biasCenter)
            result.fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchSuggestions = list,
                            searchErrorRes = null
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchSuggestions = emptyList(),
                            searchErrorRes = R.string.search_error
                        )
                    }
                }
            )
        }
    }

    fun clearSearchInput() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = "",
                isSearching = false,
                searchSuggestions = emptyList(),
                searchErrorRes = null
            )
        }
    }

    fun dismissSearchSuggestions() {
        _uiState.update { it.copy(searchSuggestions = emptyList(), isSearching = false) }
    }

    fun onSelectPlaceSuggestion(suggestion: PlaceSuggestion) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = suggestion.title,
                isSearching = false,
                searchSuggestions = emptyList(),
                searchErrorRes = null,
                selectedPoint = null
            )
        }
        calculateRouteTo(
            destination = suggestion.coordinate,
            destinationName = suggestion.title
        )
    }

    // ==================== LONG-PRESS PIN & VEHICLE PROFILE ====================

    fun onMapLongPressed(coordinate: GeoCoordinate) {
        val context = getApplication<Application>()
        val fallbackLabel = context.getString(R.string.pinned_destination_default)

        _uiState.update {
            it.copy(
                pinnedDestination = coordinate,
                pinnedDestinationName = fallbackLabel,
                searchSuggestions = emptyList(),
                selectedPoint = null
            )
        }
        emitToast(context.getString(R.string.toast_pinned_destination))

        calculateRouteTo(destination = coordinate, destinationName = fallbackLabel)

        // Resolve human-readable Vietnamese street address via Nominatim reverse geocoding
        viewModelScope.launch {
            val resolvedAddress = navigationService.reverseGeocode(coordinate) ?: return@launch
            _uiState.update { state ->
                val updatedRoute = state.activeRoute?.let { r ->
                    if (r.destination == coordinate) r.copy(destinationName = resolvedAddress) else r
                }
                state.copy(
                    pinnedDestinationName = resolvedAddress,
                    searchQuery = resolvedAddress,
                    activeRoute = updatedRoute
                )
            }
        }
    }

    fun navigateToAlertPoint(point: AlertPoint) {
        _uiState.update { it.copy(selectedPoint = null) }
        calculateRouteTo(destination = point.coordinate, destinationName = point.name)
    }

    fun setVehicleProfile(profile: VehicleProfile) {
        if (_uiState.value.vehicleProfile == profile) return
        _uiState.update { it.copy(vehicleProfile = profile) }
        val existingRoute = _uiState.value.activeRoute
        if (existingRoute != null) {
            calculateRouteTo(
                destination = existingRoute.destination,
                destinationName = existingRoute.destinationName,
                autoStart = _uiState.value.navigationPhase == NavigationPhase.NAVIGATING
            )
        }
    }

    // ==================== OSRM ROUTING & DEMO ROUTE ====================

    fun requestDemoCorridorRoute() {
        calculateRouteTo(
            destination = AlertPointsRepository.demoDestination,
            destinationName = AlertPointsRepository.DEMO_DESTINATION_NAME
        )
    }

    fun calculateRouteTo(
        destination: GeoCoordinate,
        destinationName: String,
        autoStart: Boolean = false
    ) {
        routeJob?.cancel()
        stopSafetySimulationInternal(resetSpeed = false)

        val origin = _uiState.value.telemetry.coordinate
        val profile = _uiState.value.vehicleProfile

        _uiState.update {
            it.copy(
                isCalculatingRoute = true,
                pinnedDestination = destination,
                pinnedDestinationName = destinationName,
                selectedPoint = null
            )
        }

        routeJob = viewModelScope.launch {
            val result = navigationService.fetchRoute(
                origin = origin,
                destination = destination,
                destinationName = destinationName,
                vehicleProfile = profile
            )

            result.fold(
                onSuccess = { rawRoute ->
                    val corridorIds = findCorridorAlertIds(
                        rawRoute.polylinePoints,
                        _uiState.value.visibleAlertPoints
                    )
                    val route = rawRoute.copy(corridorAlertIds = corridorIds)
                    applyCalculatedRoute(route, autoStart = autoStart)
                },
                onFailure = {
                    val context = getApplication<Application>()
                    // Fallback to direct/demo corridor if demo destination requested while offline
                    if (destination == AlertPointsRepository.demoDestination) {
                        val fallbackRoute = buildOfflineDemoRoute(profile)
                        applyCalculatedRoute(fallbackRoute, autoStart = autoStart)
                    } else {
                        _uiState.update { it.copy(isCalculatingRoute = false) }
                        emitToast(context.getString(R.string.toast_route_error))
                    }
                }
            )
        }
    }

    private fun applyCalculatedRoute(route: NavigationRoute, autoStart: Boolean) {
        val context = getApplication<Application>()
        activeStepIndex = 0
        spokenStepThresholds.clear()

        val initialInstruction = buildTurnInstruction(
            route = route,
            currentCoord = _uiState.value.telemetry.coordinate
        )

        _uiState.update {
            it.copy(
                isCalculatingRoute = false,
                activeRoute = route,
                pinnedDestination = route.destination,
                pinnedDestinationName = route.destinationName,
                navigationPhase = if (autoStart) NavigationPhase.NAVIGATING else NavigationPhase.ROUTE_PREVIEW,
                activeTurnInstruction = initialInstruction,
                followVehicle = autoStart,
                cameraBoundsTarget = if (!autoStart) {
                    CameraBoundsTarget(points = route.polylinePoints)
                } else {
                    it.cameraBoundsTarget
                },
                cameraFocusTarget = if (autoStart) {
                    CameraFocusTarget(
                        coordinate = it.telemetry.coordinate,
                        zoom = 17.2f,
                        bearing = it.telemetry.bearing
                    )
                } else {
                    it.cameraFocusTarget
                }
            )
        }

        emitToast(context.getString(R.string.toast_route_drawn, route.destinationName))
    }

    // ==================== NAVIGATION CONTROLS ====================

    fun startNavigation() {
        val route = _uiState.value.activeRoute ?: return
        activeStepIndex = 0
        spokenStepThresholds.clear()

        val instruction = buildTurnInstruction(route, _uiState.value.telemetry.coordinate)
        val context = getApplication<Application>()

        _uiState.update {
            it.copy(
                navigationPhase = NavigationPhase.NAVIGATING,
                activeTurnInstruction = instruction,
                followVehicle = true,
                orientationMode = MapOrientationMode.HEADING_UP,
                mapBearingDegrees = it.telemetry.bearing,
                selectedPoint = null,
                cameraFocusTarget = CameraFocusTarget(
                    coordinate = it.telemetry.coordinate,
                    zoom = 17.4f,
                    bearing = it.telemetry.bearing
                )
            )
        }

        if (_uiState.value.preferences.voiceAlertsEnabled && instruction != null) {
            val stepText = OsmNavigationService.formatStepInstruction(
                context = context,
                step = instruction.currentStep,
                forSpeech = true
            )
            val distText = OsmNavigationService.formatSpokenDistance(instruction.distanceToManeuverMeters)
            val msg = if (instruction.currentStep.kind == ManeuverKind.DEPART) {
                stepText
            } else {
                context.getString(R.string.tts_nav_step, distText, stepText)
            }
            emitVoice(VoiceAnnouncement(key = "nav_start", message = msg, priority = 1))
        }
    }

    fun endNavigationAndClearRoute() {
        routeJob?.cancel()
        stopSafetySimulationInternal(resetSpeed = true)
        activeStepIndex = 0
        spokenStepThresholds.clear()

        val context = getApplication<Application>()
        _uiState.update {
            it.copy(
                activeRoute = null,
                pinnedDestination = null,
                pinnedDestinationName = null,
                navigationPhase = NavigationPhase.IDLE,
                activeTurnInstruction = null,
                isCalculatingRoute = false,
                followVehicle = true
            )
        }
        emitToast(context.getString(R.string.toast_route_cleared))
    }

    // ==================== SAFETY SIMULATION ALONG ACTIVE ROUTE ====================

    fun toggleSafetySimulation() {
        if (_uiState.value.telemetry.isSimulated) {
            stopSafetySimulationInternal(resetSpeed = true)
            return
        }

        val currentRoute = _uiState.value.activeRoute
        if (currentRoute != null && currentRoute.polylinePoints.size >= 2) {
            startRouteSimulation(currentRoute)
        } else {
            // Build an OSRM route along the Cộng Hòa -> Tân Sơn Nhất corridor and simulate along it
            viewModelScope.launch {
                _uiState.update { it.copy(isCalculatingRoute = true) }
                val origin = AlertPointsRepository.demoRouteWaypoints.first()
                val dest = AlertPointsRepository.demoDestination
                val profile = _uiState.value.vehicleProfile
                val fetched = navigationService.fetchRoute(
                    origin = origin,
                    destination = dest,
                    destinationName = AlertPointsRepository.DEMO_DESTINATION_NAME,
                    vehicleProfile = profile
                ).getOrElse { buildOfflineDemoRoute(profile) }

                val routeWithCorridor = fetched.copy(
                    corridorAlertIds = findCorridorAlertIds(
                        fetched.polylinePoints,
                        _uiState.value.visibleAlertPoints
                    )
                )
                applyCalculatedRoute(routeWithCorridor, autoStart = true)
                startRouteSimulation(routeWithCorridor)
            }
        }
    }

    fun startRouteSimulation(route: NavigationRoute) {
        simulationJob?.cancel()
        activeStepIndex = 0
        spokenStepThresholds.clear()

        val smoothTrack = resamplePolyline(route.polylinePoints, stepMeters = 22.0)
        if (smoothTrack.size < 2) return

        _uiState.update {
            it.copy(
                navigationPhase = NavigationPhase.NAVIGATING,
                followVehicle = true,
                orientationMode = MapOrientationMode.HEADING_UP,
                selectedPoint = null
            )
        }

        // Speak the initial cardinal-direction departure instruction when simulation starts
        val initialStep = route.steps.firstOrNull()
        if (_uiState.value.preferences.voiceAlertsEnabled && initialStep != null) {
            val context = getApplication<Application>()
            val departText = OsmNavigationService.formatStepInstruction(
                context = context,
                step = initialStep,
                forSpeech = true
            )
            emitVoice(VoiceAnnouncement(key = "sim_depart_${route.destinationName}", message = departText, priority = 1))
        }

        simulationJob = viewModelScope.launch {
            var idx = 0
            while (isActive && idx < smoothTrack.lastIndex) {
                val current = smoothTrack[idx]
                val next = smoothTrack[min(idx + 1, smoothTrack.lastIndex)]
                val bearing = computeBearing(current, next)

                // Realistic urban driving speed that gently fluctuates so drivers can safely preview
                // both turn-by-turn guidance and speed camera / overspeed warnings.
                val phaseMod = idx % 24
                val speedKmh = when {
                    idx >= smoothTrack.lastIndex - 3 -> 20
                    phaseMod in 9..13 -> 55
                    else -> 44 + (idx % 5)
                }

                val telemetry = DrivingTelemetry(
                    coordinate = current,
                    speedKmh = speedKmh,
                    bearing = bearing,
                    hasGpsFix = true,
                    isSimulated = true
                )
                evaluateTelemetry(telemetry, emitVoice = true)

                idx++
                delay(420L)
            }

            // Final arrival point
            if (isActive) {
                val end = smoothTrack.last()
                evaluateTelemetry(
                    DrivingTelemetry(
                        coordinate = end,
                        speedKmh = 0,
                        bearing = _uiState.value.telemetry.bearing,
                        hasGpsFix = true,
                        isSimulated = true
                    ),
                    emitVoice = true
                )
            }
        }
    }

    private fun stopSafetySimulationInternal(resetSpeed: Boolean) {
        simulationJob?.cancel()
        simulationJob = null
        _uiState.update { state ->
            state.copy(
                telemetry = state.telemetry.copy(
                    speedKmh = if (resetSpeed) 0 else state.telemetry.speedKmh,
                    isSimulated = false
                ),
                isOverspeeding = false
            )
        }
    }

    // ==================== CORE TELEMETRY, CORRIDOR ALERTS & TURN-BY-TURN ====================

    private fun evaluateTelemetry(telemetry: DrivingTelemetry, emitVoice: Boolean) {
        val state = _uiState.value
        val radiusMultiplier = state.preferences.radiusMultiplier
        val route = state.activeRoute
        val corridorIds = route?.corridorAlertIds.orEmpty()

        // 1. Evaluate nearby speed cameras / no-stopping / speed zones (prioritizing points along route)
        var nearestPoint: AlertPoint? = null
        var minWeightedDist = Float.MAX_VALUE
        var actualMinDist = Float.MAX_VALUE
        var nearestRadius = 300f

        for (point in state.visibleAlertPoints) {
            val dist = distanceMeters(telemetry.coordinate, point.coordinate)
            val effectiveRadius = point.alertRadiusMeters * radiusMultiplier
            if (dist <= effectiveRadius) {
                val isCorridor = point.id in corridorIds
                // Favor points on the active route corridor when navigating
                val weightedDist = if (isCorridor) dist * 0.7f else dist
                if (weightedDist < minWeightedDist) {
                    minWeightedDist = weightedDist
                    actualMinDist = dist
                    nearestPoint = point
                    nearestRadius = effectiveRadius
                }
            }
        }

        val activeAlert = nearestPoint?.let {
            ActiveAlert(
                point = it,
                distanceMeters = actualMinDist.toInt(),
                effectiveRadiusMeters = nearestRadius,
                isOnRouteCorridor = it.id in corridorIds
            )
        }

        val newSpeedLimit = nearestPoint?.speedLimitKmh ?: DEFAULT_SPEED_LIMIT_KMH
        val overspeeding = telemetry.speedKmh > newSpeedLimit

        // 2. Evaluate Turn-by-Turn Navigation progress when navigating
        var updatedPhase = state.navigationPhase
        var turnInstruction = state.activeTurnInstruction
        var navVoice: VoiceAnnouncement? = null

        if (route != null && state.navigationPhase == NavigationPhase.NAVIGATING) {
            val distToDestination = distanceMeters(telemetry.coordinate, route.destination)
            if (distToDestination <= 35f && route.steps.isNotEmpty()) {
                updatedPhase = NavigationPhase.ARRIVED
                val arriveStep = route.steps.last()
                turnInstruction = ActiveTurnInstruction(
                    currentStep = arriveStep,
                    nextStep = null,
                    distanceToManeuverMeters = 0,
                    remainingDistanceMeters = 0.0,
                    remainingDurationSeconds = 0.0
                )
                val arrivalKey = "nav_arrived_${route.destinationName}"
                if (emitVoice && spokenStepThresholds.add(arrivalKey)) {
                    val context = getApplication<Application>()
                    navVoice = VoiceAnnouncement(
                        key = arrivalKey,
                        message = context.getString(R.string.nav_arrived_tts, route.destinationName),
                        priority = 2
                    )
                }
            } else {
                advanceStepIndexIfNeeded(route, telemetry.coordinate)
                turnInstruction = buildTurnInstruction(route, telemetry.coordinate)

                if (emitVoice && turnInstruction != null) {
                    navVoice = evaluateTurnVoiceAnnouncement(turnInstruction)
                }
            }
        }

        // 3. Fuse Voice Announcements (Overspeed > Traffic Camera Alert > Turn-by-Turn Guidance)
        var announcement: VoiceAnnouncement? = state.pendingVoiceAnnouncement
        if (emitVoice && state.preferences.voiceAlertsEnabled) {
            val context = getApplication<Application>()
            val safetyVoice = when {
                overspeeding -> buildAlertVoiceIfEligible(
                    key = "overspeed_$newSpeedLimit",
                    message = context.getString(R.string.tts_overspeed, newSpeedLimit),
                    priority = 3
                )
                activeAlert != null -> {
                    val typeTitle = context.getString(activeAlert.point.type.titleRes)
                    buildAlertVoiceIfEligible(
                        key = activeAlert.point.id,
                        message = context.getString(
                            R.string.tts_alert_ahead,
                            activeAlert.distanceMeters,
                            typeTitle
                        ),
                        priority = 2
                    )
                }
                else -> null
            }

            if (safetyVoice != null) {
                announcement = safetyVoice
            } else if (navVoice != null) {
                announcement = navVoice
            }
        }

        _uiState.update { current ->
            val updatedMapBearing = if (current.orientationMode == MapOrientationMode.HEADING_UP) {
                telemetry.bearing
            } else {
                current.mapBearingDegrees
            }
            current.copy(
                telemetry = telemetry,
                mapBearingDegrees = updatedMapBearing,
                currentSpeedLimitKmh = newSpeedLimit,
                activeAlert = activeAlert,
                isOverspeeding = overspeeding,
                navigationPhase = updatedPhase,
                activeTurnInstruction = turnInstruction,
                pendingVoiceAnnouncement = announcement
            )
        }
    }

    private fun advanceStepIndexIfNeeded(route: NavigationRoute, coord: GeoCoordinate) {
        val steps = route.steps
        if (steps.isEmpty()) return

        // Move past the initial depart step once moving toward step 1
        if (activeStepIndex == 0 && steps.size > 1) {
            val distToDepart = distanceMeters(coord, steps[0].maneuverLocation)
            val distToNext = distanceMeters(coord, steps[1].maneuverLocation)
            if (distToDepart > 30f || distToNext < 40f) {
                activeStepIndex = 1
            }
        }

        while (activeStepIndex < steps.lastIndex) {
            val currentManeuver = steps[activeStepIndex].maneuverLocation
            val distToCurrent = distanceMeters(coord, currentManeuver)
            if (distToCurrent <= 28f) {
                activeStepIndex++
            } else {
                break
            }
        }
    }

    private fun buildTurnInstruction(
        route: NavigationRoute,
        currentCoord: GeoCoordinate
    ): ActiveTurnInstruction? {
        val steps = route.steps
        if (steps.isEmpty()) return null

        val safeIndex = activeStepIndex.coerceIn(0, steps.lastIndex)
        val currentStep = steps[safeIndex]
        val nextStep = steps.getOrNull(safeIndex + 1)

        val distToManeuver = distanceMeters(currentCoord, currentStep.maneuverLocation).toInt()

        var remainingDist = distToManeuver.toDouble()
        var remainingDur = if (currentStep.distanceMeters > 1.0) {
            currentStep.durationSeconds * (distToManeuver / currentStep.distanceMeters).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        for (i in safeIndex until steps.lastIndex) {
            remainingDist += steps[i].distanceMeters
            remainingDur += steps[i].durationSeconds
        }

        // Clamp remaining values so they never exceed total route metrics
        remainingDist = remainingDist.coerceAtMost(route.totalDistanceMeters)
        remainingDur = remainingDur.coerceIn(30.0, max(30.0, route.totalDurationSeconds))

        return ActiveTurnInstruction(
            currentStep = currentStep,
            nextStep = nextStep,
            distanceToManeuverMeters = distToManeuver,
            remainingDistanceMeters = remainingDist,
            remainingDurationSeconds = remainingDur
        )
    }

    private fun evaluateTurnVoiceAnnouncement(instruction: ActiveTurnInstruction): VoiceAnnouncement? {
        val step = instruction.currentStep
        if (step.kind == ManeuverKind.DEPART) return null

        val dist = instruction.distanceToManeuverMeters
        val bucket = when {
            dist <= 75 -> "near"
            dist in 180..320 -> "far"
            else -> return null
        }

        val token = "step_${step.index}_$bucket"
        if (!spokenStepThresholds.add(token)) return null

        val context = getApplication<Application>()
        val instructionText = OsmNavigationService.formatStepInstruction(
            context = context,
            step = step,
            forSpeech = true
        )
        val spokenDist = OsmNavigationService.formatSpokenDistance(dist)
        val message = context.getString(R.string.tts_nav_step, spokenDist, instructionText)
        return VoiceAnnouncement(key = token, message = message, priority = 1)
    }

    private fun buildAlertVoiceIfEligible(
        key: String,
        message: String,
        priority: Int
    ): VoiceAnnouncement? {
        val now = System.currentTimeMillis()
        if (key == lastAlertSpokenKey && (now - lastAlertSpokenTimeMs) < 15_000L) {
            return null
        }
        lastAlertSpokenKey = key
        lastAlertSpokenTimeMs = now
        return VoiceAnnouncement(
            key = key,
            message = message,
            priority = priority,
            timestampMs = now
        )
    }

    private fun emitVoice(announcement: VoiceAnnouncement) {
        _uiState.update { it.copy(pendingVoiceAnnouncement = announcement) }
    }

    private fun emitToast(message: String) {
        _uiState.update { it.copy(pendingToastMessage = message) }
    }

    fun consumeVoiceAnnouncement() {
        _uiState.update { it.copy(pendingVoiceAnnouncement = null) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(pendingToastMessage = null) }
    }

    // ==================== MAP CAMERA & PREFERENCES ====================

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
                    zoom = 17.0f,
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

    private fun buildOfflineDemoRoute(profile: VehicleProfile): NavigationRoute {
        val pts = AlertPointsRepository.demoRouteWaypoints
        val totalDist = computePolylineDistanceMeters(pts)
        val bearing0 = computeBearing(pts.first(), pts[3])
        val bearing1 = computeBearing(pts[3], pts.last())
        val steps = listOf(
            NavigationStep(
                index = 0,
                kind = ManeuverKind.DEPART,
                roadName = "Đường Cộng Hòa",
                distanceMeters = 850.0,
                durationSeconds = 95.0,
                maneuverLocation = pts.first(),
                bearingAfterDegrees = bearing0
            ),
            NavigationStep(
                index = 1,
                kind = ManeuverKind.SLIGHT_LEFT,
                roadName = "Đường Trường Sơn",
                distanceMeters = 900.0,
                durationSeconds = 110.0,
                maneuverLocation = pts[3],
                bearingAfterDegrees = bearing1
            ),
            NavigationStep(
                index = 2,
                kind = ManeuverKind.ARRIVE,
                roadName = AlertPointsRepository.DEMO_DESTINATION_NAME,
                distanceMeters = 0.0,
                durationSeconds = 0.0,
                maneuverLocation = pts.last()
            )
        )
        return NavigationRoute(
            destinationName = AlertPointsRepository.DEMO_DESTINATION_NAME,
            destination = pts.last(),
            vehicleProfile = profile,
            polylinePoints = pts,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = 210.0,
            corridorAlertIds = findCorridorAlertIds(pts, _uiState.value.visibleAlertPoints)
        )
    }

    override fun onCleared() {
        super.onCleared()
        searchJob?.cancel()
        routeJob?.cancel()
        simulationJob?.cancel()
    }

    companion object {
        const val DEFAULT_SPEED_LIMIT_KMH = 60
        private const val CORRIDOR_BUFFER_METERS = 150.0

        fun distanceMeters(a: GeoCoordinate, b: GeoCoordinate): Float {
            val result = FloatArray(1)
            Location.distanceBetween(a.lat, a.lng, b.lat, b.lng, result)
            return result[0]
        }

        fun findCorridorAlertIds(
            polyline: List<GeoCoordinate>,
            points: List<AlertPoint>
        ): Set<String> {
            if (polyline.size < 2) return emptySet()
            return points.filter { point ->
                distancePointToPolylineMeters(point.coordinate, polyline) <= CORRIDOR_BUFFER_METERS
            }.map { it.id }.toSet()
        }

        private fun distancePointToPolylineMeters(
            point: GeoCoordinate,
            polyline: List<GeoCoordinate>
        ): Double {
            var minDist = Double.MAX_VALUE
            val cosLat = cos(Math.toRadians(point.lat))
            val metersPerDegLat = 111_320.0
            val metersPerDegLng = 111_320.0 * cosLat

            val px = point.lng * metersPerDegLng
            val py = point.lat * metersPerDegLat

            for (i in 0 until polyline.lastIndex) {
                val a = polyline[i]
                val b = polyline[i + 1]
                val ax = a.lng * metersPerDegLng
                val ay = a.lat * metersPerDegLat
                val bx = b.lng * metersPerDegLng
                val by = b.lat * metersPerDegLat

                val dx = bx - ax
                val dy = by - ay
                val lenSq = dx * dx + dy * dy
                val t = if (lenSq < 1e-6) {
                    0.0
                } else {
                    (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
                }
                val projX = ax + t * dx
                val projY = ay + t * dy
                val dist = sqrt((px - projX) * (px - projX) + (py - projY) * (py - projY))
                if (dist < minDist) {
                    minDist = dist
                }
            }
            return minDist
        }

        private fun computePolylineDistanceMeters(points: List<GeoCoordinate>): Double {
            if (points.size < 2) return 0.0
            var total = 0.0
            for (i in 0 until points.lastIndex) {
                total += distanceMeters(points[i], points[i + 1])
            }
            return total
        }

        private fun resamplePolyline(
            points: List<GeoCoordinate>,
            stepMeters: Double
        ): List<GeoCoordinate> {
            if (points.size < 2) return points
            val output = mutableListOf(points.first())
            for (i in 0 until points.lastIndex) {
                val a = points[i]
                val b = points[i + 1]
                val segDist = distanceMeters(a, b).toDouble()
                val subSteps = max(1, (segDist / stepMeters).toInt())
                for (s in 1..subSteps) {
                    val f = s.toDouble() / subSteps
                    output.add(
                        GeoCoordinate(
                            lat = a.lat + (b.lat - a.lat) * f,
                            lng = a.lng + (b.lng - a.lng) * f
                        )
                    )
                }
            }
            return output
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
