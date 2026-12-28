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
import com.example.ui.components.ActiveNavigationBar
import com.example.ui.components.AlertPointsBottomSheet
import com.example.ui.components.AlertSettingsBottomSheet
import com.example.ui.components.CockpitActionRail
import com.example.ui.components.DestinationSearchBar
import com.example.ui.components.GoogleMapsCompassButton
import com.example.ui.components.HeadingDirectionBadge
import com.example.ui.components.LocationPermissionBanner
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
    viewModel: TrafficAlertViewModel,
    onRequestLocationPermission: () -> Unit,
    onEnterPipMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAlertsSheet by rememberSaveable { mutableStateOf(false) }
    var filterCorridorOnly by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }

    val isNavigating = uiState.navigationPhase == NavigationPhase.NAVIGATING ||
        uiState.navigationPhase == NavigationPhase.ARRIVED
    val isRoutePreview = uiState.navigationPhase == NavigationPhase.ROUTE_PREVIEW &&
        uiState.activeRoute != null

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-bleed OpenStreetMap Interactive Canvas with rotation & blue directional beam
        OsmNavigationMap(
            telemetry = uiState.telemetry,
            mapBearingDegrees = uiState.mapBearingDegrees,
            alertPoints = uiState.visibleAlertPoints,
            activeRoute = uiState.activeRoute,
            pinnedDestination = uiState.pinnedDestination,
            pinnedDestinationName = uiState.pinnedDestinationName,
            radiusMultiplier = uiState.preferences.radiusMultiplier,
            darkMapEnabled = uiState.preferences.darkMapEnabled,
            followVehicle = uiState.followVehicle,
            cameraFocusTarget = uiState.cameraFocusTarget,
            cameraBoundsTarget = uiState.cameraBoundsTarget,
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

        // 2. Top Stack: Search Bar OR Turn-by-Turn Banner + Status Bar + Active Speed/Camera Alert
        //    + Top-Right Google Maps Compass Button aligned neatly below the top bar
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
                    isInPipMode = isInPipMode
                )
            } else if (!isInPipMode) {
                DestinationSearchBar(
                    query = uiState.searchQuery,
                    isSearching = uiState.isSearching,
                    isCalculatingRoute = uiState.isCalculatingRoute,
                    suggestions = uiState.searchSuggestions,
                    searchErrorRes = uiState.searchErrorRes,
                    onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                    onClearQuery = { viewModel.clearSearchInput() },
                    onSelectSuggestion = { viewModel.onSelectPlaceSuggestion(it) }
                )
            }

            if (!isInPipMode) {
                TopStatusBar(
                    telemetry = uiState.telemetry,
                    showSimButton = !isNavigating && !isRoutePreview,
                    onToggleSimulation = { viewModel.toggleSafetySimulation() }
                )
            }

            TopAlertBanner(
                activeAlert = uiState.activeAlert,
                isOverspeeding = uiState.isOverspeeding,
                speedLimitKmh = uiState.currentSpeedLimitKmh,
                isInPipMode = isInPipMode
            )

            if (!isInPipMode && !uiState.hasLocationPermission && !uiState.telemetry.isSimulated) {
                LocationPermissionBanner(
                    onRequestPermission = onRequestLocationPermission
                )
            }

            // Google Maps-style Compass button at top-right of the open map viewport
            if (!isInPipMode && uiState.searchSuggestions.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    GoogleMapsCompassButton(
                        mapBearingDegrees = uiState.mapBearingDegrees,
                        orientationMode = uiState.orientationMode,
                        onClick = { viewModel.toggleCompassMode() }
                    )
                }
            }
        }

        // 3. Right Floating Cockpit Action Rail (above bottom navigation panel, hidden in PiP)
        if (!isInPipMode) {
            CockpitActionRail(
                voiceEnabled = uiState.preferences.voiceAlertsEnabled,
                hasActiveRoute = uiState.activeRoute != null,
                isFollowingVehicle = uiState.followVehicle,
                onToggleVoice = { viewModel.toggleVoiceAlerts() },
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
                            isRoutePreview -> 224.dp
                            isNavigating -> 106.dp
                            else -> 16.dp
                        }
                    )
            )
        }

        // 4. Bottom HUD Stack: Selected Point Callout, Speedometer + 8-Direction Heading Badge,
        //    Route Preview / Active Nav Bar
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
                    distanceMeters = viewModel.distanceFromCurrentMeters(uiState.selectedPoint),
                    onNavigateToPoint = { viewModel.navigateToAlertPoint(uiState.selectedPoint) },
                    onDismiss = { viewModel.selectAlertPoint(null) }
                )
            }

            // Speedometer + Vietnamese 8-Direction Cardinal Heading Badge (persisted in PiP too!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (isInPipMode) 6.dp else 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                SpeedometerHudCluster(
                    speedKmh = uiState.telemetry.speedKmh,
                    speedLimitKmh = uiState.currentSpeedLimitKmh,
                    isOverspeeding = uiState.isOverspeeding,
                    isInPipMode = isInPipMode
                )

                HeadingDirectionBadge(
                    bearingDegrees = uiState.telemetry.bearing,
                    isInPipMode = isInPipMode,
                    onClick = { viewModel.toggleCompassMode() }
                )
            }

            // Route Preview Panel OR Active Navigation Controls (hidden in PiP)
            if (!isInPipMode) {
                val activeRoute = uiState.activeRoute
                if (isRoutePreview && activeRoute != null) {
                    RoutePreviewPanel(
                        route = activeRoute,
                        vehicleProfile = uiState.vehicleProfile,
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
                        onToggleSimulation = { viewModel.toggleSafetySimulation() },
                        onEndNavigation = { viewModel.endNavigationAndClearRoute() }
                    )
                }
            }
        }
    }

    if (showAlertsSheet && !isInPipMode) {
        AlertPointsBottomSheet(
            points = uiState.allAlertPoints,
            corridorAlertIds = uiState.activeRoute?.corridorAlertIds.orEmpty(),
            initialFilterCorridor = filterCorridorOnly,
            distanceProvider = { point -> viewModel.distanceFromCurrentMeters(point) },
            onSelectPoint = { point -> viewModel.selectAlertPoint(point) },
            onDismiss = { showAlertsSheet = false }
        )
    }

    if (showSettingsSheet && !isInPipMode) {
        AlertSettingsBottomSheet(
            preferences = uiState.preferences,
            hasHardwareCompass = uiState.hasHardwareCompass,
            compassSensorEnabled = uiState.compassSensorEnabled,
            onVoiceChanged = { viewModel.setVoiceAlertsEnabled(it) },
            onAutoPipChanged = { viewModel.setAutoPipEnabled(it) },
            onDarkMapChanged = { viewModel.setDarkMapEnabled(it) },
            onCompassSensorChanged = { viewModel.setCompassSensorEnabled(it) },
            onRadiusMultiplierChanged = { viewModel.setRadiusMultiplier(it) },
            onToggleAlertType = { viewModel.toggleAlertType(it) },
            onDismiss = { showSettingsSheet = false }
        )
    }
}
