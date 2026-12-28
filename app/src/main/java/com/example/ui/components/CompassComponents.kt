package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CardinalDirection
import com.example.model.MapOrientationMode
import com.example.ui.theme.CockpitBorder
import com.example.ui.theme.CockpitGlass
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.SpeedDangerRed
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shortest-arc continuous angle helper so animated compass needles never spin
 * backward 350 degrees when crossing between 359° and 0°.
 */
@Composable
private fun rememberShortestAngle(targetDegrees: Float): Float {
    var continuousAngle by remember { mutableFloatStateOf(targetDegrees) }
    val delta = ((targetDegrees - continuousAngle + 540f) % 360f + 360f) % 360f - 180f
    val nextAngle = continuousAngle + delta
    SideEffect {
        continuousAngle = nextAngle
    }
    val animated by animateFloatAsState(
        targetValue = nextAngle,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "shortest_angle"
    )
    return animated
}

/**
 * Google Maps-style circular compass control:
 * - Red arrowhead always points North (B/N), white/silver arrowhead points South (N/S).
 * - Smoothly rotates in sync with current map bearing.
 * - Tap toggles between North-Up (0°) and Heading-Up (auto-rotate with vehicle).
 */
@Composable
fun GoogleMapsCompassButton(
    mapBearingDegrees: Float,
    orientationMode: MapOrientationMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // On screen, map North sits at -mapBearingDegrees relative to top-of-screen
    val animatedNeedleRotation = rememberShortestAngle(-mapBearingDegrees)
    val isHeadingUp = orientationMode == MapOrientationMode.HEADING_UP

    val cdText = stringResource(
        if (isHeadingUp) {
            R.string.compass_button_cd_heading_up
        } else {
            R.string.compass_button_cd_north_up
        }
    )

    Surface(
        color = CockpitGlass,
        shape = CircleShape,
        border = BorderStroke(
            width = if (isHeadingUp) 1.8.dp else 1.2.dp,
            color = if (isHeadingUp) CyanAccent else CockpitBorder
        ),
        shadowElevation = 8.dp,
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = cdText }
            .testTag("compass_mode_button")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val dialRadius = size.minDimension * 0.44f

                // Outer cardinal micro-ticks rotating with the compass ring
                rotate(degrees = animatedNeedleRotation, pivot = center) {
                    for (deg in 0 until 360 step 45) {
                        val isCardinal = deg % 90 == 0
                        val rad = Math.toRadians((deg - 90).toDouble())
                        val outerR = dialRadius
                        val innerR = dialRadius - if (isCardinal) 4.5.dp.toPx() else 2.5.dp.toPx()
                        val tickColor = when (deg) {
                            0 -> SpeedDangerRed
                            else -> Color.White.copy(alpha = if (isCardinal) 0.55f else 0.25f)
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(
                                center.x + (cos(rad) * innerR).toFloat(),
                                center.y + (sin(rad) * innerR).toFloat()
                            ),
                            end = Offset(
                                center.x + (cos(rad) * outerR).toFloat(),
                                center.y + (sin(rad) * outerR).toFloat()
                            ),
                            strokeWidth = if (isCardinal) 1.6.dp.toPx() else 1.dp.toPx()
                        )
                    }

                    // North half of needle (vivid red triangle)
                    val needleLength = size.minDimension * 0.30f
                    val needleHalfWidth = size.minDimension * 0.105f
                    val northPath = Path().apply {
                        moveTo(center.x, center.y - needleLength)
                        lineTo(center.x + needleHalfWidth, center.y)
                        lineTo(center.x - needleHalfWidth, center.y)
                        close()
                    }
                    drawPath(path = northPath, color = SpeedDangerRed)

                    // South half of needle (crisp silver/white triangle)
                    val southPath = Path().apply {
                        moveTo(center.x, center.y + needleLength)
                        lineTo(center.x + needleHalfWidth, center.y)
                        lineTo(center.x - needleHalfWidth, center.y)
                        close()
                    }
                    drawPath(path = southPath, color = Color(0xFFE2E8F0))

                    // Center pivot pin
                    drawCircle(
                        color = Color(0xFF0F172A),
                        radius = 2.6.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 1.3.dp.toPx(),
                        center = center
                    )
                }
            }

            // Tiny 'B' (Bắc) marker at the top-most edge when North-Up or mode dot when Heading-Up
            Text(
                text = stringResource(R.string.dir_short_n),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = SpeedDangerRed,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 1.dp)
            )
        }
    }
}

/**
 * Live 8-direction Vietnamese heading badge ("Hướng Nam • 182°" in normal mode,
 * condensed "N 182°" in PiP mode).
 */
@Composable
fun HeadingDirectionBadge(
    bearingDegrees: Float,
    isInPipMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardinal = CardinalDirection.fromBearing(bearingDegrees)
    val roundedDeg = CardinalDirection.roundedDegrees(bearingDegrees)
    val animatedArrowRotation = rememberShortestAngle(bearingDegrees)

    Surface(
        color = CockpitGlass,
        contentColor = Color.White,
        shape = RoundedCornerShape(if (isInPipMode) 12.dp else 16.dp),
        border = BorderStroke(1.dp, CockpitBorder),
        shadowElevation = 6.dp,
        modifier = modifier
            .clip(RoundedCornerShape(if (isInPipMode) 12.dp else 16.dp))
            .clickable(enabled = !isInPipMode, onClick = onClick)
            .testTag("heading_direction_badge")
    ) {
        if (isInPipMode) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier
                        .size(13.dp)
                        .rotate(animatedArrowRotation)
                )
                Text(
                    text = stringResource(
                        R.string.heading_badge_pip,
                        stringResource(cardinal.shortCodeRes),
                        roundedDeg
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1
                )
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(animatedArrowRotation)
                )
                Column {
                    Text(
                        text = stringResource(
                            R.string.heading_badge_full,
                            stringResource(cardinal.fullNameRes),
                            roundedDeg
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(cardinal.shortCodeRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
