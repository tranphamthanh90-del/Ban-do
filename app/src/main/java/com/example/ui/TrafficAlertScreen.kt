package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.model.NavigationPhase
import com.example.ui.components.AboutAppDialog
import com.example.ui.components.ActiveNavigationBar
import com.example.ui.components.AlertPointsBottomSheet
import com.example.ui.components.AlertSettingsBottomSheet
import com.example.ui.components.AppSplashOverlay
import com.example.ui.components.CockpitActionRail
import com.example.ui.components.DestinationSearchBar
import com.example.ui.components.FloatingAlertSignCard
import com.example.ui.components.GmapCoordinateInputDialog
import com.example.ui.components.GoogleMapsCompassButton
import com.example.ui.components.HeadingDirectionBadge
import com.example.ui.components.LocationPermissionBanner
import com.example.ui.components.Map3dToggleButton
import com.example.ui.components.MapLayerToggleButton
import com.example.ui.components.MapZoomControls
import com.example.ui.components.QcvnSignLegendBottomSheet
import com.example.ui.components.ReportAlertPointDialog
import com.example.ui.components.RoutePreviewPanel
import com.example.ui.components.SelectedPointCallout
import com.example.ui.components.SpeedometerHudCluster
import com.example.ui.components.TopAlertBanner
import com.example.ui.components.TopStatusBar
import com.example.ui.components.TurnByTurnBanner
import com.example.ui.map.OsmNavigationMap
import com.example.viewmodel.TrafficAlertUiState
import com.example.viewmodel.TrafficAlertViewModel

