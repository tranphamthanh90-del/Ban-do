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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Upload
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
import com.example.model.AlertFilterGroup
import com.example.model.AlertPoint
import com.example.model.AlertPreferences
import com.example.model.AlertSource
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.SpeedDangerRed
import kotlin.math.roundToInt

private sealed interface AlertListFilter {
    data object All : AlertListFilter
    data object OnRoute : AlertListFilter
    data object CustomOnly : AlertListFilter
    data class Group(val group: AlertFilterGroup) : AlertListFilter
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertPointsBottomSheet(
    points: List<AlertPoint>,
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
                                speedLimitKmh = point.speedLimitKmh,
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
                                            point.speedLimitKmh,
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
    onVoiceChanged: (Boolean) -> Unit,
    onBeepChanged: (Boolean) -> Unit,
    onOverpassScanChanged: (Boolean) -> Unit,
    onAutoPipChanged: (Boolean) -> Unit,
    onDarkMapChanged: (Boolean) -> Unit,
    onCompassSensorChanged: (Boolean) -> Unit,
    onRadiusMultiplierChanged: (Float) -> Unit,
    onToggleAlertGroup: (AlertFilterGroup) -> Unit,
    onOpenSignLegend: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onOpenAboutDialog: () -> Unit,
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
                icon = Icons.Rounded.NotificationsActive,
                title = stringResource(R.string.settings_beep_title),
                subtitle = stringResource(R.string.settings_beep_desc),
                checked = preferences.beepAlertsEnabled,
                onCheckedChange = onBeepChanged,
                testTag = "setting_beep_switch"
            )

            SettingSwitchRow(
                icon = Icons.Rounded.Radar,
                title = stringResource(R.string.settings_overpass_title),
                subtitle = stringResource(R.string.settings_overpass_desc),
                checked = preferences.overpassScanEnabled,
                onCheckedChange = onOverpassScanChanged,
                testTag = "setting_overpass_switch"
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

            // Speed-adaptive radius multiplier slider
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

            // Quick visual QCVN 41 Sign Legend button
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Personal custom alert points JSON backup/restore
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Subtle, tasteful Author Footer + Version + Info (i) About button
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_author_footer")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SmallTagPill(
                                text = stringResource(R.string.app_version_tag),
                                color = CyanAccent
                            )
                        }
                        Text(
                            text = stringResource(R.string.author_credit),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SmallTagPill(
    text: String,
    color: androidx.compose.ui.graphics.Color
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
