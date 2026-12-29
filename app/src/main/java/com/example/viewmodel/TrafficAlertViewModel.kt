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
import com.example.model.AlertFilterGroup
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertSource
import com.example.model.AlertType
import com.example.model.ApplicableVehicles
import com.example.model.CameraBoundsTarget
import com.example.model.CameraFocusTarget
import com.example.model.CardinalDirection
import com.example.model.DrivingTelemetry
import com.example.model.GeoCoordinate
import com.example.model.ManeuverKind
import com.example.model.MapCameraView
import com.example.model.MapDataSource
import com.example.model.MapOrientationMode
import com.example.model.MapThemeStyle
import com.example.model.MapZoomCommand
import com.example.model.NavigationPhase
import com.example.model.NavigationRoute
import com.example.model.NavigationStep
import com.example.model.PlaceSuggestion
import com.example.model.RoadEnvironment
import com.example.model.SignMarkerSize
import com.example.model.VehicleProfile
import com.example.model.VoiceAnnouncement
import com.example.service.OsmNavigationService
import com.example.service.OverpassAlertService
import java.util.Calendar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.cos

data class TrafficAlertUiState(
    val telemetry: DrivingTelemetry = DrivingTelemetry(
        coordinate = AlertPointsRepository.defaultCenter
    ),
    val currentSpeedLimitKmh: Int = TrafficAlertViewModel.DEFAULT_SPEED_LIMIT_KMH,
    val activeAlert: ActiveAlert? = null,
    val nearbyAlerts: List<ActiveAlert> = emptyList(),
    val isOverspeeding: Boolean = false,
    // 3 Alert Data Sources
    val defaultAlertPoints: List<AlertPoint> = AlertPointsRepository.points,
    val overpassAlertPoints: List<AlertPoint> = emptyList(),
    val customAlertPoints: List<AlertPoint> = emptyList(),
    val allAlertPoints: List<AlertPoint> = AlertPointsRepository.points,
    val visibleAlertPoints: List<AlertPoint> = AlertPointsRepository.points,
    val isScanningOverpass: Boolean = false,
    // Search & destination pin
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchSuggestions: List<PlaceSuggestion> = emptyList(),
    val hasCompletedEmptySearch: Boolean = false,
    val searchErrorRes: Int? = null,
    val isResolvingGmapInput: Boolean = false,
    val gmapInputError: String? = null,
    val pinnedDestination: GeoCoordinate? = null,
    val pinnedDestinationName: String? = null,
    // Multi-Route OSRM & Turn-by-Turn Navigation
    val vehicleProfile: VehicleProfile = VehicleProfile.MOTORBIKE,
    val isCalculatingRoute: Boolean = false,
    val isRerouting: Boolean = false,
    val alternativeRoutes: List<NavigationRoute> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val navigationPhase: NavigationPhase = NavigationPhase.IDLE,
    val activeTurnInstruction: ActiveTurnInstruction? = null,
    // Map, Compass & HUD State
    val preferences: AlertPreferences = AlertPreferences(),
    val selectedPoint: AlertPoint? = null,
    val cameraFocusTarget: CameraFocusTarget? = null,
    val cameraBoundsTarget: CameraBoundsTarget? = null,
    val mapZoomCommand: MapZoomCommand? = null,
    val followVehicle: Boolean = true,
    val orientationMode: MapOrientationMode = MapOrientationMode.NORTH_UP,
    val mapBearingDegrees: Float = 0f,
    val hasHardwareCompass: Boolean = false,
    val compassSensorEnabled: Boolean = true,
    val hasLocationPermission: Boolean = false,
    val pendingVoiceAnnouncement: VoiceAnnouncement? = null,
    val pendingToastMessage: String? = null
) {
    val activeRoute: NavigationRoute?
        get() = alternativeRoutes.getOrNull(selectedRouteIndex)

    val isDangerAlertActive: Boolean
        get() = isOverspeeding || (activeAlert?.point?.type?.isHighPriorityDanger == true)

    val isDarkMapEffective: Boolean
        get() = preferences.isDarkMapActive(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
}

class TrafficAlertViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = AlertPreferencesRepository(application)
    private val navigationService = OsmNavigationService(application)
    private val overpassService = OverpassAlertService()

    private val _uiState = MutableStateFlow(TrafficAlertUiState())
    val uiState: StateFlow<TrafficAlertUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var gmapResolveJob: Job? = null
    private var routeJob: Job? = null
    private var simulationJob: Job? = null
    private var overpassJob: Job? = null

    private var activeStepIndex: Int = 0
    private val spokenStepThresholds = mutableSetOf<String>()
    private var lastAlertSpokenKey: String? = null
    private var lastAlertSpokenTimeMs: Long = 0L
    private var hasAppliedInitialOrientation: Boolean = false
    private var consecutiveOffRouteCount: Int = 0
    private var consecutiveWrongWayCount: Int = 0
    private var minDistToCurrentManeuver: Int = Int.MAX_VALUE
    private var trackedManeuverStepIndex: Int = -1
    private var lastRerouteTimeMs: Long = 0L

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                val wasOverpassEnabled = _uiState.value.preferences.overpassScanEnabled
                val applyOrientationNow = !hasAppliedInitialOrientation
                hasAppliedInitialOrientation = true

                _uiState.update { state ->
                    val nextOrientation = if (applyOrientationNow) {
                        prefs.defaultOrientationMode
                    } else {
                        state.orientationMode
                    }
                    val nextBearing = if (applyOrientationNow) {
                        if (nextOrientation == MapOrientationMode.HEADING_UP) state.telemetry.bearing else 0f
                    } else {
                        state.mapBearingDegrees
                    }
                    rebuildMergedPoints(
                        state.copy(
                            preferences = prefs,
                            vehicleProfile = prefs.vehicleProfile,
                            orientationMode = nextOrientation,
                            mapBearingDegrees = nextBearing
                        )
                    )
                }
                if (prefs.overpassScanEnabled && !wasOverpassEnabled) {
                    scanOverpassAroundCurrent(forceRefresh = false)
                } else if (!prefs.overpassScanEnabled && wasOverpassEnabled) {
                    _uiState.update { state ->
                        rebuildMergedPoints(state.copy(overpassAlertPoints = emptyList()))
                    }
                }
                evaluateTelemetry(_uiState.value.telemetry, emitVoice = false)
            }
        }

        viewModelScope.launch {
            preferencesRepository.customPointsFlow.collect { custom ->
                _uiState.update { state ->
                    rebuildMergedPoints(state.copy(customAlertPoints = custom))
                }
            }
        }
    }

    private fun rebuildMergedPoints(state: TrafficAlertUiState): TrafficAlertUiState {
        val activeVehicle = state.preferences.vehicleProfile
        val combined = buildList {
            addAll(state.defaultAlertPoints)
            if (state.preferences.overpassScanEnabled) {
                addAll(state.overpassAlertPoints)
            }
            addAll(state.customAlertPoints)
        }
        val visible = combined.filter {
            it.type.group in state.preferences.enabledGroups && it.appliesTo(activeVehicle)
        }
        val updatedRoutes = state.alternativeRoutes.map { route ->
            attachCorridorAlerts(route, visible)
        }
        return state.copy(
            allAlertPoints = combined,
            visibleAlertPoints = visible,
            alternativeRoutes = updatedRoutes
        )
    }

    // ==================== LOCATION & COMPASS ====================

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (!granted) {
            emitToast(getApplication<Application>().getString(R.string.toast_location_denied))
        }
    }

    fun onRealLocationUpdate(location: Location) {
        if (_uiState.value.telemetry.isSimulated) return

        val speedKmh = (location.speed * 3.6f).toInt().coerceAtLeast(0)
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

        if (_uiState.value.preferences.overpassScanEnabled && !_uiState.value.isScanningOverpass) {
            scanOverpassAroundCurrent(forceRefresh = false)
        }
    }

    fun onHardwareCompassAvailability(available: Boolean) {
        _uiState.update { it.copy(hasHardwareCompass = available) }
    }

    fun setCompassSensorEnabled(enabled: Boolean) {
        _uiState.update { it.copy(compassSensorEnabled = enabled) }
    }

    fun onHardwareCompassHeading(degrees: Float) {
        val state = _uiState.value
        if (!state.compassSensorEnabled || state.telemetry.isSimulated) return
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
            abs(state.mapBearingDegrees) > 2f &&
            abs(state.mapBearingDegrees - 360f) > 2f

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

    // ==================== OVERPASS API SCANNER (OSM) ====================

    fun toggleOverpassScan() {
        val next = !_uiState.value.preferences.overpassScanEnabled
        viewModelScope.launch { preferencesRepository.setOverpassScanEnabled(next) }
    }

    fun setOverpassScanEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setOverpassScanEnabled(enabled) }
    }

    fun scanOverpassAroundCurrent(forceRefresh: Boolean = true) {
        overpassJob?.cancel()
        val center = _uiState.value.activeRoute?.polylinePoints?.let { pts ->
            pts.getOrNull(pts.size / 2)
        } ?: _uiState.value.telemetry.coordinate

        overpassJob = viewModelScope.launch {
            val context = getApplication<Application>()
            _uiState.update { it.copy(isScanningOverpass = true) }
            if (forceRefresh) {
                emitToast(context.getString(R.string.overpass_scanning_toast))
            }

            val result = overpassService.fetchNearbySignalsAndCameras(
                center = center,
                radiusMeters = 2000,
                forceRefresh = forceRefresh
            )
            result.fold(
                onSuccess = { fetched ->
                    _uiState.update { state ->
                        rebuildMergedPoints(
                            state.copy(
                                isScanningOverpass = false,
                                overpassAlertPoints = fetched
                            )
                        )
                    }
                    if (forceRefresh) {
                        emitToast(context.getString(R.string.overpass_loaded_toast, fetched.size))
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isScanningOverpass = false) }
                    if (forceRefresh) {
                        emitToast(context.getString(R.string.overpass_error_toast))
                    }
                }
            )
        }
    }

    // ==================== PERSONAL CUSTOM POINTS & JSON BACKUP ====================

    fun addCustomAlertPoint(
        type: AlertType,
        customName: String,
        speedLimitKmh: Int,
        applicableVehicles: ApplicableVehicles = ApplicableVehicles.ALL,
        coordinate: GeoCoordinate = _uiState.value.telemetry.coordinate
    ) {
        val context = getApplication<Application>()
        val cleanName = customName.trim().ifBlank { context.getString(type.titleRes) }
        val safeSpeed = speedLimitKmh.coerceIn(30, 120)
        val motoSpeed = if (applicableVehicles == ApplicableVehicles.MOTO) safeSpeed else safeSpeed.coerceAtMost(70)
        val newPoint = AlertPoint(
            id = "user_${System.currentTimeMillis()}",
            name = cleanName,
            roadName = String.format("%.4f, %.4f", coordinate.lat, coordinate.lng),
            lat = coordinate.lat,
            lng = coordinate.lng,
            type = type,
            speedLimitKmh = safeSpeed,
            speedLimitCar = safeSpeed,
            speedLimitMoto = motoSpeed,
            applicableVehicles = applicableVehicles,
            alertRadiusMeters = if (type.isHighPriorityDanger) 350f else 250f,
            source = AlertSource.USER_CUSTOM
        )
        val updatedList = _uiState.value.customAlertPoints + newPoint
        viewModelScope.launch {
            preferencesRepository.saveCustomPoints(updatedList)
            emitToast(context.getString(R.string.report_saved_toast))
        }
        _uiState.update {
            it.copy(
                selectedPoint = newPoint,
                cameraFocusTarget = CameraFocusTarget(coordinate = coordinate, zoom = 17.0f)
            )
        }
    }

    fun deleteCustomAlertPoint(pointId: String) {
        val context = getApplication<Application>()
        val updated = _uiState.value.customAlertPoints.filterNot { it.id == pointId }
        viewModelScope.launch {
            preferencesRepository.saveCustomPoints(updated)
            emitToast(context.getString(R.string.report_deleted_toast))
        }
        _uiState.update {
            if (it.selectedPoint?.id == pointId) it.copy(selectedPoint = null) else it
        }
    }

    fun buildExportJson(): String {
        return AlertPreferencesRepository.serializeCustomPointsJson(_uiState.value.customAlertPoints)
    }

    fun importCustomPointsFromJson(rawJson: String) {
        val context = getApplication<Application>()
        val imported = AlertPreferencesRepository.parseCustomPointsJson(rawJson)
        if (imported.isEmpty()) {
            emitToast(context.getString(R.string.backup_io_error))
            return
        }
        val existingIds = _uiState.value.customAlertPoints.map { it.id }.toSet()
        val merged = _uiState.value.customAlertPoints + imported.filterNot { it.id in existingIds }
        viewModelScope.launch {
            preferencesRepository.saveCustomPoints(merged)
            emitToast(context.getString(R.string.backup_import_success, imported.size))
        }
    }

    fun showToastMessage(message: String) {
        emitToast(message)
    }

    // ==================== ADDRESS SEARCH (PHOTON / NOMINATIM) ====================

    fun onSearchQueryChanged(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchErrorRes = null,
                hasCompletedEmptySearch = false
            )
        }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchSuggestions = emptyList(),
                    hasCompletedEmptySearch = false
                )
            }
            return
        }

        searchJob = viewModelScope.launch {
            delay(350L)
            _uiState.update {
                it.copy(
                    isSearching = true,
                    searchErrorRes = null,
                    hasCompletedEmptySearch = false
                )
            }
            val result = navigationService.searchPlaces(trimmed, _uiState.value.telemetry.coordinate)
            result.fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchSuggestions = list,
                            hasCompletedEmptySearch = list.isEmpty(),
                            searchErrorRes = null
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchSuggestions = emptyList(),
                            hasCompletedEmptySearch = false,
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
                hasCompletedEmptySearch = false,
                searchErrorRes = null
            )
        }
    }

    fun dismissSearchSuggestions() {
        _uiState.update {
            it.copy(
                searchSuggestions = emptyList(),
                hasCompletedEmptySearch = false,
                isSearching = false
            )
        }
    }

    fun onSelectPlaceSuggestion(suggestion: PlaceSuggestion) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = suggestion.title,
                isSearching = false,
                searchSuggestions = emptyList(),
                hasCompletedEmptySearch = false,
                searchErrorRes = null,
                selectedPoint = null
            )
        }
        calculateRoutesTo(destination = suggestion.coordinate, destinationName = suggestion.title)
    }

    fun clearGmapInputError() {
        _uiState.update { it.copy(gmapInputError = null) }
    }

    fun navigateByGmapInput(rawInput: String, onSuccess: () -> Unit) {
        val context = getApplication<Application>()
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(gmapInputError = context.getString(R.string.gmap_coord_error_invalid))
            }
            return
        }

        gmapResolveJob?.cancel()
        gmapResolveJob = viewModelScope.launch {
            _uiState.update { it.copy(isResolvingGmapInput = true, gmapInputError = null) }
            val result = navigationService.resolveCoordinateOrGmapLink(
                rawInput = trimmed,
                biasCenter = _uiState.value.telemetry.coordinate
            )
            result.fold(
                onSuccess = { place ->
                    _uiState.update {
                        it.copy(
                            isResolvingGmapInput = false,
                            gmapInputError = null,
                            searchQuery = place.title,
                            searchSuggestions = emptyList(),
                            selectedPoint = null
                        )
                    }
                    onSuccess()
                    calculateRoutesTo(destination = place.coordinate, destinationName = place.title)
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            isResolvingGmapInput = false,
                            gmapInputError = context.getString(R.string.gmap_coord_error_invalid)
                        )
                    }
                }
            )
        }
    }

    fun handleSharedLocationIntent(
        sharedText: String?,
        subject: String?,
        dataUri: String?
    ) {
        if (sharedText.isNullOrBlank() && subject.isNullOrBlank() && dataUri.isNullOrBlank()) {
            return
        }
        val context = getApplication<Application>()
        searchJob?.cancel()
        gmapResolveJob?.cancel()

        _uiState.update {
            it.copy(
                isCalculatingRoute = true,
                searchSuggestions = emptyList(),
                hasCompletedEmptySearch = false,
                selectedPoint = null
            )
        }
        emitToast(context.getString(R.string.toast_receiving_shared_gmap))

        gmapResolveJob = viewModelScope.launch {
            val result = navigationService.resolveSharedLocation(
                rawText = sharedText,
                subjectLabel = subject,
                dataUri = dataUri,
                biasCenter = _uiState.value.telemetry.coordinate
            )
            result.fold(
                onSuccess = { place ->
                    _uiState.update {
                        it.copy(
                            searchQuery = place.title,
                            searchSuggestions = emptyList(),
                            hasCompletedEmptySearch = false,
                            selectedPoint = null
                        )
                    }
                    calculateRoutesTo(destination = place.coordinate, destinationName = place.title)
                },
                onFailure = {
                    _uiState.update { it.copy(isCalculatingRoute = false) }
                    emitToast(context.getString(R.string.toast_shared_gmap_error))
                }
            )
        }
    }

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
        calculateRoutesTo(destination = coordinate, destinationName = fallbackLabel)

        viewModelScope.launch {
            val resolvedAddress = navigationService.reverseGeocode(coordinate) ?: return@launch
            _uiState.update { state ->
                val updatedRoutes = state.alternativeRoutes.map { r ->
                    if (r.destination == coordinate) r.copy(destinationName = resolvedAddress) else r
                }
                state.copy(
                    pinnedDestinationName = resolvedAddress,
                    searchQuery = resolvedAddress,
                    alternativeRoutes = updatedRoutes
                )
            }
        }
    }

    fun navigateToAlertPoint(point: AlertPoint) {
        _uiState.update { it.copy(selectedPoint = null) }
        calculateRoutesTo(destination = point.coordinate, destinationName = point.name)
    }

    fun toggleVehicleProfile() {
        val next = if (_uiState.value.vehicleProfile == VehicleProfile.MOTORBIKE) {
            VehicleProfile.CAR
        } else {
            VehicleProfile.MOTORBIKE
        }
        setVehicleProfile(next)
    }

    fun setVehicleProfile(profile: VehicleProfile) {
        if (_uiState.value.vehicleProfile == profile) return
        val context = getApplication<Application>()
        _uiState.update { state ->
            rebuildMergedPoints(
                state.copy(
                    vehicleProfile = profile,
                    preferences = state.preferences.copy(vehicleProfile = profile)
                )
            )
        }
        viewModelScope.launch { preferencesRepository.setVehicleProfile(profile) }
        evaluateTelemetry(_uiState.value.telemetry, emitVoice = false)

        val message = context.getString(
            if (profile == VehicleProfile.MOTORBIKE) {
                R.string.tts_switched_motorbike
            } else {
                R.string.tts_switched_car
            }
        )
        emitToast(message)
        if (_uiState.value.preferences.voiceAlertsEnabled) {
            emitVoice(
                VoiceAnnouncement(
                    key = "vehicle_mode_${profile.name}_${System.currentTimeMillis()}",
                    message = message,
                    playDangerBeep = false,
                    priority = 2
                )
            )
        }

        val existingRoute = _uiState.value.activeRoute
        if (existingRoute != null) {
            calculateRoutesTo(
                destination = existingRoute.destination,
                destinationName = existingRoute.destinationName,
                autoStart = _uiState.value.navigationPhase == NavigationPhase.NAVIGATING
            )
        }
    }

    // ==================== MULTI-ROUTE OSRM (UP TO 3 ALTERNATIVES) ====================

    fun requestDemoCorridorRoute() {
        calculateRoutesTo(
            destination = AlertPointsRepository.demoDestination,
            destinationName = AlertPointsRepository.DEMO_DESTINATION_NAME
        )
    }

    fun calculateRoutesTo(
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
            val result = navigationService.fetchRoutes(
                origin = origin,
                destination = destination,
                destinationName = destinationName,
                vehicleProfile = profile
            )

            result.fold(
                onSuccess = { rawRoutes ->
                    val visible = _uiState.value.visibleAlertPoints
                    val enriched = rawRoutes.map { attachCorridorAlerts(it, visible) }
                    applyCalculatedRoutes(enriched, autoStart = autoStart)
                    if (_uiState.value.preferences.overpassScanEnabled) {
                        scanOverpassAroundCurrent(forceRefresh = false)
                    }
                },
                onFailure = {
                    val context = getApplication<Application>()
                    if (destination == AlertPointsRepository.demoDestination) {
                        val fallback = listOf(buildOfflineDemoRoute(profile))
                        applyCalculatedRoutes(fallback, autoStart = autoStart)
                    } else {
                        _uiState.update { it.copy(isCalculatingRoute = false) }
                        emitToast(context.getString(R.string.toast_route_error))
                    }
                }
            )
        }
    }

    private fun applyCalculatedRoutes(
        routes: List<NavigationRoute>,
        autoStart: Boolean,
        isRerouteUpdate: Boolean = false
    ) {
        if (routes.isEmpty()) return
        val context = getApplication<Application>()
        activeStepIndex = 0
        spokenStepThresholds.clear()
        consecutiveOffRouteCount = 0
        consecutiveWrongWayCount = 0
        minDistToCurrentManeuver = Int.MAX_VALUE
        trackedManeuverStepIndex = -1

        val primary = routes.first()
        val initialInstruction = buildTurnInstruction(primary, _uiState.value.telemetry.coordinate)
        val allBoundsPoints = routes.flatMap { it.polylinePoints }

        _uiState.update {
            it.copy(
                isCalculatingRoute = false,
                isRerouting = false,
                alternativeRoutes = routes,
                selectedRouteIndex = 0,
                pinnedDestination = primary.destination,
                pinnedDestinationName = primary.destinationName,
                navigationPhase = if (autoStart) NavigationPhase.NAVIGATING else NavigationPhase.ROUTE_PREVIEW,
                activeTurnInstruction = initialInstruction,
                followVehicle = autoStart,
                orientationMode = if (autoStart) MapOrientationMode.HEADING_UP else MapOrientationMode.NORTH_UP,
                mapBearingDegrees = if (autoStart) it.telemetry.bearing else 0f,
                cameraBoundsTarget = if (!autoStart) {
                    CameraBoundsTarget(points = allBoundsPoints)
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

        if (isRerouteUpdate) {
            emitToast(context.getString(R.string.toast_reroute_flexible_updated))
            if (_uiState.value.preferences.voiceAlertsEnabled && initialInstruction != null) {
                val firstStep = primary.steps.getOrNull(1) ?: initialInstruction.currentStep
                val stepText = OsmNavigationService.formatStepInstruction(
                    context = context,
                    step = firstStep,
                    forSpeech = true
                )
                emitVoice(
                    VoiceAnnouncement(
                        key = "reroute_done_${System.currentTimeMillis()}",
                        message = stepText,
                        priority = 2
                    )
                )
            }
        } else {
            emitToast(context.getString(R.string.toast_route_drawn, routes.size, primary.destinationName))
        }
    }

    private fun triggerAutoReroute(
        origin: GeoCoordinate,
        currentRoute: NavigationRoute,
        vehicleBearing: Float,
        vehicleSpeedKmh: Int,
        isWrongWay: Boolean
    ) {
        val now = System.currentTimeMillis()
        lastRerouteTimeMs = now
        consecutiveOffRouteCount = 0
        consecutiveWrongWayCount = 0
        minDistToCurrentManeuver = Int.MAX_VALUE
        trackedManeuverStepIndex = -1

        val context = getApplication<Application>()
        _uiState.update { it.copy(isRerouting = true) }

        val rerouteMessage = context.getString(
            if (isWrongWay) R.string.tts_wrong_way_rerouting else R.string.tts_off_route_rerouting
        )
        emitToast(rerouteMessage)
        if (_uiState.value.preferences.voiceAlertsEnabled) {
            emitVoice(
                VoiceAnnouncement(
                    key = "off_route_$now",
                    message = rerouteMessage,
                    playDangerBeep = false,
                    priority = 2
                )
            )
        }

        val forwardBearing = if (vehicleSpeedKmh >= 6) vehicleBearing else null
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            val result = navigationService.fetchRoutes(
                origin = origin,
                destination = currentRoute.destination,
                destinationName = currentRoute.destinationName,
                vehicleProfile = _uiState.value.vehicleProfile,
                originBearingDegrees = forwardBearing,
                preferContinueStraight = true
            )
            result.fold(
                onSuccess = { rawRoutes ->
                    val visible = _uiState.value.visibleAlertPoints
                    val enriched = rawRoutes.map { attachCorridorAlerts(it, visible) }
                    applyCalculatedRoutes(
                        routes = enriched,
                        autoStart = true,
                        isRerouteUpdate = true
                    )
                },
                onFailure = {
                    _uiState.update { it.copy(isRerouting = false) }
                }
            )
        }
    }

    fun selectAlternativeRoute(index: Int) {
        val routes = _uiState.value.alternativeRoutes
        if (index !in routes.indices || index == _uiState.value.selectedRouteIndex) return
        val chosen = routes[index]
        activeStepIndex = 0
        spokenStepThresholds.clear()
        val instruction = buildTurnInstruction(chosen, _uiState.value.telemetry.coordinate)
        _uiState.update {
            it.copy(
                selectedRouteIndex = index,
                activeTurnInstruction = instruction
            )
        }
    }

    fun returnToRouteSelection() {
        stopSafetySimulationInternal(resetSpeed = true)
        val routes = _uiState.value.alternativeRoutes
        if (routes.isEmpty()) {
            endNavigationAndClearRoute()
            return
        }
        val allPts = routes.flatMap { it.polylinePoints }
        _uiState.update {
            it.copy(
                navigationPhase = NavigationPhase.ROUTE_PREVIEW,
                followVehicle = false,
                orientationMode = MapOrientationMode.NORTH_UP,
                mapBearingDegrees = 0f,
                cameraBoundsTarget = CameraBoundsTarget(points = allPts)
            )
        }
    }

    // ==================== NAVIGATION CONTROLS & SIMULATION ====================

    fun startNavigation() {
        val route = _uiState.value.activeRoute ?: return
        activeStepIndex = 0
        spokenStepThresholds.clear()
        consecutiveOffRouteCount = 0

        val instruction = buildTurnInstruction(route, _uiState.value.telemetry.coordinate)
        val context = getApplication<Application>()

        _uiState.update {
            it.copy(
                navigationPhase = NavigationPhase.NAVIGATING,
                isRerouting = false,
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
        consecutiveOffRouteCount = 0

        val context = getApplication<Application>()
        _uiState.update {
            it.copy(
                alternativeRoutes = emptyList(),
                selectedRouteIndex = 0,
                pinnedDestination = null,
                pinnedDestinationName = null,
                navigationPhase = NavigationPhase.IDLE,
                activeTurnInstruction = null,
                isCalculatingRoute = false,
                isRerouting = false,
                followVehicle = true
            )
        }
        emitToast(context.getString(R.string.toast_route_cleared))
    }

    fun toggleSafetySimulation() {
        if (_uiState.value.telemetry.isSimulated) {
            stopSafetySimulationInternal(resetSpeed = true)
            return
        }

        val currentRoute = _uiState.value.activeRoute
        if (currentRoute != null && currentRoute.polylinePoints.size >= 2) {
            startRouteSimulation(currentRoute)
        } else {
            viewModelScope.launch {
                _uiState.update { it.copy(isCalculatingRoute = true) }
                val origin = AlertPointsRepository.demoRouteWaypoints.first()
                val dest = AlertPointsRepository.demoDestination
                val profile = _uiState.value.vehicleProfile
                val fetched = navigationService.fetchRoutes(
                    origin = origin,
                    destination = dest,
                    destinationName = AlertPointsRepository.DEMO_DESTINATION_NAME,
                    vehicleProfile = profile
                ).getOrElse { listOf(buildOfflineDemoRoute(profile)) }

                val visible = _uiState.value.visibleAlertPoints
                val enriched = fetched.map { attachCorridorAlerts(it, visible) }
                applyCalculatedRoutes(enriched, autoStart = true)
                startRouteSimulation(enriched.first())
            }
        }
    }

    fun startRouteSimulation(route: NavigationRoute) {
        simulationJob?.cancel()
        activeStepIndex = 0
        spokenStepThresholds.clear()

        val smoothTrack = resamplePolyline(route.polylinePoints, stepMeters = 10.0)
        if (smoothTrack.size < 2) return

        _uiState.update {
            it.copy(
                navigationPhase = NavigationPhase.NAVIGATING,
                followVehicle = true,
                orientationMode = MapOrientationMode.HEADING_UP,
                selectedPoint = null
            )
        }

        val initialStep = route.steps.firstOrNull()
        if (_uiState.value.preferences.voiceAlertsEnabled && initialStep != null) {
            val context = getApplication<Application>()
            val departText = OsmNavigationService.formatStepInstruction(
                context = context,
                step = initialStep,
                forSpeech = true
            )
            emitVoice(
                VoiceAnnouncement(
                    key = "sim_depart_${route.destinationName}",
                    message = departText,
                    priority = 1
                )
            )
        }

        simulationJob = viewModelScope.launch {
            var idx = 0
            while (isActive && idx < smoothTrack.lastIndex) {
                val current = smoothTrack[idx]
                val next = smoothTrack[min(idx + 1, smoothTrack.lastIndex)]
                val bearing = CardinalDirection.computeBearing(current, next)

                val phaseMod = idx % 48
                val speedKmh = when {
                    idx >= smoothTrack.lastIndex - 5 -> 20
                    phaseMod in 18..26 -> 56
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
                delay(220L)
            }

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

    // ==================== SPEED-ADAPTIVE ALERTS & TURN-BY-TURN ====================

    private fun evaluateTelemetry(telemetry: DrivingTelemetry, emitVoice: Boolean) {
        val state = _uiState.value
        val radiusMultiplier = state.preferences.radiusMultiplier
        val route = state.activeRoute
        val corridorIds = route?.corridorAlertIds.orEmpty()

        // Speed-adaptive base warning radius:
        // < 40 km/h -> 180m (150-200m), 40..70 km/h -> 350m (300-400m), > 70 km/h -> 600m (500-700m)
        val speedAdaptiveBaseMeters = when {
            telemetry.speedKmh < 40 -> 180f
            telemetry.speedKmh <= 70 -> 350f
            else -> 600f
        }

        data class ScoredAlert(
            val alert: ActiveAlert,
            val weightedDist: Float
        )

        val matchedAlerts = mutableListOf<ScoredAlert>()

        for (point in state.visibleAlertPoints) {
            val dist = distanceMeters(telemetry.coordinate, point.coordinate)
            val dynamicRadius = max(point.alertRadiusMeters * 0.7f, speedAdaptiveBaseMeters) * radiusMultiplier
            if (dist <= dynamicRadius) {
                val isCorridor = point.id in corridorIds
                var weightedDist = if (isCorridor) dist * 0.65f else dist
                if (point.type.isHighPriorityDanger) {
                    weightedDist *= 0.85f
                }
                matchedAlerts.add(
                    ScoredAlert(
                        alert = ActiveAlert(
                            point = point,
                            distanceMeters = dist.toInt(),
                            effectiveRadiusMeters = dynamicRadius,
                            isOnRouteCorridor = isCorridor
                        ),
                        weightedDist = weightedDist
                    )
                )
            }
        }

        val nearbyAlerts = matchedAlerts
            .sortedBy { it.weightedDist }
            .distinctBy { it.alert.point.type }
            .take(3)
            .map { it.alert }

        val activeAlert = nearbyAlerts.firstOrNull()
        val nearestPoint = activeAlert?.point

        val activeVehicle = state.preferences.vehicleProfile
        val newSpeedLimit = when {
            nearestPoint == null -> state.preferences.defaultRoadEnvironment.defaultSpeedFor(activeVehicle)
            nearestPoint.type == AlertType.END_RESTRICTIONS ||
                nearestPoint.type == AlertType.RESIDENTIAL_EXIT ->
                RoadEnvironment.RURAL_TWO_WAY.defaultSpeedFor(activeVehicle)
            nearestPoint.type == AlertType.RESIDENTIAL_ENTER ->
                RoadEnvironment.URBAN_TWO_WAY.defaultSpeedFor(activeVehicle)
            else -> nearestPoint.speedLimitFor(activeVehicle)
        }
        val overspeeding = telemetry.speedKmh > (newSpeedLimit + state.preferences.overspeedToleranceKmh)

        // Turn-by-turn evaluation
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
                        playDangerBeep = false,
                        priority = 2
                    )
                }
            } else {
                advanceStepIndexIfNeeded(route, telemetry.coordinate)
                turnInstruction = buildTurnInstruction(route, telemetry.coordinate)
                if (emitVoice && turnInstruction != null) {
                    navVoice = evaluateTurnVoiceAnnouncement(turnInstruction)
                }

                // Flexible multi-signal off-route & wrong-direction detection during real GPS navigation
                if (!telemetry.isSimulated && telemetry.hasGpsFix && !state.isRerouting && route.polylinePoints.size >= 2) {
                    val segmentMatch = findNearestPolylineSegment(telemetry.coordinate, route.polylinePoints)
                    val offRouteDist = segmentMatch.distanceMeters

                    // 1. Instant seamless snap to another already-fetched alternative route if driver switched onto it
                    var snappedToAlternative = false
                    if (offRouteDist >= 34.0 && state.alternativeRoutes.size > 1) {
                        var bestAltIdx = -1
                        var bestAltDist = Double.MAX_VALUE
                        state.alternativeRoutes.forEachIndexed { idx, alt ->
                            if (idx != state.selectedRouteIndex && alt.polylinePoints.size >= 2) {
                                val altDist = distancePointToPolylineMeters(telemetry.coordinate, alt.polylinePoints)
                                if (altDist < bestAltDist) {
                                    bestAltDist = altDist
                                    bestAltIdx = idx
                                }
                            }
                        }
                        if (bestAltIdx >= 0 && bestAltDist <= 28.0 && bestAltDist + 14.0 < offRouteDist) {
                            snappedToAlternative = true
                            val switchedRoute = state.alternativeRoutes[bestAltIdx]
                            activeStepIndex = 0
                            spokenStepThresholds.clear()
                            consecutiveOffRouteCount = 0
                            consecutiveWrongWayCount = 0
                            minDistToCurrentManeuver = Int.MAX_VALUE
                            trackedManeuverStepIndex = -1
                            advanceStepIndexIfNeeded(switchedRoute, telemetry.coordinate)
                            turnInstruction = buildTurnInstruction(switchedRoute, telemetry.coordinate)
                            _uiState.update { it.copy(selectedRouteIndex = bestAltIdx) }
                            emitToast(getApplication<Application>().getString(R.string.toast_reroute_switched_alt))
                        }
                    }

                    if (!snappedToAlternative) {
                        // 2. Track distance drift away from upcoming maneuver (missed turn detection)
                        val stepIdx = turnInstruction?.currentStep?.index ?: -1
                        val curManeuverDist = turnInstruction?.distanceToManeuverMeters ?: Int.MAX_VALUE
                        if (stepIdx != trackedManeuverStepIndex) {
                            trackedManeuverStepIndex = stepIdx
                            minDistToCurrentManeuver = curManeuverDist
                        } else if (curManeuverDist < minDistToCurrentManeuver) {
                            minDistToCurrentManeuver = curManeuverDist
                        }
                        val movingAwayMeters = if (minDistToCurrentManeuver < Int.MAX_VALUE) {
                            (curManeuverDist - minDistToCurrentManeuver).coerceAtLeast(0)
                        } else {
                            0
                        }

                        // 3. Detect opposite-direction / wrong-way driving even while still on the same road
                        val isGoingOpposite = if (telemetry.speedKmh >= 8 && segmentMatch.segmentBearingDegrees != null) {
                            angularDifferenceDegrees(telemetry.bearing, segmentMatch.segmentBearingDegrees) >= 115f
                        } else {
                            false
                        }
                        if (isGoingOpposite) {
                            consecutiveWrongWayCount++
                        } else {
                            consecutiveWrongWayCount = 0
                        }

                        if (offRouteDist <= OFF_ROUTE_RESET_METERS) {
                            consecutiveOffRouteCount = 0
                        } else {
                            consecutiveOffRouteCount++
                        }

                        val now = System.currentTimeMillis()
                        val cooldownElapsed = (now - lastRerouteTimeMs) >= REROUTE_COOLDOWN_MS
                        val wrongWayTrigger = consecutiveWrongWayCount >= 2 && telemetry.speedKmh >= 10
                        val missedTurnTrigger = movingAwayMeters >= 45 && offRouteDist >= 24.0 && telemetry.speedKmh >= 10
                        val offRouteTrigger = offRouteDist >= OFF_ROUTE_IMMEDIATE_METERS ||
                            (offRouteDist >= OFF_ROUTE_CONFIRM_METERS && consecutiveOffRouteCount >= 2)

                        if (cooldownElapsed && (wrongWayTrigger || missedTurnTrigger || offRouteTrigger)) {
                            triggerAutoReroute(
                                origin = telemetry.coordinate,
                                currentRoute = route,
                                vehicleBearing = telemetry.bearing,
                                vehicleSpeedKmh = telemetry.speedKmh,
                                isWrongWay = wrongWayTrigger || missedTurnTrigger
                            )
                        }
                    }
                }
            }
        }

        // Fuse Audio Beep + Voice Announcements (Overspeed > Danger Camera > General Alert > Turn)
        var announcement: VoiceAnnouncement? = state.pendingVoiceAnnouncement
        if (emitVoice && (state.preferences.voiceAlertsEnabled || state.preferences.beepAlertsEnabled)) {
            val context = getApplication<Application>()
            val safetyVoice = when {
                overspeeding -> buildAlertVoiceIfEligible(
                    key = "overspeed_$newSpeedLimit",
                    message = context.getString(R.string.tts_overspeed, newSpeedLimit),
                    playBeep = state.preferences.beepAlertsEnabled,
                    priority = 3
                )
                activeAlert != null -> {
                    val point = activeAlert.point
                    val type = point.type
                    val typeTitle = context.getString(type.titleRes)
                    val limitForVehicle = point.speedLimitFor(activeVehicle)
                    val rangeStage = if (activeAlert.distanceMeters <= 100 &&
                        (type.isHighPriorityDanger || type.group == AlertFilterGroup.PROHIBITION)
                    ) {
                        "close"
                    } else {
                        "far"
                    }
                    val alertSpeechKey = "${point.id}_$rangeStage"

                    val spokenMessage = when (type) {
                        AlertType.SPEED_CAMERA -> context.getString(
                            R.string.tts_camera_speed_ahead,
                            activeAlert.distanceMeters,
                            typeTitle,
                            limitForVehicle
                        )
                        AlertType.RED_LIGHT_CAMERA,
                        AlertType.LANE_CAMERA,
                        AlertType.NO_STOP_CAMERA -> context.getString(
                            R.string.tts_camera_general_ahead,
                            activeAlert.distanceMeters,
                            typeTitle
                        )
                        AlertType.MOBILE_RADAR,
                        AlertType.SPEED_ZONE -> context.getString(
                            R.string.tts_speed_trap_ahead,
                            activeAlert.distanceMeters,
                            typeTitle,
                            limitForVehicle
                        )
                        else -> if (type.group == AlertFilterGroup.PROHIBITION) {
                            context.getString(
                                R.string.tts_prohibition_ahead,
                                activeAlert.distanceMeters,
                                typeTitle
                            )
                        } else {
                            context.getString(
                                R.string.tts_alert_ahead,
                                activeAlert.distanceMeters,
                                typeTitle
                            )
                        }
                    }

                    val shouldPlayBeep = state.preferences.beepAlertsEnabled && (
                        type.isHighPriorityDanger ||
                            type.group == AlertFilterGroup.PROHIBITION ||
                            (type == AlertType.SPEED_ZONE && telemetry.speedKmh > limitForVehicle)
                        )

                    buildAlertVoiceIfEligible(
                        key = alertSpeechKey,
                        message = spokenMessage,
                        playBeep = shouldPlayBeep,
                        priority = if (type.isHighPriorityDanger || type.group == AlertFilterGroup.PROHIBITION) 2 else 1
                    )
                }
                else -> null
            }

            if (safetyVoice != null) {
                announcement = safetyVoice
            } else if (navVoice != null && state.preferences.voiceAlertsEnabled) {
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
                nearbyAlerts = nearbyAlerts,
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

        if (activeStepIndex == 0 && steps.size > 1) {
            val distToDepart = distanceMeters(coord, steps[0].maneuverLocation)
            val distToNext = distanceMeters(coord, steps[1].maneuverLocation)
            if (distToDepart > 30f || distToNext < 40f) {
                activeStepIndex = 1
            }
        }

        while (activeStepIndex < steps.lastIndex) {
            val distToCurrent = distanceMeters(coord, steps[activeStepIndex].maneuverLocation)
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
        return VoiceAnnouncement(key = token, message = message, playDangerBeep = false, priority = 1)
    }

    private fun buildAlertVoiceIfEligible(
        key: String,
        message: String,
        playBeep: Boolean,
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
            playDangerBeep = playBeep,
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

    // ==================== CAMERA & PREFERENCES ====================

    fun selectAlertPoint(point: AlertPoint?) {
        _uiState.update { state ->
            state.copy(
                selectedPoint = point,
                followVehicle = if (point != null) false else state.followVehicle,
                cameraFocusTarget = point?.let {
                    CameraFocusTarget(coordinate = it.coordinate, zoom = 17.2f, bearing = 0f)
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

    fun zoomInMap() {
        _uiState.update { it.copy(mapZoomCommand = MapZoomCommand(delta = 1.0)) }
    }

    fun zoomOutMap() {
        _uiState.update { it.copy(mapZoomCommand = MapZoomCommand(delta = -1.0)) }
    }

    fun onMapUserDragged() {
        if (_uiState.value.followVehicle) {
            _uiState.update { it.copy(followVehicle = false) }
        }
    }

    fun setRoadEnvironment(environment: RoadEnvironment) {
        viewModelScope.launch { preferencesRepository.setRoadEnvironment(environment) }
    }

    fun setOverspeedToleranceKmh(tolerance: Int) {
        viewModelScope.launch { preferencesRepository.setOverspeedToleranceKmh(tolerance) }
    }

    fun toggleVoiceAlerts() {
        val next = !_uiState.value.preferences.voiceAlertsEnabled
        viewModelScope.launch { preferencesRepository.setVoiceAlertsEnabled(next) }
    }

    fun setVoiceAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceAlertsEnabled(enabled) }
    }

    fun setBeepAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBeepAlertsEnabled(enabled) }
    }

    fun setAutoPipEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoPipEnabled(enabled) }
    }

    fun setMapDataSource(source: MapDataSource) {
        val context = getApplication<Application>()
        viewModelScope.launch { preferencesRepository.setMapDataSource(source) }
        emitToast(
            context.getString(R.string.toast_map_source_changed, context.getString(source.labelRes))
        )
    }

    fun cycleMapDataSource() {
        val entries = MapDataSource.entries
        val currentIdx = entries.indexOf(_uiState.value.preferences.mapDataSource).coerceAtLeast(0)
        val next = entries[(currentIdx + 1) % entries.size]
        setMapDataSource(next)
    }

    fun setMapThemeStyle(style: MapThemeStyle) {
        viewModelScope.launch { preferencesRepository.setMapThemeStyle(style) }
    }

    fun setMapCameraView(view: MapCameraView) {
        viewModelScope.launch { preferencesRepository.setMapCameraView(view) }
    }

    fun toggleMap3dView() {
        val context = getApplication<Application>()
        val next = if (_uiState.value.preferences.mapCameraView == MapCameraView.VIEW_3D) {
            MapCameraView.VIEW_2D
        } else {
            MapCameraView.VIEW_3D
        }
        viewModelScope.launch { preferencesRepository.setMapCameraView(next) }
        emitToast(
            context.getString(
                if (next == MapCameraView.VIEW_3D) R.string.toast_map_view_3d else R.string.toast_map_view_2d
            )
        )
    }

    fun setDefaultOrientationMode(mode: MapOrientationMode) {
        _uiState.update { state ->
            state.copy(
                orientationMode = mode,
                mapBearingDegrees = if (mode == MapOrientationMode.HEADING_UP) state.telemetry.bearing else 0f
            )
        }
        viewModelScope.launch { preferencesRepository.setDefaultOrientationMode(mode) }
    }

    fun setAutoZoomBySpeed(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoZoomBySpeed(enabled) }
    }

    fun setLockMapZoom(enabled: Boolean) {
        val context = getApplication<Application>()
        viewModelScope.launch { preferencesRepository.setLockMapZoom(enabled) }
        emitToast(
            context.getString(
                if (enabled) R.string.toast_map_zoom_locked else R.string.toast_map_zoom_unlocked
            )
        )
    }

    fun toggleLockMapZoom() {
        setLockMapZoom(!_uiState.value.preferences.lockMapZoom)
    }

    fun setSpeedometerScale(scale: Float) {
        val clamped = scale.coerceIn(0.70f, 1.45f)
        viewModelScope.launch { preferencesRepository.setSpeedometerScale(clamped) }
    }

    fun cycleSpeedometerScale() {
        val context = getApplication<Application>()
        val presets = listOf(
            0.80f to R.string.speedo_size_small,
            1.00f to R.string.speedo_size_medium,
            1.25f to R.string.speedo_size_large,
            1.45f to R.string.speedo_size_xlarge
        )
        val current = _uiState.value.preferences.speedometerScale
        val next = presets.firstOrNull { it.first > current + 0.04f } ?: presets.first()
        viewModelScope.launch { preferencesRepository.setSpeedometerScale(next.first) }
        emitToast(
            context.getString(
                R.string.toast_speedo_size_changed,
                context.getString(next.second),
                (next.first * 100f).toInt()
            )
        )
    }

    fun setSignMarkerSize(size: SignMarkerSize) {
        viewModelScope.launch { preferencesRepository.setSignMarkerSize(size) }
    }

    fun setAutoDeclutterLowZoom(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoDeclutterLowZoom(enabled) }
    }

    fun setShowCompassBeam(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowCompassBeam(enabled) }
    }

    fun setShow3dBuildingsLayer(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShow3dBuildingsLayer(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setKeepScreenOn(enabled) }
    }

    fun setRadiusMultiplier(multiplier: Float) {
        viewModelScope.launch { preferencesRepository.setRadiusMultiplier(multiplier) }
    }

    fun toggleAlertGroup(group: AlertFilterGroup) {
        viewModelScope.launch { preferencesRepository.toggleAlertGroup(group) }
    }

    fun distanceFromCurrentMeters(point: AlertPoint): Float {
        return distanceMeters(_uiState.value.telemetry.coordinate, point.coordinate)
    }

    private fun attachCorridorAlerts(
        route: NavigationRoute,
        points: List<AlertPoint>
    ): NavigationRoute {
        val corridorIds = findCorridorAlertIds(route.polylinePoints, points)
        val cameraCount = points.count { it.id in corridorIds && it.type.group == AlertFilterGroup.CAMERA }
        return route.copy(
            corridorAlertIds = corridorIds,
            corridorCameraCount = cameraCount
        )
    }

    private fun buildOfflineDemoRoute(profile: VehicleProfile): NavigationRoute {
        val pts = AlertPointsRepository.demoRouteWaypoints
        val totalDist = computePolylineDistanceMeters(pts)
        val bearing0 = CardinalDirection.computeBearing(pts.first(), pts[3])
        val bearing1 = CardinalDirection.computeBearing(pts[3], pts.last())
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
        val base = NavigationRoute(
            routeIndex = 0,
            summaryRoadName = "Đường Cộng Hòa - Trường Sơn",
            destinationName = AlertPointsRepository.DEMO_DESTINATION_NAME,
            destination = pts.last(),
            vehicleProfile = profile,
            polylinePoints = pts,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = 210.0
        )
        return attachCorridorAlerts(base, _uiState.value.visibleAlertPoints)
    }

    override fun onCleared() {
        super.onCleared()
        searchJob?.cancel()
        gmapResolveJob?.cancel()
        routeJob?.cancel()
        simulationJob?.cancel()
        overpassJob?.cancel()
    }

    companion object {
        const val DEFAULT_SPEED_LIMIT_KMH = 60
        private const val CORRIDOR_BUFFER_METERS = 150.0
        private const val OFF_ROUTE_RESET_METERS = 32.0
        private const val OFF_ROUTE_CONFIRM_METERS = 38.0
        private const val OFF_ROUTE_IMMEDIATE_METERS = 65.0
        private const val REROUTE_COOLDOWN_MS = 4_500L

        private data class PolylineSegmentMatch(
            val distanceMeters: Double,
            val segmentBearingDegrees: Float?
        )

        private fun angularDifferenceDegrees(a: Float, b: Float): Float {
            var diff = abs(CardinalDirection.normalizeBearing(a) - CardinalDirection.normalizeBearing(b)) % 360f
            if (diff > 180f) diff = 360f - diff
            return diff
        }

        private fun findNearestPolylineSegment(
            point: GeoCoordinate,
            polyline: List<GeoCoordinate>
        ): PolylineSegmentMatch {
            var minDist = Double.MAX_VALUE
            var bestBearing: Float? = null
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
                    if (lenSq >= 1e-4) {
                        bestBearing = CardinalDirection.computeBearing(a, b)
                    }
                }
            }
            return PolylineSegmentMatch(minDist, bestBearing)
        }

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
                if (dist < minDist) minDist = dist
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
    }
}
