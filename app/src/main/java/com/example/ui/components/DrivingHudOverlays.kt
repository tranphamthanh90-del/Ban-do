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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ActiveAlert
import com.example.model.AlertPoint
import com.example.model.AlertType
import com.example.model.DrivingTelemetry
import com.example.model.RouteOverlayState
import com.example.ui.theme.AlertCameraRed
import com.example.ui.theme.AlertNoStopAmber
import com.example.ui.theme.AlertSpeedAzure
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitGlass
import com.example.ui.theme.CockpitObsidian
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.NavRouteBlue
import com.example.ui.theme.SpeedDangerRed
import com.example.ui.theme.SpeedSafeEmerald
import com.example.ui.theme.TrafficSignBlack
import com.example.ui.theme.TrafficSignWhite

@Composable
fun TopStatusBar(
    telemetry: DrivingTelemetry,
    useGoogleMaps: Boolean,
    onToggleSimulation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Telemetry & Map source status pill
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
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (useGoogleMaps) {
                                stringResource(R.string.map_engine_google)
                            } else {
                                stringResource(R.string.map_engine_osm)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent
                        )
                    }
                }
            }
        }

        // Safety Simulation Mode Toggle (48dp touch height)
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
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("safety_sim_button")
        ) {
            Icon(
                imageVector = if (telemetry.isSimulated) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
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

@Composable
fun TopAlertBanner(
    activeAlert: ActiveAlert?,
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
            activeAlert?.point?.type == AlertType.SPEED_CAMERA -> AlertCameraRed
            activeAlert?.point?.type == AlertType.NO_STOPPING -> AlertNoStopAmber
            else -> AlertSpeedAzure
        }

        val bannerGradient = Brush.horizontalGradient(
            colors = listOf(
                alertColor.copy(alpha = if (isOverspeeding) pulseAlpha else 0.96f),
                alertColor.copy(alpha = 0.86f)
            )
        )

        val contentColor = if (!isOverspeeding && activeAlert?.point?.type == AlertType.NO_STOPPING) {
            CockpitObsidian
        } else {
            Color.White
        }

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
                .widthIn(max = 560.dp)
                .testTag("active_alert_banner")
        ) {
            Box(
                modifier = Modifier
                    .background(bannerGradient)
                    .padding(
                        horizontal = if (isInPipMode) 10.dp else 14.dp,
                        vertical = if (isInPipMode) 6.dp else 12.dp
                    )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(if (isInPipMode) 4.dp else 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isInPipMode) 6.dp else 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isInPipMode) 24.dp else 40.dp)
                                .clip(CircleShape)
                                .background(contentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    isOverspeeding -> Icons.Rounded.WarningAmber
                                    activeAlert != null -> alertTypeIcon(activeAlert.point.type)
                                    else -> Icons.Rounded.Speed
                                },
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(if (isInPipMode) 15.dp else 22.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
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
                                    text = activeAlert.point.name,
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
fun SpeedometerHudCluster(
    speedKmh: Int,
    speedLimitKmh: Int,
    isOverspeeding: Boolean,
    isInPipMode: Boolean,
    modifier: Modifier = Modifier
) {
    val speedColor by animateColorAsState(
        targetValue = if (isOverspeeding) SpeedDangerRed else SpeedSafeEmerald,
        animationSpec = tween(250),
        label = "speed_color"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isOverspeeding) SpeedDangerRed else CockpitBorder,
        animationSpec = tween(250),
        label = "hud_border"
    )

    Surface(
        color = CockpitGlass,
        shape = RoundedCornerShape(if (isInPipMode) 16.dp else 22.dp),
        border = BorderStroke(if (isOverspeeding) 2.dp else 1.dp, borderColor),
        shadowElevation = 10.dp,
        modifier = modifier.testTag("speedometer_cluster")
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (isInPipMode) 10.dp else 16.dp,
                vertical = if (isInPipMode) 8.dp else 12.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isInPipMode) 10.dp else 14.dp)
        ) {
            // Digital Speed Readout
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = speedKmh.toString(),
                    style = if (isInPipMode) {
                        MaterialTheme.typography.displayMedium.copy(fontSize = 26.sp, lineHeight = 28.sp)
                    } else {
                        MaterialTheme.typography.displayLarge
                    },
                    color = speedColor,
                    modifier = Modifier.testTag("current_speed_text")
                )
                Text(
                    text = stringResource(R.string.speed_unit_kmh),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // Authentic Vietnamese Circular Speed Limit Sign
            SpeedLimitSignBadge(
                speedLimitKmh = speedLimitKmh,
                diameterDp = if (isInPipMode) 40 else 56
            )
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
    val borderWidth = if (diameterDp <= 42) 4.dp else 5.5.dp
    val fontSize = when {
        diameterDp <= 36 -> 12.sp
        diameterDp <= 44 -> 14.sp
        else -> 19.sp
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
    isRouteVisible: Boolean,
    isFollowingVehicle: Boolean,
    onToggleVoice: () -> Unit,
    onRecenter: () -> Unit,
    onOpenAlertsList: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleDemoRoute: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Quick circular glass cockpit tools (guaranteed 48dp touch targets)
        HudIconActionButton(
            icon = if (voiceEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
            contentDescription = stringResource(
                if (voiceEnabled) R.string.action_toggle_voice_on else R.string.action_toggle_voice_off
            ),
            tint = if (voiceEnabled) CyanAccent else Color.White.copy(alpha = 0.55f),
            onClick = onToggleVoice,
            testTag = "voice_toggle_button"
        )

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

        Spacer(modifier = Modifier.height(4.dp))

        // Primary action: Demo Route ("Chỉ đường mẫu")
        Button(
            onClick = onToggleDemoRoute,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRouteVisible) CockpitGlass else NavRouteBlue,
                contentColor = Color.White
            ),
            border = BorderStroke(
                1.dp,
                if (isRouteVisible) NavRouteBlue else Color.White.copy(alpha = 0.25f)
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("demo_route_button")
        ) {
            Icon(
                imageVector = if (isRouteVisible) Icons.Rounded.Close else Icons.Rounded.AltRoute,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(
                    if (isRouteVisible) R.string.action_clear_route else R.string.action_demo_route
                ),
                style = MaterialTheme.typography.labelLarge
            )
        }

        // Primary action: Picture-in-Picture ("Bong bóng PiP")
        FilledTonalButton(
            onClick = onEnterPip,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = CockpitGlass,
                contentColor = CyanAccent
            ),
            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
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
            .widthIn(max = 560.dp)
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
    distanceMeters: Float,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = alertTypeColor(point.type)
    Surface(
        color = CockpitGlass,
        contentColor = Color.White,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .testTag("selected_point_callout")
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SpeedLimitSignBadge(
                speedLimitKmh = point.speedLimitKmh,
                diameterDp = 42
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(point.type.titleRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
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
    }
}

@Composable
fun RouteSummaryPill(
    routeState: RouteOverlayState,
    onClearRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = routeState.isVisible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Surface(
            color = CockpitGlass,
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, NavRouteBlue.copy(alpha = 0.75f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .testTag("route_summary_pill")
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AltRoute,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = stringResource(R.string.route_summary_title),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.route_summary_detail,
                            routeState.totalDistanceKm,
                            routeState.alertsOnRoute
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onClearRoute,
                    modifier = Modifier.testTag("clear_route_pill_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_clear_route),
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

fun alertTypeIcon(type: AlertType): ImageVector = when (type) {
    AlertType.SPEED_CAMERA -> Icons.Rounded.Videocam
    AlertType.NO_STOPPING -> Icons.Rounded.DoNotDisturbOn
    AlertType.SPEED_ZONE -> Icons.Rounded.Speed
}

fun alertTypeColor(type: AlertType): Color = when (type) {
    AlertType.SPEED_CAMERA -> AlertCameraRed
    AlertType.NO_STOPPING -> AlertNoStopAmber
    AlertType.SPEED_ZONE -> AlertSpeedAzure
}

@Composable
fun formatDistanceLabel(distanceMeters: Float): String {
    return if (distanceMeters >= 1000f) {
        stringResource(R.string.point_distance_km_format, distanceMeters / 1000f)
    } else {
        stringResource(R.string.point_distance_m_format, distanceMeters.toInt())
    }
}