@Composable
fun TrafficAlertScreen(
    uiState: TrafficAlertUiState,
    isInPipMode: Boolean,
    skipInitialSplash: Boolean = false,
    viewModel: TrafficAlertViewModel,
    onRequestLocationPermission: () -> Unit,
    onEnterPipMode: () -> Unit,
    onExportCustomPoints: () -> Unit,
    onImportCustomPoints: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAlertsSheet by rememberSaveable { mutableStateOf(false) }
    var filterCorridorOnly by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showReportDialog by rememberSaveable { mutableStateOf(false) }
    var showGmapCoordDialog by rememberSaveable { mutableStateOf(false) }
    var showSignLegendSheet by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showSplashOverlay by rememberSaveable { mutableStateOf(!skipInitialSplash) }

    val isNavigating = uiState.navigationPhase == NavigationPhase.NAVIGATING ||
        uiState.navigationPhase == NavigationPhase.ARRIVED
    val isRoutePreview = uiState.navigationPhase == NavigationPhase.ROUTE_PREVIEW &&
        uiState.activeRoute != null

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-bleed OpenStreetMap Interactive Canvas with Ver 2.1 Map Settings
        OsmNavigationMap(
            telemetry = uiState.telemetry,
            vehicleProfile = uiState.vehicleProfile,
            mapBearingDegrees = uiState.mapBearingDegrees,
            alertPoints = uiState.visibleAlertPoints,
            alternativeRoutes = uiState.alternativeRoutes,
            selectedRouteIndex = uiState.selectedRouteIndex,
            navigationPhase = uiState.navigationPhase,
            pinnedDestination = uiState.pinnedDestination,
            pinnedDestinationName = uiState.pinnedDestinationName,
            radiusMultiplier = uiState.preferences.radiusMultiplier,
            mapDataSource = uiState.preferences.mapDataSource,
            darkMapEnabled = uiState.isDarkMapEffective,
            mapCameraView = uiState.preferences.mapCameraView,
            autoZoomBySpeed = uiState.preferences.autoZoomBySpeed,
            lockMapZoom = uiState.preferences.lockMapZoom,
            signMarkerSize = uiState.preferences.signMarkerSize,
            autoDeclutterLowZoom = uiState.preferences.autoDeclutterLowZoom,
            showCompassBeam = uiState.preferences.showCompassBeam,
            show3dBuildingsLayer = uiState.preferences.show3dBuildingsLayer,
            followVehicle = uiState.followVehicle,
            cameraFocusTarget = uiState.cameraFocusTarget,
            cameraBoundsTarget = uiState.cameraBoundsTarget,
            mapZoomCommand = uiState.mapZoomCommand,
            onSelectRoute = { idx -> viewModel.selectAlternativeRoute(idx) },
            onSelectPoint = { point -> viewModel.selectAlertPoint(point) },
            onMapLongPress = { coord -> viewModel.onMapLongPressed(coord) },
            onMapSingleTap = {
                viewModel.dismissSearchSuggestions()
                if (uiState.selectedPoint != null) {
                    viewModel.selectAlertPoint(null)
                }
            },
            onUserDragMap = { viewModel.onMapUserDragged() },
            onManualMapRotate = { bearing -> viewModel.onMapManualRotation(bearing) },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Stack: Search Bar OR Turn-by-Turn Banner + Status & Quick Vehicle Switcher
        //    + Active QCVN 41 Alert + Top-Right Google Maps Compass Button
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .then(if (isInPipMode) Modifier else Modifier.statusBarsPadding())
                .padding(
                    horizontal = if (isInPipMode) 6.dp else 12.dp,
                    vertical = if (isInPipMode) 6.dp else 8.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isNavigating) {
                TurnByTurnBanner(
                    instruction = uiState.activeTurnInstruction,
                    navigationPhase = uiState.navigationPhase,
                    destinationName = uiState.activeRoute?.destinationName.orEmpty(),
                    isRerouting = uiState.isRerouting,
                    isInPipMode = isInPipMode
                )
            } else if (!isInPipMode) {
                DestinationSearchBar(
                    query = uiState.searchQuery,
                    isSearching = uiState.isSearching,
                    isCalculatingRoute = uiState.isCalculatingRoute,
                    suggestions = uiState.searchSuggestions,
                    hasCompletedEmptySearch = uiState.hasCompletedEmptySearch,
                    searchErrorRes = uiState.searchErrorRes,
                    onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                    onClearQuery = { viewModel.clearSearchInput() },
                    onSelectSuggestion = { viewModel.onSelectPlaceSuggestion(it) },
                    onOpenGmapCoordDialog = {
                        viewModel.clearGmapInputError()
                        showGmapCoordDialog = true
                    }
                )
            }

            if (!isInPipMode) {
                TopStatusBar(
                    telemetry = uiState.telemetry,
                    vehicleProfile = uiState.vehicleProfile,
                    showSimButton = !isNavigating && !isRoutePreview,
                    onToggleVehicleProfile = { viewModel.toggleVehicleProfile() },
                    onToggleSimulation = { viewModel.toggleSafetySimulation() }
                )
            }

            TopAlertBanner(
                activeAlert = uiState.activeAlert,
                vehicleProfile = uiState.vehicleProfile,
                isOverspeeding = uiState.isOverspeeding,
                speedLimitKmh = uiState.currentSpeedLimitKmh,
                isInPipMode = isInPipMode
            )

            if (!isInPipMode && !uiState.hasLocationPermission && !uiState.telemetry.isSimulated) {
                LocationPermissionBanner(
                    onRequestPermission = onRequestLocationPermission
                )
            }

            if (!isInPipMode && uiState.searchSuggestions.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    FloatingAlertSignCard(
                        nearbyAlerts = uiState.nearbyAlerts,
                        vehicleProfile = uiState.vehicleProfile,
                        isOverspeeding = uiState.isOverspeeding,
                        isInPipMode = false,
                        onSelectAlert = { point -> viewModel.selectAlertPoint(point) }
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MapLayerToggleButton(
                            dataSource = uiState.preferences.mapDataSource,
                            onClick = { viewModel.cycleMapDataSource() }
                        )
                        Map3dToggleButton(
                            cameraView = uiState.preferences.mapCameraView,
                            onClick = { viewModel.toggleMap3dView() }
                        )
                        GoogleMapsCompassButton(
                            mapBearingDegrees = uiState.mapBearingDegrees,
                            orientationMode = uiState.orientationMode,
                            onClick = { viewModel.toggleCompassMode() }
                        )
                    }
                }
            } else if (isInPipMode && uiState.nearbyAlerts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    FloatingAlertSignCard(
                        nearbyAlerts = uiState.nearbyAlerts,
                        vehicleProfile = uiState.vehicleProfile,
                        isOverspeeding = uiState.isOverspeeding,
                        isInPipMode = true,
                        onSelectAlert = { point -> viewModel.selectAlertPoint(point) }
                    )
                }
            }
        }

        // 2b. On-screen Map Zoom Controls (+ / - / Lock) on the unobstructed middle-left edge (hidden in PiP)
        if (!isInPipMode && uiState.searchSuggestions.isEmpty()) {
            MapZoomControls(
                isZoomLocked = uiState.preferences.lockMapZoom,
                onZoomIn = { viewModel.zoomInMap() },
                onZoomOut = { viewModel.zoomOutMap() },
                onToggleZoomLock = { viewModel.toggleLockMapZoom() },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
            )
        }

        // 3. Right Floating Cockpit Action Rail (hidden in PiP)
        if (!isInPipMode) {
            CockpitActionRail(
                voiceEnabled = uiState.preferences.voiceAlertsEnabled,
                overpassScanEnabled = uiState.preferences.overpassScanEnabled,
                isScanningOverpass = uiState.isScanningOverpass,
                hasActiveRoute = uiState.activeRoute != null,
                isFollowingVehicle = uiState.followVehicle,
                onToggleVoice = { viewModel.toggleVoiceAlerts() },
                onToggleOverpassScan = { viewModel.toggleOverpassScan() },
                onOpenReportPoint = { showReportDialog = true },
                onRecenter = { viewModel.recenterOnVehicle() },
                onOpenAlertsList = {
                    filterCorridorOnly = false
                    showAlertsSheet = true
                },
                onOpenSettings = { showSettingsSheet = true },
                onRequestDemoRoute = { viewModel.requestDemoCorridorRoute() },
                onEnterPip = onEnterPipMode,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(
                        end = 12.dp,
                        bottom = when {
                            isRoutePreview && uiState.alternativeRoutes.size > 1 -> 304.dp
                            isRoutePreview -> 228.dp
                            isNavigating -> 108.dp
                            else -> 16.dp
                        }
                    )
            )
        }

        // 4. Bottom HUD Stack: Selected Point Callout, Speedometer + Vehicle Sign + 8-Direction Heading,
        //    Multi-Route Preview Panel / Active Navigation Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .then(if (isInPipMode) Modifier else Modifier.navigationBarsPadding())
                .padding(
                    start = if (isInPipMode) 6.dp else 12.dp,
                    end = if (isInPipMode) 6.dp else 12.dp,
                    bottom = if (isInPipMode) 6.dp else 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isInPipMode && uiState.selectedPoint != null) {
                SelectedPointCallout(
                    point = uiState.selectedPoint,
                    vehicleProfile = uiState.vehicleProfile,
                    distanceMeters = viewModel.distanceFromCurrentMeters(uiState.selectedPoint),
                    onNavigateToPoint = { viewModel.navigateToAlertPoint(uiState.selectedPoint) },
                    onDeleteCustomPoint = { id -> viewModel.deleteCustomAlertPoint(id) },
                    onDismiss = { viewModel.selectAlertPoint(null) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (isInPipMode) 6.dp else 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                SpeedometerHudCluster(
                    speedKmh = uiState.telemetry.speedKmh,
                    speedLimitKmh = uiState.currentSpeedLimitKmh,
                    vehicleProfile = uiState.vehicleProfile,
                    isOverspeeding = uiState.isOverspeeding,
                    isDangerAlertActive = uiState.isDangerAlertActive,
                    isInPipMode = isInPipMode,
                    speedometerScale = uiState.preferences.speedometerScale,
                    onToggleVehicleProfile = { viewModel.toggleVehicleProfile() },
                    onCycleSpeedometerSize = { viewModel.cycleSpeedometerScale() }
                )

                HeadingDirectionBadge(
                    bearingDegrees = uiState.telemetry.bearing,
                    isInPipMode = isInPipMode,
                    onClick = { viewModel.toggleCompassMode() }
                )
            }

            if (!isInPipMode) {
                val activeRoute = uiState.activeRoute
                if (isRoutePreview && activeRoute != null) {
                    RoutePreviewPanel(
                        alternativeRoutes = uiState.alternativeRoutes,
                        selectedRouteIndex = uiState.selectedRouteIndex,
                        vehicleProfile = uiState.vehicleProfile,
                        onSelectRoute = { idx -> viewModel.selectAlternativeRoute(idx) },
                        onSelectVehicle = { viewModel.setVehicleProfile(it) },
                        onStartNavigation = { viewModel.startNavigation() },
                        onSimulateRoute = { viewModel.startRouteSimulation(activeRoute) },
                        onOpenCorridorAlerts = {
                            filterCorridorOnly = true
                            showAlertsSheet = true
                        },
                        onClearRoute = { viewModel.endNavigationAndClearRoute() }
                    )
                } else if (isNavigating && activeRoute != null) {
                    ActiveNavigationBar(
                        route = activeRoute,
                        instruction = uiState.activeTurnInstruction,
                        isSimulated = uiState.telemetry.isSimulated,
                        hasMultipleRoutes = uiState.alternativeRoutes.size > 1,
                        onSwitchRoute = { viewModel.returnToRouteSelection() },
                        onToggleSimulation = { viewModel.toggleSafetySimulation() },
                        onEndNavigation = { viewModel.endNavigationAndClearRoute() }
                    )
                }
            }
        }

        // 5. Brief non-blocking Launch Splash with Ver 2.1 & Author Credit
        AppSplashOverlay(
            visible = showSplashOverlay && !isInPipMode,
            onDismiss = { showSplashOverlay = false }
        )
    }

    if (showAlertsSheet && !isInPipMode) {
        AlertPointsBottomSheet(
            points = uiState.visibleAlertPoints,
            vehicleProfile = uiState.vehicleProfile,
            corridorAlertIds = uiState.activeRoute?.corridorAlertIds.orEmpty(),
            initialFilterCorridor = filterCorridorOnly,
            distanceProvider = { point -> viewModel.distanceFromCurrentMeters(point) },
            onSelectPoint = { point -> viewModel.selectAlertPoint(point) },
            onDeleteCustomPoint = { id -> viewModel.deleteCustomAlertPoint(id) },
            onDismiss = { showAlertsSheet = false }
        )
    }

    if (showSettingsSheet && !isInPipMode) {
        AlertSettingsBottomSheet(
            preferences = uiState.preferences,
            customPointsCount = uiState.customAlertPoints.size,
            hasHardwareCompass = uiState.hasHardwareCompass,
            compassSensorEnabled = uiState.compassSensorEnabled,
            onVehicleProfileChanged = { viewModel.setVehicleProfile(it) },
            onRoadEnvironmentChanged = { viewModel.setRoadEnvironment(it) },
            onOverspeedToleranceChanged = { viewModel.setOverspeedToleranceKmh(it) },
            onVoiceChanged = { viewModel.setVoiceAlertsEnabled(it) },
            onBeepChanged = { viewModel.setBeepAlertsEnabled(it) },
            onAutoPipChanged = { viewModel.setAutoPipEnabled(it) },
            onRadiusMultiplierChanged = { viewModel.setRadiusMultiplier(it) },
            onToggleAlertGroup = { viewModel.toggleAlertGroup(it) },
            onMapDataSourceChanged = { viewModel.setMapDataSource(it) },
            onMapThemeStyleChanged = { viewModel.setMapThemeStyle(it) },
            onMapCameraViewChanged = { viewModel.setMapCameraView(it) },
            onDefaultOrientationChanged = { viewModel.setDefaultOrientationMode(it) },
            onAutoZoomChanged = { viewModel.setAutoZoomBySpeed(it) },
            onLockMapZoomChanged = { viewModel.setLockMapZoom(it) },
            onSpeedometerScaleChanged = { viewModel.setSpeedometerScale(it) },
            onSignMarkerSizeChanged = { viewModel.setSignMarkerSize(it) },
            onAutoDeclutterChanged = { viewModel.setAutoDeclutterLowZoom(it) },
            onShowCompassBeamChanged = { viewModel.setShowCompassBeam(it) },
            onShow3dLayerChanged = { viewModel.setShow3dBuildingsLayer(it) },
            onCompassSensorChanged = { viewModel.setCompassSensorEnabled(it) },
            onKeepScreenOnChanged = { viewModel.setKeepScreenOn(it) },
            onOverpassScanChanged = { viewModel.setOverpassScanEnabled(it) },
            onScanOverpassNow = {
                viewModel.setOverpassScanEnabled(true)
                viewModel.scanOverpassAroundCurrent(forceRefresh = true)
            },
            onOpenReportPoint = {
                showSettingsSheet = false
                showReportDialog = true
            },
            onOpenSignLegend = {
                showSettingsSheet = false
                showSignLegendSheet = true
            },
            onExportJson = onExportCustomPoints,
            onImportJson = onImportCustomPoints,
            onOpenAboutDialog = { showAboutDialog = true },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showReportDialog && !isInPipMode) {
        ReportAlertPointDialog(
            onSave = { type, note, speed, applicable ->
                viewModel.addCustomAlertPoint(
                    type = type,
                    customName = note,
                    speedLimitKmh = speed,
                    applicableVehicles = applicable
                )
                showReportDialog = false
            },
            onDismiss = { showReportDialog = false }
        )
    }

    if (showSignLegendSheet && !isInPipMode) {
        QcvnSignLegendBottomSheet(
            onDismiss = { showSignLegendSheet = false }
        )
    }

    if (showGmapCoordDialog && !isInPipMode) {
        GmapCoordinateInputDialog(
            isResolving = uiState.isResolvingGmapInput,
            errorMessage = uiState.gmapInputError,
            onClearError = { viewModel.clearGmapInputError() },
            onSubmit = { rawInput ->
                viewModel.navigateByGmapInput(
                    rawInput = rawInput,
                    onSuccess = { showGmapCoordDialog = false }
                )
            },
            onDismiss = {
                viewModel.clearGmapInputError()
                showGmapCoordDialog = false
            }
        )
    }

    if (showAboutDialog && !isInPipMode) {
        AboutAppDialog(
            onDismiss = { showAboutDialog = false }
        )
    }
}
