package com.redmiwatch.navcopilot.hud.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.model.ManeuverType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom crisp Compose Canvas vector icons covering all 24 ManeuverType values.
 * Designed for high-contrast instant readability on motorcycle handlebars and AMOLED night screens.
 */
@Composable
fun ManeuverVectorIcon(
    maneuver: ManeuverType,
    tint: Color,
    modifier: Modifier = Modifier,
    secondaryTint: Color = tint.copy(alpha = 0.32f)
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = (minOf(w, h) * 0.13f).coerceAtLeast(3f)
        val mainStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val dimStroke = Stroke(width = strokeW * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (maneuver) {
            ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> {
                drawLine(tint, Offset(w * 0.50f, h * 0.84f), Offset(w * 0.50f, h * 0.24f), strokeW, StrokeCap.Round)
                drawArrowHead(tint, Offset(w * 0.50f, h * 0.14f), -90f, strokeW * 1.6f)
            }

            ManeuverType.TURN_RIGHT -> {
                val p = Path().apply {
                    moveTo(w * 0.32f, h * 0.84f)
                    lineTo(w * 0.32f, h * 0.44f)
                    quadraticTo(w * 0.32f, h * 0.30f, w * 0.46f, h * 0.30f)
                    lineTo(w * 0.74f, h * 0.30f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.86f, h * 0.30f), 0f, strokeW * 1.55f)
            }

            ManeuverType.TURN_LEFT -> {
                val p = Path().apply {
                    moveTo(w * 0.68f, h * 0.84f)
                    lineTo(w * 0.68f, h * 0.44f)
                    quadraticTo(w * 0.68f, h * 0.30f, w * 0.54f, h * 0.30f)
                    lineTo(w * 0.26f, h * 0.30f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.14f, h * 0.30f), 180f, strokeW * 1.55f)
            }

            ManeuverType.SLIGHT_RIGHT -> {
                val p = Path().apply {
                    moveTo(w * 0.34f, h * 0.84f)
                    lineTo(w * 0.34f, h * 0.56f)
                    lineTo(w * 0.68f, h * 0.24f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.78f, h * 0.15f), -45f, strokeW * 1.55f)
            }

            ManeuverType.SLIGHT_LEFT -> {
                val p = Path().apply {
                    moveTo(w * 0.66f, h * 0.84f)
                    lineTo(w * 0.66f, h * 0.56f)
                    lineTo(w * 0.32f, h * 0.24f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.22f, h * 0.15f), -135f, strokeW * 1.55f)
            }

            ManeuverType.SHARP_RIGHT -> {
                val p = Path().apply {
                    moveTo(w * 0.28f, h * 0.84f)
                    lineTo(w * 0.28f, h * 0.30f)
                    quadraticTo(w * 0.28f, h * 0.18f, w * 0.40f, h * 0.26f)
                    lineTo(w * 0.74f, h * 0.54f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.84f, h * 0.62f), 40f, strokeW * 1.55f)
            }

            ManeuverType.SHARP_LEFT -> {
                val p = Path().apply {
                    moveTo(w * 0.72f, h * 0.84f)
                    lineTo(w * 0.72f, h * 0.30f)
                    quadraticTo(w * 0.72f, h * 0.18f, w * 0.60f, h * 0.26f)
                    lineTo(w * 0.26f, h * 0.54f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.16f, h * 0.62f), 140f, strokeW * 1.55f)
            }

            ManeuverType.U_TURN_LEFT -> {
                val arcTop = h * 0.18f
                val arcW = w * 0.42f
                val arcH = h * 0.40f
                drawLine(tint, Offset(w * 0.71f, h * 0.84f), Offset(w * 0.71f, arcTop + arcH / 2f), strokeW, StrokeCap.Round)
                drawArc(
                    color = tint,
                    startAngle = 0f,
                    sweepAngle = -180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.29f, arcTop),
                    size = Size(arcW, arcH),
                    style = mainStroke
                )
                drawLine(tint, Offset(w * 0.29f, arcTop + arcH / 2f), Offset(w * 0.29f, h * 0.62f), strokeW, StrokeCap.Round)
                drawArrowHead(tint, Offset(w * 0.29f, h * 0.74f), 90f, strokeW * 1.55f)
            }

            ManeuverType.U_TURN_RIGHT -> {
                val arcTop = h * 0.18f
                val arcW = w * 0.42f
                val arcH = h * 0.40f
                drawLine(tint, Offset(w * 0.29f, h * 0.84f), Offset(w * 0.29f, arcTop + arcH / 2f), strokeW, StrokeCap.Round)
                drawArc(
                    color = tint,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.29f, arcTop),
                    size = Size(arcW, arcH),
                    style = mainStroke
                )
                drawLine(tint, Offset(w * 0.71f, arcTop + arcH / 2f), Offset(w * 0.71f, h * 0.62f), strokeW, StrokeCap.Round)
                drawArrowHead(tint, Offset(w * 0.71f, h * 0.74f), 90f, strokeW * 1.55f)
            }

            ManeuverType.ROUNDABOUT_EXIT_1,
            ManeuverType.ROUNDABOUT_EXIT_2,
            ManeuverType.ROUNDABOUT_EXIT_3,
            ManeuverType.ROUNDABOUT_EXIT_4,
            ManeuverType.ROUNDABOUT_EXIT_5,
            ManeuverType.ROUNDABOUT_GENERIC -> {
                val cx = w * 0.50f
                val cy = h * 0.50f
                val r = minOf(w, h) * 0.24f
                // Entry stem
                drawLine(secondaryTint, Offset(cx, h * 0.88f), Offset(cx, cy + r), strokeW * 0.8f, StrokeCap.Round)
                // Ring
                drawCircle(secondaryTint, radius = r, center = Offset(cx, cy), style = dimStroke)
                val exitAngleDeg = when (maneuver) {
                    ManeuverType.ROUNDABOUT_EXIT_1 -> 20f
                    ManeuverType.ROUNDABOUT_EXIT_2 -> -30f
                    ManeuverType.ROUNDABOUT_EXIT_3 -> -90f
                    ManeuverType.ROUNDABOUT_EXIT_4 -> -145f
                    ManeuverType.ROUNDABOUT_EXIT_5 -> 165f
                    ManeuverType.ROUNDABOUT_GENERIC -> -45f
                    else -> -90f
                }
                // Highlight CCW arc from bottom (90 deg) to exit angle
                var sweep = exitAngleDeg - 90f
                while (sweep > 0f) sweep -= 360f
                if (sweep < -330f) sweep += 360f
                drawArc(
                    color = tint,
                    startAngle = 90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = mainStroke
                )
                drawLine(tint, Offset(cx, h * 0.88f), Offset(cx, cy + r), strokeW, StrokeCap.Round)
                val rad = exitAngleDeg * PI / 180.0
                val start = Offset((cx + cos(rad) * r).toFloat(), (cy + sin(rad) * r).toFloat())
                val end = Offset((cx + cos(rad) * r * 1.55f).toFloat(), (cy + sin(rad) * r * 1.55f).toFloat())
                val tip = Offset((cx + cos(rad) * r * 1.90f).toFloat(), (cy + sin(rad) * r * 1.90f).toFloat())
                drawLine(tint, start, end, strokeW, StrokeCap.Round)
                drawArrowHead(tint, tip, exitAngleDeg, strokeW * 1.25f)
                // Crisp exit digit badge in center
                val exitNum = when (maneuver) {
                    ManeuverType.ROUNDABOUT_EXIT_1 -> "1"
                    ManeuverType.ROUNDABOUT_EXIT_2 -> "2"
                    ManeuverType.ROUNDABOUT_EXIT_3 -> "3"
                    ManeuverType.ROUNDABOUT_EXIT_4 -> "4"
                    ManeuverType.ROUNDABOUT_EXIT_5 -> "5"
                    else -> ""
                }
                if (exitNum.isNotEmpty()) {
                    drawCircle(tint.copy(alpha = 0.22f), radius = r * 0.72f, center = Offset(cx, cy))
                    val textSizeSp = ((r * 1.15f) / density).coerceIn(8f, 36f).sp
                    val measured = textMeasurer.measure(
                        text = exitNum,
                        style = TextStyle(color = tint, fontSize = textSizeSp, fontWeight = FontWeight.ExtraBold)
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(cx - measured.size.width / 2f, cy - measured.size.height / 2f)
                    )
                }
            }

            ManeuverType.FORK_RIGHT -> {
                drawLine(secondaryTint, Offset(w * 0.50f, h * 0.54f), Offset(w * 0.26f, h * 0.24f), strokeW * 0.72f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.50f, h * 0.86f)
                    lineTo(w * 0.50f, h * 0.52f)
                    lineTo(w * 0.72f, h * 0.25f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.80f, h * 0.16f), -50f, strokeW * 1.45f)
            }

            ManeuverType.FORK_LEFT -> {
                drawLine(secondaryTint, Offset(w * 0.50f, h * 0.54f), Offset(w * 0.74f, h * 0.24f), strokeW * 0.72f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.50f, h * 0.86f)
                    lineTo(w * 0.50f, h * 0.52f)
                    lineTo(w * 0.28f, h * 0.25f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.20f, h * 0.16f), -130f, strokeW * 1.45f)
            }

            ManeuverType.MERGE_RIGHT -> {
                drawLine(secondaryTint, Offset(w * 0.62f, h * 0.86f), Offset(w * 0.62f, h * 0.20f), strokeW * 0.72f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.26f, h * 0.84f)
                    lineTo(w * 0.62f, h * 0.44f)
                    lineTo(w * 0.62f, h * 0.24f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.62f, h * 0.14f), -90f, strokeW * 1.45f)
            }

            ManeuverType.MERGE_LEFT -> {
                drawLine(secondaryTint, Offset(w * 0.38f, h * 0.86f), Offset(w * 0.38f, h * 0.20f), strokeW * 0.72f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.74f, h * 0.84f)
                    lineTo(w * 0.38f, h * 0.44f)
                    lineTo(w * 0.38f, h * 0.24f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.38f, h * 0.14f), -90f, strokeW * 1.45f)
            }

            ManeuverType.RAMP_RIGHT -> {
                drawLine(secondaryTint, Offset(w * 0.34f, h * 0.86f), Offset(w * 0.34f, h * 0.16f), strokeW * 0.72f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.34f, h * 0.86f)
                    lineTo(w * 0.34f, h * 0.54f)
                    lineTo(w * 0.70f, h * 0.24f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.80f, h * 0.16f), -40f, strokeW * 1.45f)
            }

            ManeuverType.RAMP_LEFT -> {
                drawLine(secondaryTint, Offset(w * 0.66f, h * 0.86f), Offset(w * 0.66f, h * 0.16f), strokeW * 0.72f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.66f, h * 0.86f)
                    lineTo(w * 0.66f, h * 0.54f)
                    lineTo(w * 0.30f, h * 0.24f)
                }
                drawPath(p, tint, style = mainStroke)
                drawArrowHead(tint, Offset(w * 0.20f, h * 0.16f), -140f, strokeW * 1.45f)
            }

            ManeuverType.DESTINATION_ARRIVED -> {
                val poleX = w * 0.32f
                // Target ring at base
                drawCircle(secondaryTint, radius = w * 0.17f, center = Offset(poleX, h * 0.80f), style = Stroke(strokeW * 0.55f))
                drawCircle(tint, radius = w * 0.06f, center = Offset(poleX, h * 0.80f))
                // Flag pole
                drawLine(tint, Offset(poleX, h * 0.80f), Offset(poleX, h * 0.18f), strokeW * 0.85f, StrokeCap.Round)
                // Flag pennant with checkered accents
                val flagTop = h * 0.18f
                val flagW = w * 0.44f
                val flagH = h * 0.30f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(poleX + strokeW * 0.2f, flagTop),
                    size = Size(flagW, flagH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                val cw = flagW / 3f
                val ch = flagH / 2f
                drawRect(Color(0xFF0E1116), Offset(poleX + strokeW * 0.2f + cw, flagTop), Size(cw, ch))
                drawRect(Color(0xFF0E1116), Offset(poleX + strokeW * 0.2f, flagTop + ch), Size(cw, ch))
                drawRect(Color(0xFF0E1116), Offset(poleX + strokeW * 0.2f + cw * 2f, flagTop + ch), Size(cw, ch))
            }

            ManeuverType.REROUTING -> {
                val cx = w * 0.50f
                val cy = h * 0.50f
                val r = minOf(w, h) * 0.28f
                drawArc(tint, -40f, 130f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = mainStroke)
                drawArc(tint, 140f, 130f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = mainStroke)
                drawArrowHead(tint, Offset(cx + r * 0.78f, cy - r * 0.60f), -125f, strokeW * 1.15f)
                drawArrowHead(tint, Offset(cx - r * 0.78f, cy + r * 0.60f), 55f, strokeW * 1.15f)
            }
        }
    }
}

private fun DrawScope.drawArrowHead(color: Color, tip: Offset, angleDeg: Float, headLen: Float) {
    rotate(degrees = angleDeg, pivot = tip) {
        val path = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(tip.x - headLen * 1.25f, tip.y - headLen * 0.85f)
            lineTo(tip.x - headLen * 1.25f, tip.y + headLen * 0.85f)
            close()
        }
        drawPath(path, color = color)
    }
}
