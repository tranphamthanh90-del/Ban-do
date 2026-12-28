package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AlertFilterGroup
import com.example.model.AlertType
import com.example.ui.theme.AlertCameraRed
import com.example.ui.theme.AlertNoStopAmber
import com.example.ui.theme.AlertSpeedAzure
import com.example.ui.theme.SpeedDangerRed
import kotlin.math.min

private const val RED_HEX = "#D32F2F"
private const val YELLOW_HEX = "#FFD600"
private const val BLUE_HEX = "#1565C0"
private const val DARK_HEX = "#111827"
private const val GREEN_HEX = "#00C853"

fun alertGroupColor(group: AlertFilterGroup): Color = when (group) {
    AlertFilterGroup.CAMERA -> SpeedDangerRed
    AlertFilterGroup.TRAFFIC_LIGHT -> AlertNoStopAmber
    AlertFilterGroup.SPEED_RESIDENTIAL -> AlertSpeedAzure
    AlertFilterGroup.PROHIBITION -> AlertCameraRed
    AlertFilterGroup.HAZARD_INFRA -> Color(0xFFFFB300)
}

fun alertTypeColor(type: AlertType): Color = alertGroupColor(type.group)

@Composable
fun QcvnSignBadge(
    type: AlertType,
    speedLimitKmh: Int = 50,
    size: Dp = 40.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val sizePx = remember(size, density) {
        with(density) { size.roundToPx().coerceAtLeast(32) }
    }
    val imageBitmap = remember(type, speedLimitKmh, sizePx) {
        QcvnSignRenderer.createSignBitmap(type, speedLimitKmh, sizePx).asImageBitmap()
    }
    Image(
        bitmap = imageBitmap,
        contentDescription = contentDescription,
        modifier = modifier.size(size)
    )
}

object QcvnSignRenderer {

    private val redColor = AndroidColor.parseColor(RED_HEX)
    private val yellowColor = AndroidColor.parseColor(YELLOW_HEX)
    private val blueColor = AndroidColor.parseColor(BLUE_HEX)
    private val darkColor = AndroidColor.parseColor(DARK_HEX)
    private val greenColor = AndroidColor.parseColor(GREEN_HEX)

    fun createSignBitmap(type: AlertType, speedLimitKmh: Int, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawSign(canvas, sizePx / 2f, sizePx / 2f, sizePx * 0.46f, type, speedLimitKmh)
        return bitmap
    }

