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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertType
import com.example.ui.theme.CyanAccent
import kotlin.math.roundToInt

private enum class AlertListFilter {
    ALL,
    ON_ROUTE,
    CAMERA,
    NO_STOPPING,
    SPEED_ZONE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertPointsBottomSheet(
    points: List<AlertPoint>,
    corridorAlertIds: Set<String>,
    initialFilterCorridor: Boolean,
    distanceProvider: (AlertPoint) -> Float,
    onSelectPoint: (AlertPoint) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var selectedFilter by remember(initialFilterCorridor, corridorAlertIds) {
        mutableStateOf(
            if (initialFilterCorridor && corridorAlertIds.isNotEmpty()) {
                AlertListFilter.ON_ROUTE
            } else {
                AlertListFilter.ALL
            }
        )
    }

    val sortedFiltered = remember(points, selectedFilter, corridorAlertIds) {
        points
            .filter { point ->
                when (selectedFilter) {
                    AlertListFilter.ALL -> true
                    AlertListFilter.ON_ROUTE -> point.id in corridorAlertIds
                    AlertListFilter.CAMERA -> point.type == AlertType.SPEED_CAMERA
                    AlertListFilter.NO_STOPPING -> point.type == AlertType.NO_STOPPING
                    AlertListFilter.SPEED_ZONE -> point.type == AlertType.SPEED_ZONE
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
                    selected = selectedFilter == AlertListFilter.ALL,
                    onClick = { selectedFilter = AlertListFilter.ALL },
                    label = { Text(stringResource(R.string.filter_all)) },
                    modifier = Modifier.testTag("filter_chip_all")
                )
                if (corridorAlertIds.isNotEmpty()) {
                    FilterChip(
                        selected = selectedFilter == AlertListFilter.ON_ROUTE,
                        onClick = { selectedFilter = AlertListFilter.ON_ROUTE },
                        label = {
                            Text("${stringResource(R.string.filter_on_route)} (${corridorAlertIds.size})")
                        },
                        modifier = Modifier.testTag("filter_chip_on_route")
                    )
                }
                FilterChip(
                    selected = selectedFilter == AlertListFilter.CAMERA,
                    onClick = { selectedFilter = AlertListFilter.CAMERA },
                    label = { Text(stringResource(R.string.filter_camera)) },
                    modifier = Modifier.testTag("filter_chip_camera")
                )
                FilterChip(
                    selected = selectedFilter == AlertListFilter.NO_STOPPING,
                    onClick = { selectedFilter = AlertListFilter.NO_STOPPING },
                    label = { Text(stringResource(R.string.filter_no_stopping)) },
                    modifier = Modifier.testTag("filter_chip_no_stopping")
                )
                FilterChip(
                    selected = selectedFilter == AlertListFilter.SPEED_ZONE,
                    onClick = { selectedFilter = AlertListFilter.SPEED_ZONE },
                    label = { Text(stringResource(R.string.filter_speed_zone)) },
                    modifier = Modifier.testTag("filter_chip_speed_zone")
                )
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
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = alertTypeIcon(point.type),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = point.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isOnCorridor) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(CyanAccent.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.filter_on_route),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CyanAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = point.roadName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${formatDistanceLabel(distance)} • " +
                                        stringResource(
                                            R.string.point_limit_radius_format,
                                            point.speedLimitKmh,
                                            point.alertRadiusMeters.toInt()
                                        ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }

                            SpeedLimitSignBadge(
                                speedLimitKmh = point.speedLimitKmh,
                                diameterDp = 38
                            )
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
    hasHardwareCompass: Boolean,
    compassSensorEnabled: Boolean,
    onVoiceChanged: (Boolean) -> Unit,
    onAutoPipChanged: (Boolean) -> Unit,
    onDarkMapChanged: (Boolean) -> Unit,
    onCompassSensorChanged: (Boolean) -> Unit,
    onRadiusMultiplierChanged: (Float) -> Unit,
    onToggleAlertType: (AlertType) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            SettingSwitchRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = stringResource(R.string.settings_voice_title),
                subtitle = stringResource(R.string.settings_voice_desc),
                checked = preferences.voiceAlertsEnabled,
                onCheckedChange = onVoiceChanged,
                testTag = "setting_voice_switch"
            )

            SettingSwitchRow(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = stringResource(R.string.settings_auto_pip_title),
                subtitle = stringResource(R.string.settings_auto_pip_desc),
                checked = preferences.autoPipEnabled,
                onCheckedChange = onAutoPipChanged,
                testTag = "setting_auto_pip_switch"
            )

            SettingSwitchRow(
                icon = Icons.Rounded.DarkMode,
                title = stringResource(R.string.settings_dark_map_title),
                subtitle = stringResource(R.string.settings_dark_map_desc),
                checked = preferences.darkMapEnabled,
                onCheckedChange = onDarkMapChanged,
                testTag = "setting_dark_map_switch"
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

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
                AlertType.entries.forEach { type ->
                    val enabled = type in preferences.enabledTypes
                    FilterChip(
                        selected = enabled,
                        onClick = { onToggleAlertType(type) },
                        leadingIcon = {
                            Icon(
                                imageVector = alertTypeIcon(type),
                                contentDescription = null,
                                tint = alertTypeColor(type),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(type.titleRes)) },
                        modifier = Modifier.testTag("toggle_type_${type.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.settings_map_source_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.settings_map_source_osm_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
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
