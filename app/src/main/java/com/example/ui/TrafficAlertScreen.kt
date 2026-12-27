package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.example.ui.components.AlertPointsBottomSheet
import com.example.ui.components.AlertSettingsBottomSheet
import com.example.ui.components.CockpitActionRail
import com.example.ui.components.LocationPermissionBanner
import com.example.ui.components.RouteSummaryPill
import com.example.ui.components.SelectedPointCallout
import com.example.ui.components.SpeedometerHudCluster
import com.example.ui.components.TopAlertBanner
import com.example.ui.components.TopStatusBar
import com.example.ui.map.DualMapCanvas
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
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-bleed live interactive Map Layer (Google Maps when key configured, else OpenStreetMap)
        DualMapCanvas(
            useGoogleMaps = uiState.useGoogleMaps,
            telemetry = uiState.telemetry,
            alertPoints = uiState.visibleAlertPoints,
            routeState = uiState.routeState,
            radiusMultiplier = uiState.preferences.radiusMultiplier,
            darkMapEnabled = uiState.preferences.darkMapEnabled,
            hasLocationPermission = uiState.hasLocationPermission,
            followVehicle = uiState.followVehicle,
            cameraFocusTarget = uiState.cameraFocusTarget,
            isInPipMode = isInPipMode,
            onSelectPoint = { point -> viewModel.selectAlertPoint(point) },
            onUserDragMap = { viewModel.onMapUserDragged() },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top HUD Stack (Status Bar + Proximity/Overspeed Alert Banner + Permission Banner)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .then(if (isInPipMode) Modifier else Modifier.statusBarsPadding())
                .padding(
                    horizontal = if (isInPipMode) 6.dp else 12.dp,
                    vertical = if (isInPipMode) 6.dp else 10.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isInPipMode) {
                TopStatusBar(
                    telemetry = uiState.telemetry,
                    useGoogleMaps = uiState.useGoogleMaps,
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
        }

        // 3. Bottom-Left HUD Stack: Selected Point Callout / Route Summary + Speedometer & Speed Sign
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .then(if (isInPipMode) Modifier else Modifier.navigationBarsPadding())
                .padding(
                    start = if (isInPipMode) 6.dp else 12.dp,
                    bottom = if (isInPipMode) 6.dp else 16.dp,
                    end = if (isInPipMode) 6.dp else 148.dp
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isInPipMode && uiState.selectedPoint != null) {
                SelectedPointCallout(
                    point = uiState.selectedPoint,
                    distanceMeters = viewModel.distanceFromCurrentMeters(uiState.selectedPoint),
                    onDismiss = { viewModel.selectAlertPoint(null) }
                )
            }

            if (!isInPipMode) {
                RouteSummaryPill(
                    routeState = uiState.routeState,
                    onClearRoute = { viewModel.toggleDemoRoute() }
                )
            }

            SpeedometerHudCluster(
                speedKmh = uiState.telemetry.speedKmh,
                speedLimitKmh = uiState.currentSpeedLimitKmh,
                isOverspeeding = uiState.isOverspeeding,
                isInPipMode = isInPipMode
            )
        }

        // 4. Bottom-Right Control Rail (automatically hidden in Picture-in-Picture mode)
        if (!isInPipMode) {
            CockpitActionRail(
                voiceEnabled = uiState.preferences.voiceAlertsEnabled,
                isRouteVisible = uiState.routeState.isVisible,
                isFollowingVehicle = uiState.followVehicle,
                onToggleVoice = { viewModel.toggleVoiceAlerts() },
                onRecenter = { viewModel.recenterOnVehicle() },
                onOpenAlertsList = { showAlertsSheet = true },
                onOpenSettings = { showSettingsSheet = true },
                onToggleDemoRoute = { viewModel.toggleDemoRoute() },
                onEnterPip = onEnterPipMode,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 16.dp)
            )
        }
    }

    if (showAlertsSheet && !isInPipMode) {
        AlertPointsBottomSheet(
            points = uiState.allAlertPoints,
            distanceProvider = { point -> viewModel.distanceFromCurrentMeters(point) },
            onSelectPoint = { point -> viewModel.selectAlertPoint(point) },
            onDismiss = { showAlertsSheet = false }
        )
    }

    if (showSettingsSheet && !isInPipMode) {
        AlertSettingsBottomSheet(
            preferences = uiState.preferences,
            useGoogleMaps = uiState.useGoogleMaps,
            onVoiceChanged = { viewModel.setVoiceAlertsEnabled(it) },
            onAutoPipChanged = { viewModel.setAutoPipEnabled(it) },
            onDarkMapChanged = { viewModel.setDarkMapEnabled(it) },
            onRadiusMultiplierChanged = { viewModel.setRadiusMultiplier(it) },
            onToggleAlertType = { viewModel.toggleAlertType(it) },
            onDismiss = { showSettingsSheet = false }
        )
    }
}