    fun createMapPinDrawable(
        context: Context,
        type: AlertType,
        speedLimitKmh: Int,
        highlighted: Boolean,
        sizeScale: Float = 1.0f
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val scale = (if (highlighted) 1.15f else 1.0f) * sizeScale.coerceIn(0.75f, 1.4f)
        val width = (42 * density * scale).toInt().coerceAtLeast(32)
        val height = (50 * density * scale).toInt().coerceAtLeast(38)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = width / 2f
        val signRadius = 17f * density * scale
        val cy = signRadius + 3f * density

        // Subtle pointer stem
        val pointer = Path().apply {
            moveTo(cx - 5.5f * density * scale, cy + signRadius * 0.72f)
            lineTo(cx + 5.5f * density * scale, cy + signRadius * 0.72f)
            lineTo(cx, height - 2f * density)
            close()
        }
        val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (highlighted) AndroidColor.parseColor("#00E5FF") else AndroidColor.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawPath(pointer, stemPaint)

        // Outer glow ring when on active route corridor
        if (highlighted) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#00E5FF")
                style = Paint.Style.STROKE
                strokeWidth = 2.8f * density
            }
            canvas.drawCircle(cx, cy, signRadius + 1.8f * density, glowPaint)
        }

        drawSign(canvas, cx, cy, signRadius, type, speedLimitKmh)
        return BitmapDrawable(context.resources, bitmap)
    }

    fun drawSign(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        type: AlertType,
        speedLimitKmh: Int
    ) {
        when (type) {
            // === 1. CAMERA & PHẠT NGUỘI ===
            AlertType.SPEED_CAMERA -> {
                drawWarningTriangle(canvas, cx, cy, r)
                drawCameraGlyph(canvas, cx, cy + r * 0.16f, r * 0.42f, darkColor)
            }
            AlertType.RED_LIGHT_CAMERA -> {
                drawWarningTriangle(canvas, cx, cy, r)
                drawTrafficLightGlyph(canvas, cx - r * 0.08f, cy + r * 0.12f, r * 0.46f)
                // Red recording indicator dot
                val recPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = redColor }
                canvas.drawCircle(cx + r * 0.34f, cy - r * 0.02f, r * 0.14f, recPaint)
            }
            AlertType.LANE_CAMERA -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = blueColor, borderColor = redColor)
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.WHITE
                    strokeWidth = r * 0.12f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(cx - r * 0.32f, cy - r * 0.42f, cx - r * 0.32f, cy + r * 0.42f, linePaint)
                canvas.drawLine(cx + r * 0.32f, cy - r * 0.42f, cx + r * 0.32f, cy + r * 0.42f, linePaint)
                drawCameraGlyph(canvas, cx, cy, r * 0.34f, AndroidColor.WHITE)
            }
            AlertType.NO_STOP_CAMERA -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = blueColor, borderColor = redColor)
                drawRedCross(canvas, cx, cy, r * 0.72f, r * 0.16f)
                // Small white-rimmed camera badge at bottom-right
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
                canvas.drawCircle(cx + r * 0.48f, cy + r * 0.48f, r * 0.32f, badgeBg)
                drawCameraGlyph(canvas, cx + r * 0.48f, cy + r * 0.48f, r * 0.24f, darkColor)
            }
            AlertType.MOBILE_RADAR -> {
                drawWarningTriangle(canvas, cx, cy, r)
                val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    style = Paint.Style.STROKE
                    strokeWidth = r * 0.10f
                    strokeCap = Paint.Cap.ROUND
                }
                val rc = cy + r * 0.28f
                canvas.drawArc(RectF(cx - r * 0.24f, rc - r * 0.24f, cx + r * 0.24f, rc + r * 0.24f), -145f, 110f, false, arcPaint)
                canvas.drawArc(RectF(cx - r * 0.42f, rc - r * 0.42f, cx + r * 0.42f, rc + r * 0.42f), -145f, 110f, false, arcPaint)
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = redColor }
                canvas.drawCircle(cx, rc + r * 0.04f, r * 0.11f, dot)
            }

            // === 2. TỐC ĐỘ & KHU DÂN CƯ ===
            AlertType.SPEED_ZONE -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                val label = speedLimitKmh.toString()
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = if (label.length >= 3) r * 0.72f else r * 0.92f
                }
                val offset = (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(label, cx, cy - offset, textPaint)
            }
            AlertType.END_RESTRICTIONS -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = darkColor, borderFraction = 0.08f)
                val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.parseColor("#475569")
                    strokeWidth = r * 0.12f
                }
                for (delta in listOf(-0.22f, 0f, 0.22f)) {
                    canvas.drawLine(
                        cx - r * 0.48f + r * delta,
                        cy + r * 0.48f + r * delta,
                        cx + r * 0.48f + r * delta,
                        cy - r * 0.48f + r * delta,
                        stripePaint
                    )
                }
            }
            AlertType.RESIDENTIAL_ENTER -> {
                drawBlueRectSign(canvas, cx, cy, r)
                drawCitySkyline(canvas, cx, cy, r * 0.62f, AndroidColor.WHITE)
            }
            AlertType.RESIDENTIAL_EXIT -> {
                drawBlueRectSign(canvas, cx, cy, r)
                drawCitySkyline(canvas, cx, cy, r * 0.62f, AndroidColor.WHITE)
                drawRedSlash(canvas, cx, cy, r * 0.76f, r * 0.16f)
            }

            // === 3. BIỂN CẤM & HIỆU LỆNH ===
            AlertType.NO_STOPPING -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = blueColor, borderColor = redColor)
                drawRedCross(canvas, cx, cy, r * 0.74f, r * 0.18f)
            }
            AlertType.NO_PARKING -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = blueColor, borderColor = redColor)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.18f)
            }
            AlertType.NO_OVERTAKING -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                val leftCar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = redColor }
                val rightCar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
                canvas.drawRoundRect(RectF(cx - r * 0.52f, cy - r * 0.20f, cx - r * 0.08f, cy + r * 0.26f), r * 0.1f, r * 0.1f, leftCar)
                canvas.drawRoundRect(RectF(cx + r * 0.08f, cy - r * 0.20f, cx + r * 0.52f, cy + r * 0.26f), r * 0.1f, r * 0.1f, rightCar)
            }
            AlertType.NO_LEFT_TURN -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                drawTurnArrow(canvas, cx, cy, r * 0.48f, turnLeft = true)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.15f)
            }
            AlertType.NO_RIGHT_TURN -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                drawTurnArrow(canvas, cx, cy, r * 0.48f, turnLeft = false)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.15f)
            }
            AlertType.NO_UTURN -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    style = Paint.Style.STROKE
                    strokeWidth = r * 0.15f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawArc(RectF(cx - r * 0.28f, cy - r * 0.36f, cx + r * 0.28f, cy + r * 0.10f), 180f, 180f, false, arrowPaint)
                canvas.drawLine(cx + r * 0.28f, cy - r * 0.12f, cx + r * 0.28f, cy + r * 0.36f, arrowPaint)
                canvas.drawLine(cx - r * 0.28f, cy - r * 0.12f, cx - r * 0.28f, cy + r * 0.18f, arrowPaint)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.15f)
            }
            AlertType.NO_ENTRY -> {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = redColor }
                canvas.drawCircle(cx, cy, r, fill)
                val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
                canvas.drawRoundRect(
                    RectF(cx - r * 0.66f, cy - r * 0.16f, cx + r * 0.66f, cy + r * 0.16f),
                    r * 0.06f,
                    r * 0.06f,
                    bar
                )
            }
            AlertType.NO_VEHICLE_BY_HOUR -> {
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                val carPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
                canvas.drawRoundRect(RectF(cx - r * 0.42f, cy - r * 0.16f, cx + r * 0.42f, cy + r * 0.24f), r * 0.12f, r * 0.12f, carPaint)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.15f)
            }
            AlertType.ROAD_PROHIBITED -> {
                // P.101: White circle with bold red rim (Đường cấm)
                drawProhibitionCircle(
                    canvas,
                    cx,
                    cy,
                    r,
                    fillColor = AndroidColor.WHITE,
                    borderColor = redColor,
                    borderFraction = 0.24f
                )
            }
            AlertType.NO_CAR -> {
                // P.103a: Red-rimmed circle, car front silhouette + red diagonal slash
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                val carPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
                canvas.drawRoundRect(
                    RectF(cx - r * 0.34f, cy - r * 0.34f, cx + r * 0.34f, cy - r * 0.04f),
                    r * 0.12f,
                    r * 0.12f,
                    carPaint
                )
                canvas.drawRoundRect(
                    RectF(cx - r * 0.48f, cy - r * 0.12f, cx + r * 0.48f, cy + r * 0.24f),
                    r * 0.10f,
                    r * 0.10f,
                    carPaint
                )
                // Wheels
                canvas.drawRoundRect(
                    RectF(cx - r * 0.42f, cy + r * 0.18f, cx - r * 0.20f, cy + r * 0.38f),
                    r * 0.05f,
                    r * 0.05f,
                    carPaint
                )
                canvas.drawRoundRect(
                    RectF(cx + r * 0.20f, cy + r * 0.18f, cx + r * 0.42f, cy + r * 0.38f),
                    r * 0.05f,
                    r * 0.05f,
                    carPaint
                )
                // Headlights
                val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
                canvas.drawCircle(cx - r * 0.30f, cy + r * 0.06f, r * 0.07f, lightPaint)
                canvas.drawCircle(cx + r * 0.30f, cy + r * 0.06f, r * 0.07f, lightPaint)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.15f)
            }
            AlertType.NO_MOTORBIKE -> {
                // P.104: Red-rimmed circle, motorbike silhouette + red diagonal slash
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    style = Paint.Style.STROKE
                    strokeWidth = r * 0.11f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
                // Front & rear wheels
                canvas.drawCircle(cx - r * 0.32f, cy + r * 0.22f, r * 0.16f, strokePaint)
                canvas.drawCircle(cx + r * 0.32f, cy + r * 0.22f, r * 0.16f, strokePaint)
                // Frame & handlebar
                val frame = Path().apply {
                    moveTo(cx - r * 0.30f, cy + r * 0.18f)
                    lineTo(cx - r * 0.04f, cy - r * 0.02f)
                    lineTo(cx + r * 0.26f, cy - r * 0.02f)
                    lineTo(cx + r * 0.32f, cy + r * 0.18f)
                    moveTo(cx + r * 0.18f, cy - r * 0.02f)
                    lineTo(cx + r * 0.12f, cy - r * 0.26f)
                    lineTo(cx + r * 0.28f, cy - r * 0.28f)
                }
                canvas.drawPath(frame, strokePaint)
                // Rider head & torso
                canvas.drawCircle(cx - r * 0.06f, cy - r * 0.32f, r * 0.10f, fillPaint)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.15f)
            }
            AlertType.NO_TRUCK -> {
                // P.106a: Red-rimmed circle, cargo truck silhouette + red diagonal slash
                drawProhibitionCircle(canvas, cx, cy, r, fillColor = AndroidColor.WHITE, borderColor = redColor)
                val truckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
                // Cargo box
                canvas.drawRoundRect(
                    RectF(cx - r * 0.50f, cy - r * 0.28f, cx + r * 0.12f, cy + r * 0.18f),
                    r * 0.06f,
                    r * 0.06f,
                    truckPaint
                )
                // Cab
                canvas.drawRoundRect(
                    RectF(cx + r * 0.16f, cy - r * 0.12f, cx + r * 0.48f, cy + r * 0.18f),
                    r * 0.06f,
                    r * 0.06f,
                    truckPaint
                )
                // Wheels
                canvas.drawCircle(cx - r * 0.28f, cy + r * 0.26f, r * 0.11f, truckPaint)
                canvas.drawCircle(cx + r * 0.30f, cy + r * 0.26f, r * 0.11f, truckPaint)
                drawRedSlash(canvas, cx, cy, r * 0.74f, r * 0.15f)
            }
            AlertType.ONE_WAY_ROAD -> {
                // I.407a: Official blue square sign with bold white upward arrow (Đường một chiều)
                val rect = RectF(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f)
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blueColor }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = r * 0.10f
                }
                canvas.drawRoundRect(rect, r * 0.20f, r * 0.20f, fill)
                canvas.drawRoundRect(rect, r * 0.20f, r * 0.20f, border)

                val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.WHITE
                    style = Paint.Style.FILL
                }
                val arrowPath = Path().apply {
                    moveTo(cx, cy - r * 0.58f)
                    lineTo(cx + r * 0.38f, cy - r * 0.10f)
                    lineTo(cx + r * 0.16f, cy - r * 0.10f)
                    lineTo(cx + r * 0.16f, cy + r * 0.56f)
                    lineTo(cx - r * 0.16f, cy + r * 0.56f)
                    lineTo(cx - r * 0.16f, cy - r * 0.10f)
                    lineTo(cx - r * 0.38f, cy - r * 0.10f)
                    close()
                }
                canvas.drawPath(arrowPath, arrowPaint)
            }
            AlertType.TWO_WAY_ROAD -> {
                // W.204: Official yellow warning triangle with opposite up/down black arrows (Đường hai chiều)
                drawWarningTriangle(canvas, cx, cy, r)
                val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    style = Paint.Style.FILL
                }
                // Left downward arrow
                val leftArrow = Path().apply {
                    val lx = cx - r * 0.18f
                    moveTo(lx, cy + r * 0.50f)
                    lineTo(lx - r * 0.16f, cy + r * 0.26f)
                    lineTo(lx - r * 0.06f, cy + r * 0.26f)
                    lineTo(lx - r * 0.06f, cy - r * 0.12f)
                    lineTo(lx + r * 0.06f, cy - r * 0.12f)
                    lineTo(lx + r * 0.06f, cy + r * 0.26f)
                    lineTo(lx + r * 0.16f, cy + r * 0.26f)
                    close()
                }
                // Right upward arrow
                val rightArrow = Path().apply {
                    val rx = cx + r * 0.18f
                    moveTo(rx, cy - r * 0.24f)
                    lineTo(rx - r * 0.16f, cy + r * 0.00f)
                    lineTo(rx - r * 0.06f, cy + r * 0.00f)
                    lineTo(rx - r * 0.06f, cy + r * 0.42f)
                    lineTo(rx + r * 0.06f, cy + r * 0.42f)
                    lineTo(rx + r * 0.06f, cy + r * 0.00f)
                    lineTo(rx + r * 0.16f, cy + r * 0.00f)
                    close()
                }
                canvas.drawPath(leftArrow, arrowPaint)
                canvas.drawPath(rightArrow, arrowPaint)
            }

            // === 4. ĐÈN ĐỎ, NGUY HIỂM & HẠ TẦNG ===
            AlertType.TRAFFIC_LIGHT -> {
                drawWarningTriangle(canvas, cx, cy, r)
                drawTrafficLightGlyph(canvas, cx, cy + r * 0.14f, r * 0.48f)
            }
            AlertType.DANGEROUS_INTERSECTION -> {
                drawWarningTriangle(canvas, cx, cy, r)
                val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    strokeWidth = r * 0.16f
                    strokeCap = Paint.Cap.ROUND
                }
                val iy = cy + r * 0.16f
                canvas.drawLine(cx, iy - r * 0.34f, cx, iy + r * 0.34f, crossPaint)
                canvas.drawLine(cx - r * 0.34f, iy, cx + r * 0.34f, iy, crossPaint)
            }
            AlertType.SHARP_CURVE -> {
                drawWarningTriangle(canvas, cx, cy, r)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    style = Paint.Style.STROKE
                    strokeWidth = r * 0.15f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val path = Path().apply {
                    moveTo(cx - r * 0.22f, cy + r * 0.42f)
                    lineTo(cx - r * 0.22f, cy + r * 0.08f)
                    lineTo(cx + r * 0.20f, cy - r * 0.10f)
                }
                canvas.drawPath(path, p)
            }
            AlertType.SCHOOL_ZONE -> {
                drawWarningTriangle(canvas, cx, cy, r)
                val kidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
                canvas.drawCircle(cx - r * 0.14f, cy - r * 0.02f, r * 0.10f, kidPaint)
                canvas.drawRoundRect(RectF(cx - r * 0.24f, cy + r * 0.10f, cx - r * 0.04f, cy + r * 0.42f), r * 0.06f, r * 0.06f, kidPaint)
                canvas.drawCircle(cx + r * 0.16f, cy + r * 0.05f, r * 0.08f, kidPaint)
                canvas.drawRoundRect(RectF(cx + r * 0.08f, cy + r * 0.15f, cx + r * 0.24f, cy + r * 0.42f), r * 0.06f, r * 0.06f, kidPaint)
            }
            AlertType.TOLL_BOT -> {
                drawBlueRectSign(canvas, cx, cy, r)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.WHITE
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = r * 0.56f
                }
                val offset = (tp.descent() + tp.ascent()) / 2f
                canvas.drawText("BOT", cx, cy - offset, tp)
            }
            AlertType.TUNNEL_OVERPASS -> {
                drawBlueRectSign(canvas, cx, cy, r)
                val archPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = r * 0.16f
                }
                canvas.drawArc(RectF(cx - r * 0.48f, cy - r * 0.36f, cx + r * 0.48f, cy + r * 0.56f), 180f, 180f, false, archPaint)
                val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = yellowColor
                    strokeWidth = r * 0.12f
                }
                canvas.drawLine(cx - r * 0.54f, cy + r * 0.32f, cx + r * 0.54f, cy + r * 0.32f, roadPaint)
            }
            AlertType.CONGESTION_FLOOD -> {
                drawWarningTriangle(canvas, cx, cy, r)
                val bangPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkColor
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = r * 0.96f
                }
                val offset = (bangPaint.descent() + bangPaint.ascent()) / 2f
                canvas.drawText("!", cx, cy + r * 0.18f - offset, bangPaint)
            }
        }
    }

    private fun drawProhibitionCircle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        fillColor: Int,
        borderColor: Int,
        borderFraction: Float = 0.18f
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        val strokeW = r * borderFraction
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawCircle(cx, cy, r - strokeW / 2f, fillPaint)
        canvas.drawCircle(cx, cy, r - strokeW / 2f, borderPaint)
    }

    private fun drawWarningTriangle(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val topY = cy - r * 0.90f
        val botY = cy + r * 0.78f
        val halfW = r * 0.94f
        val path = Path().apply {
            moveTo(cx, topY)
            lineTo(cx + halfW, botY)
            lineTo(cx - halfW, botY)
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = yellowColor
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = redColor
            style = Paint.Style.STROKE
            strokeWidth = r * 0.18f
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
    }

    private fun drawBlueRectSign(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val rect = RectF(cx - r * 0.90f, cy - r * 0.72f, cx + r * 0.90f, cy + r * 0.72f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blueColor }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = r * 0.10f
        }
        canvas.drawRoundRect(rect, r * 0.22f, r * 0.22f, fill)
        canvas.drawRoundRect(rect, r * 0.22f, r * 0.22f, border)
    }

    private fun drawCameraGlyph(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val body = RectF(cx - size, cy - size * 0.58f, cx + size, cy + size * 0.64f)
        canvas.drawRoundRect(body, size * 0.22f, size * 0.22f, paint)
        canvas.drawRect(cx - size * 0.45f, cy - size * 0.85f, cx + size * 0.25f, cy - size * 0.55f, paint)
        val lens = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = if (color == AndroidColor.WHITE) blueColor else yellowColor
        }
        canvas.drawCircle(cx, cy + size * 0.04f, size * 0.34f, lens)
    }

    private fun drawTrafficLightGlyph(canvas: Canvas, cx: Float, cy: Float, h: Float) {
        val halfW = h * 0.34f
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
        canvas.drawRoundRect(RectF(cx - halfW, cy - h, cx + halfW, cy + h), halfW * 0.4f, halfW * 0.4f, boxPaint)
        val dotR = min(halfW * 0.56f, h * 0.24f)
        val pRed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = redColor }
        val pYel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = yellowColor }
        val pGrn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = greenColor }
        canvas.drawCircle(cx, cy - h * 0.56f, dotR, pRed)
        canvas.drawCircle(cx, cy, dotR, pYel)
        canvas.drawCircle(cx, cy + h * 0.56f, dotR, pGrn)
    }

    private fun drawCitySkyline(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val base = cy + s * 0.58f
        canvas.drawRect(cx - s * 0.92f, base - s * 0.72f, cx - s * 0.44f, base, p)
        canvas.drawRect(cx - s * 0.34f, base - s * 1.05f, cx + s * 0.22f, base, p)
        canvas.drawRect(cx + s * 0.32f, base - s * 0.60f, cx + s * 0.88f, base, p)
    }

    private fun drawTurnArrow(canvas: Canvas, cx: Float, cy: Float, s: Float, turnLeft: Boolean) {
        val dir = if (turnLeft) -1f else 1f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkColor
            style = Paint.Style.STROKE
            strokeWidth = s * 0.28f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(cx - dir * s * 0.20f, cy + s * 0.72f)
            lineTo(cx - dir * s * 0.20f, cy - s * 0.16f)
            lineTo(cx + dir * s * 0.62f, cy - s * 0.16f)
        }
        canvas.drawPath(path, p)
    }

    private fun drawRedSlash(canvas: Canvas, cx: Float, cy: Float, span: Float, width: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = redColor
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - span * 0.72f, cy - span * 0.72f, cx + span * 0.72f, cy + span * 0.72f, p)
    }

    private fun drawRedCross(canvas: Canvas, cx: Float, cy: Float, span: Float, width: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = redColor
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - span * 0.7f, cy - span * 0.7f, cx + span * 0.7f, cy + span * 0.7f, p)
        canvas.drawLine(cx + span * 0.7f, cy - span * 0.7f, cx - span * 0.7f, cy + span * 0.7f, p)
    }
}
