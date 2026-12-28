package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.ZoomInMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AlertPointsRepository
import com.example.model.AlertFilterGroup
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertSource
import com.example.model.ApplicableVehicles
import com.example.model.MapCameraView
import com.example.model.MapDataSource
import com.example.model.MapOrientationMode
import com.example.model.MapThemeStyle
import com.example.model.RoadEnvironment
import com.example.model.SignMarkerSize
import com.example.model.VehicleProfile
import com.example.ui.theme.AlertNoStopAmber
import com.example.ui.theme.CockpitObsidian
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.NavRouteBlue
import com.example.ui.theme.SpeedDangerRed
import com.example.ui.theme.SpeedSafeEmerald
import kotlin.math.roundToInt

private sealed interface AlertListFilter {
    data object All : AlertListFilter
    data object OnRoute : AlertListFilter
    data object CustomOnly : AlertListFilter
    data class Group(val group: AlertFilterGroup) : AlertListFilter
}

private enum class SettingsCategoryTab(
    val labelRes: Int,
    val icon: ImageVector
) {
    ALERTS(R.string.settings_tab_alerts, Icons.Rounded.NotificationsActive),
    MAP(R.string.settings_tab_map, Icons.Rounded.Map),
    DATA(R.string.settings_tab_data, Icons.Rounded.Storage),
    ABOUT(R.string.settings_tab_about, Icons.Rounded.Info)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertPointsBottomSheet(
    points: List<AlertPoint>,
    vehicleProfile: VehicleProfile,
    corridorAlertIds: Set<String>,
    initialFilterCorridor: Boolean,
    distanceProvider: (AlertPoint) -> Float,
    onSelectPoint: (AlertPoint) -> Unit,
    onDeleteCustomPoint: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var selectedFilter by remember(initialFilterCorridor, corridorAlertIds) {
        mutableStateOf<AlertListFilter>(
            if (initialFilterCorridor && corridorAlertIds.isNotEmpty()) {
                AlertListFilter.OnRoute
            } else {
                AlertListFilter.All
            }
        )
    }

    val customCount = remember(points) { points.count { it.source == AlertSource.USER_CUSTOM } }

    val sortedFiltered = remember(points, selectedFilter, corridorAlertIds) {
        points
            .filter { point ->
                when (val f = selectedFilter) {
                    AlertListFilter.All -> true
                    AlertListFilter.OnRoute -> point.id in corridorAlertIds
                    AlertListFilter.CustomOnly -> point.source == AlertSource.USER_CUSTOM
                    is AlertListFilter.Group -> point.type.group == f.group
                }
            }
            .sortedWith(
                compareByDescending<AlertPoint> { it.id in corridorAlertIds }
                    .thenBy { distanceProvider(it) }
            )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("alert_points_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.sheet_alerts_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == AlertListFilter.All,
                    onClick = { selectedFilter = AlertListFilter.All },
                    label = { Text("${stringResource(R.string.filter_all)} (${points.size})") },
                    modifier = Modifier.testTag("filter_chip_all")
                )
                if (corridorAlertIds.isNotEmpty()) {
                    FilterChip(
                        selected = selectedFilter == AlertListFilter.OnRoute,
                        onClick = { selectedFilter = AlertListFilter.OnRoute },
                        label = {
                            Text("${stringResource(R.string.filter_on_route)} (${corridorAlertIds.size})")
                        },
                        modifier = Modifier.testTag("filter_chip_on_route")
                    )
                }
                if (customCount > 0) {
                    FilterChip(
                        selected = selectedFilter == AlertListFilter.CustomOnly,
                        onClick = { selectedFilter = AlertListFilter.CustomOnly },
                        label = { Text("${stringResource(R.string.filter_custom)} ($customCount)") },
                        modifier = Modifier.testTag("filter_chip_custom")
                    )
                }
                AlertFilterGroup.entries.forEach { group ->
                    FilterChip(
                        selected = selectedFilter == AlertListFilter.Group(group),
                        onClick = { selectedFilter = AlertListFilter.Group(group) },
                        label = { Text(stringResource(group.labelRes)) },
                        modifier = Modifier.testTag("filter_chip_${group.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(sortedFiltered, key = { it.id }) { point ->
                    val accent = alertTypeColor(point.type)
                    val distance = distanceProvider(point)
                    val isOnCorridor = point.id in corridorAlertIds
                    val effectiveLimit = point.speedLimitFor(vehicleProfile)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (isOnCorridor) 1.5.dp else 1.dp,
                            color = if (isOnCorridor) CyanAccent else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onSelectPoint(point)
                                onDismiss()
                            }
                            .testTag("alert_point_item_${point.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QcvnSignBadge(
                                type = point.type,
                                speedLimitKmh = effectiveLimit,
                                size = 44.dp
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = point.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isOnCorridor) {
                                        SmallTagPill(
                                            text = stringResource(R.string.filter_on_route),
                                            color = CyanAccent
                                        )
                                    }
                                    if (point.applicableVehicles != ApplicableVehicles.ALL) {
                                        SmallTagPill(
                                            text = stringResource(point.applicableVehicles.labelRes),
                                            color = AlertNoStopAmber
                                        )
                                    }
                                    if (point.source == AlertSource.OVERPASS_OSM) {
                                        SmallTagPill(
                                            text = stringResource(R.string.source_osm_tag),
                                            color = CyanAccent
                                        )
                                    } else if (point.source == AlertSource.USER_CUSTOM) {
                                        SmallTagPill(
                                            text = stringResource(R.string.source_custom_tag),
                                            color = accent
                                        )
                                    }
                                }
                                Text(
                                    text = "${point.type.qcvnCode} • ${point.roadName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${formatDistanceLabel(distance)} • " +
                                        stringResource(
                                            R.string.point_limit_radius_format,
                                            effectiveLimit,
                                            point.alertRadiusMeters.toInt()
                                        ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }

                            if (point.source == AlertSource.USER_CUSTOM) {
                                IconButton(
                                    onClick = { onDeleteCustomPoint(point.id) },
                                    modifier = Modifier.testTag("delete_point_${point.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete_point),
                                        tint = SpeedDangerRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertSettingsBottomSheet(
    preferences: AlertPreferences,
    customPointsCount: Int,
    hasHardwareCompass: Boolean,
    compassSensorEnabled: Boolean,
    onVehicleProfileChanged: (VehicleProfile) -> Unit,
    onRoadEnvironmentChanged: (RoadEnvironment) -> Unit,
    onOverspeedToleranceChanged: (Int) -> Unit,
    onVoiceChanged: (Boolean) -> Unit,
    onBeepChanged: (Boolean) -> Unit,
    onAutoPipChanged: (Boolean) -> Unit,
    onRadiusMultiplierChanged: (Float) -> Unit,
    onToggleAlertGroup: (AlertFilterGroup) -> Unit,
    // Map Settings callbacks
    onMapDataSourceChanged: (MapDataSource) -> Unit,
    onMapThemeStyleChanged: (MapThemeStyle) -> Unit,
    onMapCameraViewChanged: (MapCameraView) -> Unit,
    onDefaultOrientationChanged: (MapOrientationMode) -> Unit,
    onAutoZoomChanged: (Boolean) -> Unit,
    onLockMapZoomChanged: (Boolean) -> Unit,
    onSpeedometerScaleChanged: (Float) -> Unit,
    onSignMarkerSizeChanged: (SignMarkerSize) -> Unit,
    onAutoDeclutterChanged: (Boolean) -> Unit,
    onShowCompassBeamChanged: (Boolean) -> Unit,
    onShow3dLayerChanged: (Boolean) -> Unit,
    onCompassSensorChanged: (Boolean) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    // Data & About callbacks
    onOverpassScanChanged: (Boolean) -> Unit,
    onScanOverpassNow: () -> Unit,
    onOpenReportPoint: () -> Unit,
    onOpenSignLegend: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onOpenAboutDialog: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by rememberSaveable { mutableStateOf(SettingsCategoryTab.ALERTS) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Title + Ver 2.1 pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SmallTagPill(
                    text = stringResource(R.string.app_version_tag),
                    color = CyanAccent
                )
            }

            // 4 Categorized Navigation Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsCategoryTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        leadingIcon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(tab.labelRes)) },
                        modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Scrollable Tab Content
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTab) {
                    SettingsCategoryTab.ALERTS -> {
                        // 1. Vehicle Mode Selector (Xe máy / Ô tô)
                        Text(
                            text = stringResource(R.string.settings_vehicle_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VehicleProfile.entries.forEach { profile ->
                                val selected = preferences.vehicleProfile == profile
                                val icon = if (profile == VehicleProfile.MOTORBIKE) {
                                    Icons.Rounded.TwoWheeler
                                } else {
                                    Icons.Rounded.DirectionsCar
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { onVehicleProfileChanged(profile) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = { Text(stringResource(profile.labelRes)) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_vehicle_${profile.name.lowercase()}")
                                )
                            }
                        }

                        // 2. Default Road Environment (Thông tư 38/2024/TT-BGTVT)
                        Text(
                            text = stringResource(R.string.road_env_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RoadEnvironment.entries.forEach { env ->
                                FilterChip(
                                    selected = preferences.defaultRoadEnvironment == env,
                                    onClick = { onRoadEnvironmentChanged(env) },
                                    label = { Text(stringResource(env.labelRes)) },
                                    modifier = Modifier.testTag("setting_road_env_${env.name.lowercase()}")
                                )
                            }
                        }

                        // 3. Overspeed Tolerance (+0 / +3 / +5 km/h)
                        Text(
                            text = stringResource(R.string.overspeed_tolerance_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AlertPointsRepository.overspeedToleranceOptions.forEach { tol ->
                                FilterChip(
                                    selected = preferences.overspeedToleranceKmh == tol,
                                    onClick = { onOverspeedToleranceChanged(tol) },
                                    label = { Text(stringResource(R.string.overspeed_tolerance_chip, tol)) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("setting_tolerance_$tol")
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        SettingSwitchRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            title = stringResource(R.string.settings_voice_title),
                            subtitle = stringResource(R.string.settings_voice_desc),
                            checked = preferences.voiceAlertsEnabled,
                            onCheckedChange = onVoiceChanged,
                            testTag = "setting_voice_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = stringResource(R.string.settings_beep_title),
                            subtitle = stringResource(R.string.settings_beep_desc),
                            checked = preferences.beepAlertsEnabled,
                            onCheckedChange = onBeepChanged,
                            testTag = "setting_beep_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            title = stringResource(R.string.settings_auto_pip_title),
                            subtitle = stringResource(R.string.settings_auto_pip_desc),
                            checked = preferences.autoPipEnabled,
                            onCheckedChange = onAutoPipChanged,
                            testTag = "setting_auto_pip_switch"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // Speed-adaptive Radius Multiplier Slider
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Radar,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.settings_radius_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.settings_radius_format,
                                        (preferences.radiusMultiplier * 100f).roundToInt()
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = preferences.radiusMultiplier,
                                onValueChange = onRadiusMultiplierChanged,
                                valueRange = 0.8f..1.5f,
                                steps = 6,
                                modifier = Modifier.testTag("setting_radius_slider")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // 5 Alert Groups toggle chips
                        Text(
                            text = stringResource(R.string.settings_filter_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AlertFilterGroup.entries.forEach { group ->
                                val enabled = group in preferences.enabledGroups
                                FilterChip(
                                    selected = enabled,
                                    onClick = { onToggleAlertGroup(group) },
                                    label = { Text(stringResource(group.labelRes)) },
                                    modifier = Modifier.testTag("toggle_group_${group.name.lowercase()}")
                                )
                            }
                        }
                    }

                    SettingsCategoryTab.MAP -> {
                        // 0. Hybrid Map Data Source (OSM + Google / Google Satellite + OSM / OSM Standard)
                        Text(
                            text = stringResource(R.string.map_settings_source_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MapDataSource.entries.forEach { source ->
                                val icon = when (source) {
                                    MapDataSource.OSM_GOOGLE_HYBRID -> Icons.Rounded.Layers
                                    MapDataSource.GOOGLE_SATELLITE_OSM -> Icons.Rounded.SatelliteAlt
                                    MapDataSource.OSM_STANDARD -> Icons.Rounded.Public
                                }
                                FilterChip(
                                    selected = preferences.mapDataSource == source,
                                    onClick = { onMapDataSourceChanged(source) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(stringResource(source.labelRes)) },
                                    modifier = Modifier.testTag("map_source_${source.name.lowercase()}")
                                )
                            }
                        }

                        // 1. Map Theme Style (Light / Dark / Auto 18:00-06:00)
                        Text(
                            text = stringResource(R.string.map_settings_style_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MapThemeStyle.entries.forEach { style ->
                                val icon = when (style) {
                                    MapThemeStyle.LIGHT -> Icons.Rounded.BrightnessHigh
                                    MapThemeStyle.DARK -> Icons.Rounded.DarkMode
                                    MapThemeStyle.AUTO_BY_TIME -> Icons.Rounded.AutoAwesome
                                }
                                FilterChip(
                                    selected = preferences.mapThemeStyle == style,
                                    onClick = { onMapThemeStyleChanged(style) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(stringResource(style.labelRes)) },
                                    modifier = Modifier.testTag("map_style_${style.name.lowercase()}")
                                )
                            }
                        }

                        // 2. Default Camera View (3D Driving / 2D Flat)
                        Text(
                            text = stringResource(R.string.map_settings_view_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MapCameraView.entries.forEach { viewMode ->
                                FilterChip(
                                    selected = preferences.mapCameraView == viewMode,
                                    onClick = { onMapCameraViewChanged(viewMode) },
                                    label = { Text(stringResource(viewMode.labelRes)) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("map_view_${viewMode.name.lowercase()}")
                                )
                            }
                        }

                        // 3. Default Map Orientation (Heading-Up / North-Up)
                        Text(
                            text = stringResource(R.string.map_settings_orientation_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = preferences.defaultOrientationMode == MapOrientationMode.HEADING_UP,
                                onClick = { onDefaultOrientationChanged(MapOrientationMode.HEADING_UP) },
                                label = { Text(stringResource(R.string.map_orientation_heading_up)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("map_orientation_heading_up")
                            )
                            FilterChip(
                                selected = preferences.defaultOrientationMode == MapOrientationMode.NORTH_UP,
                                onClick = { onDefaultOrientationChanged(MapOrientationMode.NORTH_UP) },
                                label = { Text(stringResource(R.string.map_orientation_north_up)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("map_orientation_north_up")
                            )
                        }

                        // 4. Sign Marker Size (Small / Medium / Large)
                        Text(
                            text = stringResource(R.string.map_settings_sign_size_section),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SignMarkerSize.entries.forEach { size ->
                                FilterChip(
                                    selected = preferences.signMarkerSize == size,
                                    onClick = { onSignMarkerSizeChanged(size) },
                                    label = { Text(stringResource(size.labelRes)) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sign_size_${size.name.lowercase()}")
                                )
                            }
                        }

                        // 5. Adjustable Speedometer HUD Box Size (Slider + 4 Quick Presets)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.map_settings_speedo_size_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.map_settings_speedo_size_format,
                                        (preferences.speedometerScale * 100f).roundToInt()
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = preferences.speedometerScale.coerceIn(0.70f, 1.45f),
                                onValueChange = onSpeedometerScaleChanged,
                                valueRange = 0.70f..1.45f,
                                steps = 14,
                                modifier = Modifier.testTag("setting_speedo_scale_slider")
                            )
                            val speedoPresets = listOf(
                                0.80f to R.string.speedo_size_small,
                                1.00f to R.string.speedo_size_medium,
                                1.25f to R.string.speedo_size_large,
                                1.45f to R.string.speedo_size_xlarge
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                speedoPresets.forEach { (presetScale, labelRes) ->
                                    val isPresetSelected = kotlin.math.abs(preferences.speedometerScale - presetScale) < 0.04f
                                    FilterChip(
                                        selected = isPresetSelected,
                                        onClick = { onSpeedometerScaleChanged(presetScale) },
                                        label = { Text(stringResource(labelRes)) },
                                        modifier = Modifier.testTag("speedo_preset_${(presetScale * 100).roundToInt()}")
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        SettingSwitchRow(
                            icon = Icons.Rounded.Lock,
                            title = stringResource(R.string.map_settings_lock_zoom_title),
                            subtitle = stringResource(R.string.map_settings_lock_zoom_desc),
                            checked = preferences.lockMapZoom,
                            onCheckedChange = onLockMapZoomChanged,
                            testTag = "setting_lock_zoom_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.ZoomInMap,
                            title = stringResource(R.string.map_settings_auto_zoom_title),
                            subtitle = stringResource(R.string.map_settings_auto_zoom_desc),
                            checked = preferences.autoZoomBySpeed,
                            onCheckedChange = onAutoZoomChanged,
                            testTag = "setting_auto_zoom_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.FilterList,
                            title = stringResource(R.string.map_settings_declutter_title),
                            subtitle = stringResource(R.string.map_settings_declutter_desc),
                            checked = preferences.autoDeclutterLowZoom,
                            onCheckedChange = onAutoDeclutterChanged,
                            testTag = "setting_declutter_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.MyLocation,
                            title = stringResource(R.string.map_settings_beam_title),
                            subtitle = stringResource(R.string.map_settings_beam_desc),
                            checked = preferences.showCompassBeam,
                            onCheckedChange = onShowCompassBeamChanged,
                            testTag = "setting_beam_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.Layers,
                            title = stringResource(R.string.map_settings_3d_layer_title),
                            subtitle = stringResource(R.string.map_settings_3d_layer_desc),
                            checked = preferences.show3dBuildingsLayer,
                            onCheckedChange = onShow3dLayerChanged,
                            testTag = "setting_3d_layer_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.Explore,
                            title = stringResource(R.string.settings_compass_title),
                            subtitle = stringResource(
                                if (hasHardwareCompass) {
                                    R.string.compass_sensor_ready
                                } else {
                                    R.string.compass_sensor_unavailable
                                }
                            ),
                            checked = compassSensorEnabled && hasHardwareCompass,
                            onCheckedChange = { if (hasHardwareCompass) onCompassSensorChanged(it) },
                            testTag = "setting_compass_switch"
                        )

                        SettingSwitchRow(
                            icon = Icons.Rounded.ScreenLockPortrait,
                            title = stringResource(R.string.map_settings_keep_screen_title),
                            subtitle = stringResource(R.string.map_settings_keep_screen_desc),
                            checked = preferences.keepScreenOn,
                            onCheckedChange = onKeepScreenOnChanged,
                            testTag = "setting_keep_screen_switch"
                        )
                    }

                    SettingsCategoryTab.DATA -> {
                        SettingSwitchRow(
                            icon = Icons.Rounded.Radar,
                            title = stringResource(R.string.settings_overpass_title),
                            subtitle = stringResource(R.string.settings_overpass_desc),
                            checked = preferences.overpassScanEnabled,
                            onCheckedChange = onOverpassScanChanged,
                            testTag = "setting_overpass_switch"
                        )

                        FilledTonalButton(
                            onClick = onScanOverpassNow,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("scan_overpass_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_overpass_scan_now))
                        }

                        Button(
                            onClick = onOpenReportPoint,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlertNoStopAmber,
                                contentColor = CockpitObsidian
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_report_point_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddLocationAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_report_point),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        Text(
                            text = stringResource(R.string.settings_personal_backup_section, customPointsCount),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onExportJson,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_json_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Upload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_export_json))
                            }

                            OutlinedButton(
                                onClick = onImportJson,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("import_json_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_import_json))
                            }
                        }

                        FilledTonalButton(
                            onClick = onOpenSignLegend,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_sign_legend_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_sign_legend_button),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    SettingsCategoryTab.ABOUT -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(NavRouteBlue.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Explore,
                                            contentDescription = null,
                                            tint = CyanAccent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.app_name),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            SmallTagPill(
                                                text = stringResource(R.string.app_version_tag),
                                                color = SpeedSafeEmerald
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.author_credit),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                                Text(
                                    text = stringResource(R.string.about_whats_new_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CyanAccent
                                )
                                Text(
                                    text = stringResource(R.string.about_dialog_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.author_copyright),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Persistent tasteful Ver 2.1 Author Footer + (i) About Dialog button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("settings_author_footer"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.version_author_footer),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onOpenAboutDialog,
                    modifier = Modifier.testTag("about_app_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.about_button_cd),
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallTagPill(
    text: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.2f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
