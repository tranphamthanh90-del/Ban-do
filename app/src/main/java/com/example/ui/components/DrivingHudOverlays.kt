package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ActiveAlert
import com.example.model.AlertFilterGroup
import com.example.model.AlertPoint
import com.example.model.AlertSource
import com.example.model.AlertType
import com.example.model.ApplicableVehicles
import com.example.model.DrivingTelemetry
import com.example.model.MapCameraView
import com.example.model.MapDataSource
import com.example.model.VehicleProfile
import com.example.ui.theme.AlertCameraRed
import com.example.ui.theme.AlertNoStopAmber
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitGlass
import com.example.ui.theme.CockpitObsidian
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.NavRouteBlue
import com.example.ui.theme.SpeedDangerRed
import com.example.ui.theme.SpeedSafeEmerald
import com.example.ui.theme.TrafficSignBlack
import com.example.ui.theme.TrafficSignWhite
import kotlin.math.roundToInt

@Composable
fun TopStatusBar(
    telemetry: DrivingTelemetry,
    vehicleProfile: VehicleProfile,
    showSimButton: Boolean,
    onToggleVehicleProfile: () -> Unit,
    onToggleSimulation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (telemetry.isSimulated) AlertNoStopAmber else CockpitGlass,
                contentColor = if (telemetry.isSimulated) CockpitObsidian else Color.White,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (telemetry.isSimulated) Color.White.copy(alpha = 0.6f) else CockpitBorder
                ),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("telemetry_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (telemetry.isSimulated) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.sim_mode_badge),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else {
                        val dotColor = if (telemetry.hasGpsFix) SpeedSafeEmerald else CyanAccent
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = if (telemetry.hasGpsFix) {
                                stringResource(R.string.gps_live)
                            } else {
                                stringResource(R.string.gps_waiting)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Quick 1-tap Vehicle Mode Switcher chip (Xe máy / Ô tô) directly on the map toolbar
            QuickVehicleModeChip(
                vehicleProfile = vehicleProfile,
                onClick = onToggleVehicleProfile
            )
        }

        if (showSimButton) {
            FilledTonalButton(
                onClick = onToggleSimulation,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (telemetry.isSimulated) SpeedDangerRed else CockpitGlass,
                    contentColor = Color.White
                ),
                border = BorderStroke(
                    1.dp,
                    if (telemetry.isSimulated) Color.White.copy(alpha = 0.4f) else CockpitBorder
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("safety_sim_button")
            ) {
                Icon(
                    imageVector = if (telemetry.isSimulated) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (telemetry.isSimulated) {
                        stringResource(R.string.action_stop_sim)
                    } else {
                        stringResource(R.string.sim_mode_short)
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun QuickVehicleModeChip(
    vehicleProfile: VehicleProfile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(vehicleProfile.labelRes)
    val cd = stringResource(R.string.vehicle_mode_cd, label)
    val icon = if (vehicleProfile == VehicleProfile.MOTORBIKE) {
        Icons.Rounded.TwoWheeler
    } else {
        Icons.Rounded.DirectionsCar
    }
    val accent = if (vehicleProfile == VehicleProfile.MOTORBIKE) SpeedSafeEmerald else CyanAccent

    Surface(
        color = CockpitGlass,
        contentColor = accent,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.7f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = cd }
            .testTag("quick_vehicle_toggle_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TopAlertBanner(
    activeAlert: ActiveAlert?,
    vehicleProfile: VehicleProfile,
    isOverspeeding: Boolean,
    speedLimitKmh: Int,
    isInPipMode: Boolean,
    modifier: Modifier = Modifier
) {
    val visible = activeAlert != null || isOverspeeding
    val pulseTransition = rememberInfiniteTransition(label = "alert_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = 0.8f)
        ) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        val alertColor = when {
            isOverspeeding -> SpeedDangerRed
            activeAlert != null -> alertTypeColor(activeAlert.point.type)
            else -> NavRouteBlue
        }

        val bannerGradient = Brush.horizontalGradient(
            colors = listOf(
                alertColor.copy(alpha = if (isOverspeeding) pulseAlpha else 0.96f),
                alertColor.copy(alpha = 0.86f)
            )
        )

        val isLightAmberBg = !isOverspeeding && (
            activeAlert?.point?.type?.group == AlertFilterGroup.TRAFFIC_LIGHT ||
                activeAlert?.point?.type?.group == AlertFilterGroup.HAZARD_INFRA
            )
        val contentColor = if (isLightAmberBg) CockpitObsidian else Color.White

        Surface(
            shape = RoundedCornerShape(if (isInPipMode) 12.dp else 18.dp),
            shadowElevation = 10.dp,
            border = BorderStroke(
                width = if (isOverspeeding) 2.dp else 1.dp,
                color = Color.White.copy(alpha = if (isOverspeeding) 0.9f else 0.35f)
            ),
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .testTag("active_alert_banner")
        ) {
            Box(
                modifier = Modifier
                    .background(bannerGradient)
                    .padding(
                        horizontal = if (isInPipMode) 10.dp else 14.dp,
                        vertical = if (isInPipMode) 6.dp else 10.dp
                    )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(if (isInPipMode) 4.dp else 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isInPipMode) 6.dp else 12.dp)
                    ) {
                        if (activeAlert != null) {
                            QcvnSignBadge(
                                type = activeAlert.point.type,
                                speedLimitKmh = activeAlert.point.speedLimitFor(vehicleProfile),
                                size = if (isInPipMode) 28.dp else 44.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(if (isInPipMode) 24.dp else 38.dp)
                                    .clip(CircleShape)
                                    .background(contentColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(if (isInPipMode) 15.dp else 22.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            if (!isInPipMode && activeAlert != null && !isOverspeeding) {
                                val catRes = alertCategoryHeaderRes(activeAlert.point.type)
                                val showSpeedLimitPill = isSpeedOrCameraAlert(activeAlert.point.type)
                                val limitKmh = activeAlert.point.speedLimitFor(vehicleProfile)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(contentColor.copy(alpha = 0.22f))
                                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    ) {
                                        Text(
                                            text = stringResource(catRes),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = contentColor,
                                            maxLines = 1
                                        )
                                    }
                                    if (showSpeedLimitPill) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(CockpitObsidian.copy(alpha = 0.42f))
                                                .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.alert_sign_max_speed_pill, limitKmh),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                            }

                            val headline = when {
                                isOverspeeding -> stringResource(R.string.overspeed_warning, speedLimitKmh)
                                activeAlert != null -> stringResource(
                                    R.string.alert_ahead_format,
                                    activeAlert.distanceMeters,
                                    stringResource(activeAlert.point.type.titleRes)
                                )
                                else -> ""
                            }

                            Text(
                                text = headline,
                                style = if (isInPipMode) {
                                    MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp)
                                } else {
                                    MaterialTheme.typography.titleMedium
                                },
                                fontWeight = FontWeight.Bold,
                                color = contentColor,
                                maxLines = if (isInPipMode) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (!isInPipMode && activeAlert != null) {
                                Text(
                                    text = "${activeAlert.point.type.qcvnCode} • ${activeAlert.point.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = contentColor.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (!isInPipMode && activeAlert != null) {
                        LinearProgressIndicator(
                            progress = { activeAlert.proximityFraction },
                            color = contentColor,
                            trackColor = contentColor.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingAlertSignCard(
    nearbyAlerts: List<ActiveAlert>,
    vehicleProfile: VehicleProfile,
    isOverspeeding: Boolean,
    isInPipMode: Boolean,
    onSelectAlert: (AlertPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryAlert = nearbyAlerts.firstOrNull()
    val secondaryAlerts = if (nearbyAlerts.size > 1) nearbyAlerts.drop(1).take(2) else emptyList()

    val pulseTransition = rememberInfiniteTransition(label = "floating_sign_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(520),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floating_sign_border_alpha"
    )

    AnimatedVisibility(
        visible = primaryAlert != null,
        enter = scaleIn(
            initialScale = 0.78f,
            animationSpec = spring(dampingRatio = 0.72f)
        ) + fadeIn(animationSpec = tween(200)),
        exit = scaleOut(targetScale = 0.82f, animationSpec = tween(180)) + fadeOut(animationSpec = tween(180)),
        modifier = modifier
    ) {
        if (primaryAlert != null) {
            val alertType = primaryAlert.point.type
            val accentColor = alertTypeColor(alertType)
            val isProhibition = alertType.group == AlertFilterGroup.PROHIBITION
            val isCameraOrSpeed = isSpeedOrCameraAlert(alertType)
            val isDanger = isOverspeeding || alertType.isHighPriorityDanger || isProhibition
            val borderColor = if (isDanger) {
                accentColor.copy(alpha = pulseAlpha)
            } else {
                accentColor.copy(alpha = 0.88f)
            }
            val signTitle = stringResource(alertType.titleRes)
            val categoryLabel = stringResource(alertCategoryHeaderRes(alertType))
            val limitKmh = primaryAlert.point.speedLimitFor(vehicleProfile)
            val cdText = stringResource(
                R.string.alert_sign_box_cd,
                signTitle,
                primaryAlert.distanceMeters
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Surface(
                    color = CockpitGlass,
                    shape = RoundedCornerShape(if (isInPipMode) 14.dp else 20.dp),
                    border = BorderStroke(if (isDanger) 2.2.dp else 1.5.dp, borderColor),
                    shadowElevation = if (isDanger) 14.dp else 10.dp,
                    modifier = Modifier
                        .widthIn(
                            min = if (isInPipMode) 88.dp else 132.dp,
                            max = if (isInPipMode) 118.dp else 160.dp
                        )
                        .clip(RoundedCornerShape(if (isInPipMode) 14.dp else 20.dp))
                        .clickable(enabled = !isInPipMode) { onSelectAlert(primaryAlert.point) }
                        .semantics { contentDescription = cdText }
                        .testTag("floating_alert_sign_box")
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (isInPipMode) 8.dp else 10.dp,
                            vertical = if (isInPipMode) 6.dp else 8.dp
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (isInPipMode) 3.dp else 5.dp)
                    ) {
                        // Bold category banner strip: CAMERA PHẠT NGUỘI / PHẠT TỐC ĐỘ / BIỂN CẤM
                        if (!isInPipMode) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accentColor.copy(alpha = 0.26f))
                                    .padding(horizontal = 6.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = categoryLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = if (alertType.group == AlertFilterGroup.HAZARD_INFRA ||
                                        alertType.group == AlertFilterGroup.TRAFFIC_LIGHT
                                    ) {
                                        AlertNoStopAmber
                                    } else {
                                        Color.White
                                    },
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // QCVN code pill + live distance badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accentColor.copy(alpha = 0.22f))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = alertType.qcvnCode,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = if (isInPipMode) 9.sp else 10.sp
                                    ),
                                    color = accentColor,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.alert_sign_box_distance_m,
                                    primaryAlert.distanceMeters
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = if (isInPipMode) 10.sp else 12.sp
                                ),
                                color = if (isDanger) SpeedDangerRed else Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }

                        // Large official QCVN 41 sign graphic
                        QcvnSignBadge(
                            type = alertType,
                            speedLimitKmh = limitKmh,
                            size = if (isInPipMode) 36.dp else 58.dp
                        )

                        // Speed limit chip for Camera phạt nguội & Phạt tốc độ
                        if (!isInPipMode && isCameraOrSpeed) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = TrafficSignWhite,
                                border = BorderStroke(1.6.dp, AlertCameraRed)
                            ) {
                                Text(
                                    text = stringResource(R.string.alert_sign_max_speed_pill, limitKmh),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TrafficSignBlack,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                                )
                            }
                        }

                        // Vietnamese sign name
                        Text(
                            text = signTitle,
                            style = if (isInPipMode) {
                                MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp)
                            } else {
                                MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 13.5.sp)
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        // Compact proximity progress bar
                        if (!isInPipMode) {
                            LinearProgressIndicator(
                                progress = { primaryAlert.proximityFraction },
                                color = if (isDanger) SpeedDangerRed else accentColor,
                                trackColor = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }

                // Up to 2 simultaneous secondary QCVN 41 signs when overlapping zones occur
                if (!isInPipMode && secondaryAlerts.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        secondaryAlerts.forEach { sec ->
                            val secColor = alertTypeColor(sec.point.type)
                            val secTitle = stringResource(sec.point.type.titleRes)
                            val secCd = stringResource(R.string.alert_sign_box_cd, secTitle, sec.distanceMeters)
                            Surface(
                                color = CockpitGlass,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.2.dp, secColor.copy(alpha = 0.78f)),
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectAlert(sec.point) }
                                    .semantics { contentDescription = secCd }
                                    .testTag("floating_alert_secondary_${sec.point.type.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    QcvnSignBadge(
                                        type = sec.point.type,
                                        speedLimitKmh = sec.point.speedLimitFor(vehicleProfile),
                                        size = 30.dp
                                    )
                                    Column(horizontalAlignment = Alignment.Start) {
                                        Text(
                                            text = sec.point.type.qcvnCode,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                            color = secColor,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.alert_sign_box_distance_m,
                                                sec.distanceMeters
                                            ),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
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
}

private fun alertCategoryHeaderRes(type: AlertType): Int = when (type) {
    AlertType.SPEED_CAMERA,
    AlertType.RED_LIGHT_CAMERA,
    AlertType.LANE_CAMERA,
    AlertType.NO_STOP_CAMERA -> R.string.alert_cat_camera_fine

    AlertType.MOBILE_RADAR,
    AlertType.SPEED_ZONE -> R.string.alert_cat_speed_fine

    AlertType.RESIDENTIAL_ENTER,
    AlertType.RESIDENTIAL_EXIT,
    AlertType.END_RESTRICTIONS -> R.string.alert_cat_residential

    else -> if (type.group == AlertFilterGroup.PROHIBITION) {
        R.string.alert_cat_prohibition
    } else {
        R.string.alert_cat_warning
    }
}

private fun isSpeedOrCameraAlert(type: AlertType): Boolean = when (type) {
    AlertType.SPEED_CAMERA,
    AlertType.RED_LIGHT_CAMERA,
    AlertType.LANE_CAMERA,
    AlertType.NO_STOP_CAMERA,
    AlertType.MOBILE_RADAR,
    AlertType.SPEED_ZONE -> true
    else -> false
}

@Composable
fun SpeedometerHudCluster(
    speedKmh: Int,
    speedLimitKmh: Int,
    vehicleProfile: VehicleProfile,
    isOverspeeding: Boolean,
    isDangerAlertActive: Boolean,
    isInPipMode: Boolean,
    speedometerScale: Float = 1.0f,
    onToggleVehicleProfile: () -> Unit,
    onCycleSpeedometerSize: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scale = if (isInPipMode) 1.0f else speedometerScale.coerceIn(0.70f, 1.45f)

    val speedColor by animateColorAsState(
        targetValue = if (isOverspeeding) SpeedDangerRed else SpeedSafeEmerald,
        animationSpec = tween(250),
        label = "speed_color"
    )

    val dangerPulse = rememberInfiniteTransition(label = "speedo_danger_pulse")
    val glowAlpha by dangerPulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(520),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    val activeBorderColor = if (isOverspeeding || isDangerAlertActive) {
        SpeedDangerRed.copy(alpha = glowAlpha)
    } else {
        CockpitBorder
    }

    val vehicleIcon = if (vehicleProfile == VehicleProfile.MOTORBIKE) {
        Icons.Rounded.TwoWheeler
    } else {
        Icons.Rounded.DirectionsCar
    }
    val vehicleAccent = if (vehicleProfile == VehicleProfile.MOTORBIKE) SpeedSafeEmerald else CyanAccent
    val vehicleCd = stringResource(R.string.vehicle_mode_cd, stringResource(vehicleProfile.labelRes))
    val resizeCd = stringResource(R.string.speedo_resize_cd)

    val cornerDp = if (isInPipMode) 16.dp else (22f * scale).coerceIn(14f, 30f).dp
    val padHorizontal = if (isInPipMode) 8.dp else (14f * scale).coerceIn(8f, 22f).dp
    val padVertical = if (isInPipMode) 6.dp else (10f * scale).coerceIn(6f, 16f).dp
    val itemSpacing = if (isInPipMode) 8.dp else (12f * scale).coerceIn(7f, 18f).dp
    val signDiameterDp = if (isInPipMode) 38 else (52f * scale).roundToInt().coerceIn(36, 78)
    val vehicleBadgeSize = if (isInPipMode) 18.dp else (22f * scale).coerceIn(16f, 32f).dp
    val vehicleIconSize = if (isInPipMode) 11.dp else (14f * scale).coerceIn(10f, 20f).dp

    Surface(
        color = CockpitGlass,
        shape = RoundedCornerShape(cornerDp),
        border = BorderStroke(
            width = if (isOverspeeding || isDangerAlertActive) 2.5.dp else 1.dp,
            color = activeBorderColor
        ),
        shadowElevation = if (isDangerAlertActive) 16.dp else 10.dp,
        modifier = modifier.testTag("speedometer_cluster")
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = padHorizontal,
                vertical = padVertical
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(itemSpacing)
        ) {
            Column(
                horizontalAlignment = Alignment.Start,
                modifier = Modifier
                    .then(
                        if (!isInPipMode) {
                            Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onCycleSpeedometerSize)
                                .semantics { contentDescription = resizeCd }
                                .testTag("speedometer_resize_tap")
                        } else {
                            Modifier
                        }
                    )
            ) {
                Text(
                    text = speedKmh.toString(),
                    style = if (isInPipMode) {
                        MaterialTheme.typography.displayMedium.copy(fontSize = 24.sp, lineHeight = 26.sp)
                    } else {
                        MaterialTheme.typography.displayLarge.copy(
                            fontSize = (38f * scale).sp,
                            lineHeight = (42f * scale).sp
                        )
                    },
                    color = speedColor,
                    modifier = Modifier.testTag("current_speed_text")
                )
                Text(
                    text = stringResource(R.string.speed_unit_kmh),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = if (isInPipMode) 11.sp else (12f * scale).coerceIn(9f, 18f).sp
                    ),
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // Speed limit sign + attached Vehicle Icon indicator (visible in both Full HUD & PiP!)
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(enabled = !isInPipMode, onClick = onToggleVehicleProfile)
                    .semantics { contentDescription = vehicleCd }
                    .testTag("speed_sign_vehicle_badge")
            ) {
                SpeedLimitSignBadge(
                    speedLimitKmh = speedLimitKmh,
                    diameterDp = signDiameterDp
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(vehicleBadgeSize)
                        .clip(CircleShape)
                        .background(CockpitObsidian)
                        .border(1.4.dp, vehicleAccent, CircleShape)
                ) {
                    Icon(
                        imageVector = vehicleIcon,
                        contentDescription = null,
                        tint = vehicleAccent,
                        modifier = Modifier.size(vehicleIconSize)
                    )
                }
            }
        }
    }
}

@Composable
fun SpeedLimitSignBadge(
    speedLimitKmh: Int,
    diameterDp: Int,
    modifier: Modifier = Modifier
) {
    val cdText = stringResource(R.string.speed_limit_cd, speedLimitKmh)
    val borderWidth = when {
        diameterDp <= 42 -> 4.dp
        diameterDp <= 58 -> 5.dp
        else -> 6.dp
    }
    val fontSize = when {
        diameterDp <= 36 -> 12.sp
        diameterDp <= 44 -> 14.sp
        diameterDp <= 56 -> 18.sp
        diameterDp <= 66 -> 22.sp
        else -> 26.sp
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(diameterDp.dp)
            .clip(CircleShape)
            .background(TrafficSignWhite)
            .border(borderWidth, AlertCameraRed, CircleShape)
            .semantics { contentDescription = cdText }
            .testTag("speed_limit_sign")
    ) {
        Text(
            text = speedLimitKmh.toString(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = fontSize,
                fontWeight = FontWeight.Bold
            ),
            color = TrafficSignBlack
        )
    }
}

@Composable
fun CockpitActionRail(
    voiceEnabled: Boolean,
    overpassScanEnabled: Boolean,
    isScanningOverpass: Boolean,
    hasActiveRoute: Boolean,
    isFollowingVehicle: Boolean,
    onToggleVoice: () -> Unit,
    onToggleOverpassScan: () -> Unit,
    onOpenReportPoint: () -> Unit,
    onRecenter: () -> Unit,
    onOpenAlertsList: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestDemoRoute: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HudIconActionButton(
            icon = if (voiceEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
            contentDescription = stringResource(
                if (voiceEnabled) R.string.action_toggle_voice_on else R.string.action_toggle_voice_off
            ),
            tint = if (voiceEnabled) CyanAccent else Color.White.copy(alpha = 0.55f),
            onClick = onToggleVoice,
            testTag = "voice_toggle_button"
        )

        Surface(
            color = if (overpassScanEnabled) CyanAccent.copy(alpha = 0.22f) else CockpitGlass,
            shape = CircleShape,
            border = BorderStroke(
                1.dp,
                if (overpassScanEnabled) CyanAccent else CockpitBorder
            ),
            shadowElevation = 6.dp
        ) {
            IconButton(
                onClick = onToggleOverpassScan,
                modifier = Modifier.testTag("overpass_scan_button")
            ) {
                if (isScanningOverpass) {
                    CircularProgressIndicator(
                        color = CyanAccent,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = stringResource(R.string.action_overpass_scan),
                        tint = if (overpassScanEnabled) CyanAccent else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        HudIconActionButton(
            icon = if (isFollowingVehicle) Icons.Rounded.GpsFixed else Icons.Rounded.MyLocation,
            contentDescription = stringResource(R.string.action_recenter),
            tint = if (isFollowingVehicle) SpeedSafeEmerald else Color.White,
            onClick = onRecenter,
            testTag = "recenter_button"
        )

        HudIconActionButton(
            icon = Icons.Rounded.WarningAmber,
            contentDescription = stringResource(R.string.action_alert_points),
            tint = AlertNoStopAmber,
            onClick = onOpenAlertsList,
            testTag = "alerts_list_button"
        )

        HudIconActionButton(
            icon = Icons.Rounded.Tune,
            contentDescription = stringResource(R.string.action_settings),
            tint = Color.White,
            onClick = onOpenSettings,
            testTag = "settings_button"
        )

        FilledTonalButton(
            onClick = onOpenReportPoint,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = AlertNoStopAmber,
                contentColor = CockpitObsidian
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("report_point_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.AddLocationAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.action_report_point),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (!hasActiveRoute) {
            Button(
                onClick = onRequestDemoRoute,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NavRouteBlue,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("demo_route_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AltRoute,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_demo_route),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        FilledTonalButton(
            onClick = onEnterPip,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = CockpitGlass,
                contentColor = CyanAccent
            ),
            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("enter_pip_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.PictureInPictureAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_enter_pip),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
fun MapZoomControls(
    isZoomLocked: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggleZoomLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CockpitGlass,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
            width = if (isZoomLocked) 1.5.dp else 1.dp,
            color = if (isZoomLocked) AlertNoStopAmber else CockpitBorder
        ),
        shadowElevation = 8.dp,
        modifier = modifier.testTag("map_zoom_controls")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onZoomOut,
                modifier = Modifier.testTag("map_zoom_out_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.map_zoom_out_cd),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            VerticalDivider(
                color = CockpitBorder,
                modifier = Modifier.height(24.dp)
            )
            IconButton(
                onClick = onToggleZoomLock,
                modifier = Modifier
                    .background(
                        if (isZoomLocked) AlertNoStopAmber.copy(alpha = 0.22f) else Color.Transparent
                    )
                    .testTag("map_zoom_lock_button")
            ) {
                Icon(
                    imageVector = if (isZoomLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = stringResource(
                        if (isZoomLocked) R.string.map_zoom_unlock_cd else R.string.map_zoom_lock_cd
                    ),
                    tint = if (isZoomLocked) AlertNoStopAmber else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
            VerticalDivider(
                color = CockpitBorder,
                modifier = Modifier.height(24.dp)
            )
            IconButton(
                onClick = onZoomIn,
                modifier = Modifier.testTag("map_zoom_in_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.map_zoom_in_cd),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun Map3dToggleButton(
    cameraView: MapCameraView,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val is3d = cameraView == MapCameraView.VIEW_3D
    val cd = stringResource(R.string.map_3d_toggle_cd)
    Surface(
        color = if (is3d) NavRouteBlue.copy(alpha = 0.34f) else CockpitGlass,
        shape = CircleShape,
        border = BorderStroke(
            width = if (is3d) 1.6.dp else 1.dp,
            color = if (is3d) CyanAccent else CockpitBorder
        ),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .semantics { contentDescription = cd }
                .testTag("map_3d_toggle_button")
        ) {
            Text(
                text = stringResource(if (is3d) R.string.map_3d_short else R.string.map_2d_short),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (is3d) CyanAccent else Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
fun MapLayerToggleButton(
    dataSource: MapDataSource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, tint) = when (dataSource) {
        MapDataSource.OSM_GOOGLE_HYBRID -> Icons.Rounded.Layers to SpeedSafeEmerald
        MapDataSource.GOOGLE_SATELLITE_OSM -> Icons.Rounded.SatelliteAlt to AlertNoStopAmber
        MapDataSource.OSM_STANDARD -> Icons.Rounded.Public to CyanAccent
    }
    Surface(
        color = CockpitGlass,
        shape = CircleShape,
        border = BorderStroke(1.2.dp, tint.copy(alpha = 0.65f)),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag("map_layer_toggle_button")
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.map_layer_switch_cd),
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun HudIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = CockpitGlass,
        shape = CircleShape,
        border = BorderStroke(1.dp, CockpitBorder),
        shadowElevation = 6.dp
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun LocationPermissionBanner(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CockpitGlass,
        contentColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .testTag("location_permission_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GpsNotFixed,
                contentDescription = null,
                tint = CyanAccent,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = stringResource(R.string.permission_location_rationale),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent,
                    contentColor = CockpitObsidian
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("grant_location_button")
            ) {
                Text(
                    text = stringResource(R.string.action_grant_location),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun SelectedPointCallout(
    point: AlertPoint,
    vehicleProfile: VehicleProfile,
    distanceMeters: Float,
    onNavigateToPoint: () -> Unit,
    onDeleteCustomPoint: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = alertTypeColor(point.type)
    val effectiveLimit = point.speedLimitFor(vehicleProfile)

    Surface(
        color = CockpitGlass,
        contentColor = Color.White,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .testTag("selected_point_callout")
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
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
                            text = "${point.type.qcvnCode} • ${stringResource(point.type.titleRes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (point.applicableVehicles != ApplicableVehicles.ALL) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AlertNoStopAmber.copy(alpha = 0.22f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = stringResource(point.applicableVehicles.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlertNoStopAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (point.source != AlertSource.DEFAULT) {
                            val tagRes = if (point.source == AlertSource.OVERPASS_OSM) {
                                R.string.source_osm_tag
                            } else {
                                R.string.source_custom_tag
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CyanAccent.copy(alpha = 0.22f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = stringResource(tagRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = point.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${point.roadName} • ${formatDistanceLabel(distanceMeters)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_selected_point_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onNavigateToPoint,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NavRouteBlue,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("navigate_to_selected_point_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Directions,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_navigate_here),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (point.source == AlertSource.USER_CUSTOM && onDeleteCustomPoint != null) {
                    Surface(
                        color = SpeedDangerRed.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SpeedDangerRed.copy(alpha = 0.65f))
                    ) {
                        IconButton(
                            onClick = { onDeleteCustomPoint(point.id) },
                            modifier = Modifier.testTag("delete_selected_custom_point_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete_point),
                                tint = SpeedDangerRed,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun formatDistanceLabel(distanceMeters: Float): String {
    return if (distanceMeters >= 1000f) {
        stringResource(R.string.point_distance_km_format, distanceMeters / 1000f)
    } else {
        stringResource(R.string.point_distance_m_format, distanceMeters.toInt())
    }
}
