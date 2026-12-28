package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ActiveTurnInstruction
import com.example.model.ManeuverKind
import com.example.model.NavigationPhase
import com.example.model.NavigationRoute
import com.example.model.PlaceSuggestion
import com.example.model.VehicleProfile
import com.example.service.OsmNavigationService
import com.example.ui.theme.AlertCameraRed
import com.example.ui.theme.AlertNoStopAmber
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitGlass
import com.example.ui.theme.CockpitObsidian
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.NavRouteBlue
import com.example.ui.theme.SpeedDangerRed
import com.example.ui.theme.SpeedSafeEmerald
import kotlin.math.roundToInt

@Composable
fun DestinationSearchBar(
    query: String,
    isSearching: Boolean,
    isCalculatingRoute: Boolean,
    suggestions: List<PlaceSuggestion>,
    hasCompletedEmptySearch: Boolean,
    searchErrorRes: Int?,
    onQueryChanged: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSelectSuggestion: (PlaceSuggestion) -> Unit,
    onOpenGmapCoordDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val showNoResults = hasCompletedEmptySearch && !isSearching && searchErrorRes == null && suggestions.isEmpty()
    val showDropdown = isSearching || suggestions.isNotEmpty() || searchErrorRes != null || showNoResults

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = CockpitGlass,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (showDropdown) CyanAccent.copy(alpha = 0.7f) else CockpitBorder
            ),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("destination_search_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isSearching || isCalculatingRoute) {
                    CircularProgressIndicator(
                        color = CyanAccent,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChanged,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                        cursorBrush = SolidColor(CyanAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                suggestions.firstOrNull()?.let {
                                    focusManager.clearFocus()
                                    onSelectSuggestion(it)
                                } ?: focusManager.clearFocus()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("destination_search_input")
                    )
                }

                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            onClearQuery()
                        },
                        modifier = Modifier.testTag("clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.search_clear_cd),
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        onOpenGmapCoordDialog()
                    },
                    modifier = Modifier.testTag("open_gmap_coord_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PinDrop,
                        contentDescription = stringResource(R.string.gmap_coord_button_cd),
                        tint = SpeedSafeEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Autocomplete Dropdown
        AnimatedVisibility(
            visible = showDropdown,
            enter = expandVertically(animationSpec = spring(dampingRatio = 0.85f)) + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                color = CockpitGlass,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CockpitBorder),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_suggestions_dropdown")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    when {
                        isSearching -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = CyanAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.search_searching),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }

                        searchErrorRes != null -> {
                            Text(
                                text = stringResource(searchErrorRes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AlertNoStopAmber,
                                modifier = Modifier.padding(14.dp)
                            )
                        }

                        suggestions.isNotEmpty() -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                            ) {
                                items(suggestions, key = { it.id }) { suggestion ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                focusManager.clearFocus()
                                                onSelectSuggestion(suggestion)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                            .testTag("search_suggestion_${suggestion.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(CyanAccent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Place,
                                                contentDescription = null,
                                                tint = CyanAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        val isGoogleSource = suggestion.id.startsWith("ggeo_") ||
                                            suggestion.id.startsWith("gmap_")
                                        val sourceBadgeColor = if (isGoogleSource) SpeedSafeEmerald else CyanAccent
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = suggestion.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(sourceBadgeColor.copy(alpha = 0.2f))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(
                                                            if (isGoogleSource) {
                                                                R.string.search_source_google
                                                            } else {
                                                                R.string.search_source_osm
                                                            }
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = sourceBadgeColor
                                                    )
                                                }
                                            }
                                            Text(
                                                text = suggestion.subtitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White.copy(alpha = 0.68f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = CockpitBorder.copy(alpha = 0.6f))
                                }
                            }
                        }
                        showNoResults -> {
                            Text(
                                text = stringResource(R.string.search_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                focusManager.clearFocus()
                                onOpenGmapCoordDialog()
                            }
                            .background(SpeedSafeEmerald.copy(alpha = 0.12f))
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                            .testTag("dropdown_gmap_coord_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PinDrop,
                            contentDescription = null,
                            tint = SpeedSafeEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.gmap_coord_open_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = SpeedSafeEmerald,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.04f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.search_long_press_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TurnByTurnBanner(
    instruction: ActiveTurnInstruction?,
    navigationPhase: NavigationPhase,
    destinationName: String,
    isRerouting: Boolean,
    isInPipMode: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val visible = instruction != null &&
        (navigationPhase == NavigationPhase.NAVIGATING || navigationPhase == NavigationPhase.ARRIVED)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = 0.82f)
        ) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        if (instruction == null) return@AnimatedVisibility
        val isArrived = navigationPhase == NavigationPhase.ARRIVED
        val primaryText = if (isArrived) {
            stringResource(R.string.nav_arrived)
        } else {
            OsmNavigationService.formatStepInstruction(context, instruction.currentStep)
        }
        val distText = if (isArrived) {
            destinationName
        } else {
            OsmNavigationService.formatDistance(
                context,
                instruction.distanceToManeuverMeters.toDouble()
            )
        }

        val bannerBrush = Brush.horizontalGradient(
            colors = if (isArrived) {
                listOf(Color(0xFF0A6B4A), Color(0xFF0C4A5E))
            } else {
                listOf(Color(0xFF0B5D4B), Color(0xFF0E3A5C))
            }
        )

        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(if (isInPipMode) 14.dp else 20.dp),
            border = BorderStroke(1.2.dp, SpeedSafeEmerald.copy(alpha = 0.65f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .testTag("turn_by_turn_banner")
        ) {
            Column(modifier = Modifier.background(bannerBrush)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isInPipMode) 10.dp else 14.dp,
                            vertical = if (isInPipMode) 8.dp else 12.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isInPipMode) 8.dp else 14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isInPipMode) 30.dp else 48.dp)
                            .clip(RoundedCornerShape(if (isInPipMode) 10.dp else 14.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = maneuverIcon(instruction.currentStep.kind),
                            contentDescription = primaryText,
                            tint = Color.White,
                            modifier = Modifier.size(if (isInPipMode) 20.dp else 30.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = distText,
                            style = if (isInPipMode) {
                                MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp)
                            } else {
                                MaterialTheme.typography.displayMedium.copy(fontSize = 24.sp, lineHeight = 28.sp)
                            },
                            color = SpeedSafeEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = primaryText,
                            style = if (isInPipMode) {
                                MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            color = Color.White,
                            maxLines = if (isInPipMode) 1 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isRerouting) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AlertNoStopAmber.copy(alpha = 0.92f))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("rerouting_status_strip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CockpitObsidian,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.nav_rerouting_flexible_banner),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = CockpitObsidian,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val nextStep = instruction.nextStep
                    if (!isInPipMode && !isArrived && nextStep != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.28f))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.nav_then_prefix),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Icon(
                                imageVector = maneuverIcon(nextStep.kind),
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = OsmNavigationService.formatStepInstruction(context, nextStep),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RoutePreviewPanel(
    alternativeRoutes: List<NavigationRoute>,
    selectedRouteIndex: Int,
    vehicleProfile: VehicleProfile,
    onSelectRoute: (Int) -> Unit,
    onSelectVehicle: (VehicleProfile) -> Unit,
    onStartNavigation: () -> Unit,
    onSimulateRoute: () -> Unit,
    onOpenCorridorAlerts: () -> Unit,
    onClearRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val route = alternativeRoutes.getOrNull(selectedRouteIndex) ?: return
    val context = LocalContext.current
    val distLabel = OsmNavigationService.formatDistance(context, route.totalDistanceMeters)
    val etaLabel = OsmNavigationService.formatDuration(context, route.totalDurationSeconds)
    val corridorCount = route.corridorAlertIds.size
    val fastestSeconds = alternativeRoutes.firstOrNull()?.totalDurationSeconds ?: route.totalDurationSeconds

    Surface(
        color = CockpitGlass,
        contentColor = Color.White,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, NavRouteBlue.copy(alpha = 0.75f)),
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .testTag("route_preview_panel")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: destination + close button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Place,
                    contentDescription = null,
                    tint = SpeedSafeEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = route.destinationName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.nav_remaining_format, etaLabel, distLabel),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent
                    )
                }
                IconButton(
                    onClick = onClearRoute,
                    modifier = Modifier.testTag("close_route_preview_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.nav_end_clear),
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Multi-route comparison strip (2–3 OSRM alternative routes)
            if (alternativeRoutes.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    alternativeRoutes.forEachIndexed { idx, alt ->
                        val isSelected = idx == selectedRouteIndex
                        val altEta = OsmNavigationService.formatDuration(context, alt.totalDurationSeconds)
                        val altDist = OsmNavigationService.formatDistance(context, alt.totalDistanceMeters)
                        val deltaMin = ((alt.totalDurationSeconds - fastestSeconds) / 60.0).roundToInt()
                        val badgeTitle = if (idx == 0) {
                            stringResource(R.string.route_fastest_label)
                        } else {
                            stringResource(R.string.route_alt_label, idx + 1)
                        }

                        Surface(
                            color = if (isSelected) {
                                NavRouteBlue.copy(alpha = 0.28f)
                            } else {
                                Color.White.copy(alpha = 0.06f)
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (isSelected) 1.6.dp else 1.dp,
                                color = if (isSelected) CyanAccent else CockpitBorder
                            ),
                            modifier = Modifier
                                .widthIn(min = 138.dp, max = 186.dp)
                                .heightIn(min = 66.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectRoute(idx) }
                                .testTag("route_option_card_$idx")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = badgeTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (idx == 0) SpeedSafeEmerald else CyanAccent
                                    )
                                    if (idx > 0 && deltaMin > 0) {
                                        Text(
                                            text = stringResource(R.string.route_delta_plus, deltaMin),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AlertNoStopAmber
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    if (alt.corridorCameraCount > 0) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Videocam,
                                                contentDescription = null,
                                                tint = AlertCameraRed,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = alt.corridorCameraCount.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AlertCameraRed,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "$altEta • $altDist",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )

                                if (alt.summaryRoadName.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.route_via_road, alt.summaryRoadName),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Vehicle mode selector + Corridor alerts pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VehicleToggleChip(
                    selected = vehicleProfile == VehicleProfile.MOTORBIKE,
                    icon = Icons.Rounded.TwoWheeler,
                    label = stringResource(R.string.vehicle_motorbike),
                    onClick = { onSelectVehicle(VehicleProfile.MOTORBIKE) },
                    testTag = "vehicle_motorbike_chip"
                )
                VehicleToggleChip(
                    selected = vehicleProfile == VehicleProfile.CAR,
                    icon = Icons.Rounded.DirectionsCar,
                    label = stringResource(R.string.vehicle_car),
                    onClick = { onSelectVehicle(VehicleProfile.CAR) },
                    testTag = "vehicle_car_chip"
                )

                Spacer(modifier = Modifier.weight(1f))

                Surface(
                    color = if (corridorCount > 0) AlertNoStopAmber.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (corridorCount > 0) AlertNoStopAmber.copy(alpha = 0.7f) else CockpitBorder
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenCorridorAlerts() }
                        .testTag("corridor_alerts_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (corridorCount > 0) AlertNoStopAmber else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (corridorCount > 0) {
                                stringResource(R.string.nav_corridor_alerts_badge, corridorCount)
                            } else {
                                stringResource(R.string.nav_no_corridor_alerts)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Primary Navigation Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartNavigation,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SpeedSafeEmerald,
                        contentColor = CockpitObsidian
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("start_navigation_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Navigation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.nav_start),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onSimulateRoute,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = NavRouteBlue.copy(alpha = 0.28f),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("simulate_route_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.nav_simulate_route),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveNavigationBar(
    route: NavigationRoute,
    instruction: ActiveTurnInstruction?,
    isSimulated: Boolean,
    hasMultipleRoutes: Boolean,
    onSwitchRoute: () -> Unit,
    onToggleSimulation: () -> Unit,
    onEndNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val remainingDist = instruction?.remainingDistanceMeters ?: route.totalDistanceMeters
    val remainingDur = instruction?.remainingDurationSeconds ?: route.totalDurationSeconds
    val distLabel = OsmNavigationService.formatDistance(context, remainingDist)
    val etaLabel = OsmNavigationService.formatDuration(context, remainingDur)
    val corridorCount = route.corridorAlertIds.size

    Surface(
        color = CockpitGlass,
        contentColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, CockpitBorder),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .testTag("active_navigation_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = etaLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = SpeedSafeEmerald,
                    maxLines = 1
                )
                Text(
                    text = "$distLabel • " + if (corridorCount > 0) {
                        stringResource(R.string.nav_corridor_alerts_badge, corridorCount)
                    } else {
                        route.destinationName
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasMultipleRoutes) {
                FilledTonalButton(
                    onClick = onSwitchRoute,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = NavRouteBlue.copy(alpha = 0.3f),
                        contentColor = CyanAccent
                    ),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("switch_route_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AltRoute,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.route_switch_action),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            FilledTonalButton(
                onClick = onToggleSimulation,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isSimulated) AlertNoStopAmber else Color.White.copy(alpha = 0.1f),
                    contentColor = if (isSimulated) CockpitObsidian else Color.White
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("active_nav_sim_button")
            ) {
                Icon(
                    imageVector = if (isSimulated) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(
                        if (isSimulated) R.string.nav_stop_simulate else R.string.sim_mode_short
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Button(
                onClick = onEndNavigation,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpeedDangerRed,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("end_navigation_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = stringResource(R.string.action_clear_route),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun VehicleToggleChip(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) CyanAccent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
        contentColor = if (selected) CyanAccent else Color.White.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (selected) CyanAccent else CockpitBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

fun maneuverIcon(kind: ManeuverKind): ImageVector = when (kind) {
    ManeuverKind.DEPART -> Icons.Rounded.Navigation
    ManeuverKind.ARRIVE -> Icons.Rounded.Flag
    ManeuverKind.TURN_LEFT -> Icons.Rounded.TurnLeft
    ManeuverKind.TURN_RIGHT -> Icons.Rounded.TurnRight
    ManeuverKind.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverKind.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverKind.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    ManeuverKind.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    ManeuverKind.UTURN -> Icons.Rounded.UTurnLeft
    ManeuverKind.STRAIGHT -> Icons.Rounded.Straight
    ManeuverKind.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
    ManeuverKind.MERGE -> Icons.Rounded.Merge
}
