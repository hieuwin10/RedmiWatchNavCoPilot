package com.redmiwatch.navcopilot.hud.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.redmiwatch.navcopilot.hud.model.HudThemeMode

/**
 * Lightweight pure Compose Canvas vector icon set for consistent rendering across
 * Xiaomi HyperOS, Samsung OneUI, and Pixel ROMs without adding external icon dependencies.
 */
@Composable
fun HudMapIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.1f).coerceAtLeast(1.6f)
        val p = Path().apply {
            moveTo(w * 0.12f, h * 0.28f); lineTo(w * 0.37f, h * 0.16f)
            lineTo(w * 0.63f, h * 0.28f); lineTo(w * 0.88f, h * 0.16f)
            lineTo(w * 0.88f, h * 0.72f); lineTo(w * 0.63f, h * 0.84f)
            lineTo(w * 0.37f, h * 0.72f); lineTo(w * 0.12f, h * 0.84f)
            close()
        }
        drawPath(p, tint, style = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.37f, h * 0.16f), Offset(w * 0.37f, h * 0.72f), s * 0.85f)
        drawLine(tint, Offset(w * 0.63f, h * 0.28f), Offset(w * 0.63f, h * 0.84f), s * 0.85f)
    }
}

@Composable
fun HudTurnIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.12f).coerceAtLeast(1.8f)
        val p = Path().apply {
            moveTo(w * 0.30f, h * 0.84f)
            lineTo(w * 0.30f, h * 0.38f)
            quadraticTo(w * 0.30f, h * 0.26f, w * 0.44f, h * 0.26f)
            lineTo(w * 0.76f, h * 0.26f)
        }
        drawPath(p, tint, style = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val head = Path().apply {
            moveTo(w * 0.62f, h * 0.12f); lineTo(w * 0.84f, h * 0.26f); lineTo(w * 0.62f, h * 0.40f)
        }
        drawPath(head, tint, style = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun HudListIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.11f).coerceAtLeast(1.8f)
        listOf(0.26f, 0.50f, 0.74f).forEach { fy ->
            drawCircle(tint, radius = s * 0.75f, center = Offset(w * 0.18f, h * fy))
            drawLine(tint, Offset(w * 0.34f, h * fy), Offset(w * 0.86f, h * fy), s, StrokeCap.Round)
        }
    }
}

@Composable
fun HudMicIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.1f).coerceAtLeast(1.6f)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.36f, h * 0.12f),
            size = Size(w * 0.28f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        drawArc(
            color = tint, startAngle = 0f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.30f), size = Size(w * 0.56f, h * 0.42f),
            style = Stroke(s, cap = StrokeCap.Round)
        )
        drawLine(tint, Offset(w * 0.50f, h * 0.72f), Offset(w * 0.50f, h * 0.88f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.34f, h * 0.88f), Offset(w * 0.66f, h * 0.88f), s, StrokeCap.Round)
    }
}

@Composable
fun HudWatchIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.095f).coerceAtLeast(1.5f)
        drawRoundRect(tint, Offset(w * 0.25f, h * 0.24f), Size(w * 0.48f, h * 0.52f), CornerRadius(w * 0.12f, w * 0.12f), Stroke(s))
        drawLine(tint, Offset(w * 0.36f, h * 0.10f), Offset(w * 0.62f, h * 0.10f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.90f), Offset(w * 0.62f, h * 0.90f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.77f, h * 0.42f), Offset(w * 0.77f, h * 0.58f), s * 1.15f, StrokeCap.Round)
        drawCircle(tint, radius = s * 0.65f, center = Offset(w * 0.49f, h * 0.50f))
    }
}

@Composable
fun HudRecenterIcon(tint: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val c = Offset(w / 2f, h / 2f)
        val r = minOf(w, h) * 0.28f
        val s = (minOf(w, h) * 0.095f).coerceAtLeast(1.6f)
        drawCircle(tint, radius = r, center = c, style = Stroke(s))
        drawCircle(tint, radius = r * 0.32f, center = c)
        drawLine(tint, Offset(c.x, h * 0.08f), Offset(c.x, c.y - r), s, StrokeCap.Round)
        drawLine(tint, Offset(c.x, c.y + r), Offset(c.x, h * 0.92f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.08f, c.y), Offset(c.x - r, c.y), s, StrokeCap.Round)
        drawLine(tint, Offset(c.x + r, c.y), Offset(w * 0.92f, c.y), s, StrokeCap.Round)
    }
}

@Composable
fun HudThemeIcon(mode: HudThemeMode, tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val c = Offset(w / 2f, h / 2f)
        val r = minOf(w, h) * 0.25f
        val s = (minOf(w, h) * 0.095f).coerceAtLeast(1.5f)
        when (mode) {
            HudThemeMode.DAY -> {
                drawCircle(tint, radius = r, center = c)
                for (i in 0 until 8) {
                    val ang = i * Math.PI / 4.0
                    val sx = c.x + (kotlin.math.cos(ang) * r * 1.45).toFloat()
                    val sy = c.y + (kotlin.math.sin(ang) * r * 1.45).toFloat()
                    val ex = c.x + (kotlin.math.cos(ang) * r * 1.85).toFloat()
                    val ey = c.y + (kotlin.math.sin(ang) * r * 1.85).toFloat()
                    drawLine(tint, Offset(sx, sy), Offset(ex, ey), s, StrokeCap.Round)
                }
            }
            HudThemeMode.NIGHT -> {
                val p = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(c.x - r * 1.25f, c.y - r * 1.25f, c.x + r * 1.25f, c.y + r * 1.25f))
                }
                drawPath(p, tint, style = Stroke(s))
                drawCircle(tint, radius = r * 0.65f, center = Offset(c.x - r * 0.25f, c.y + r * 0.10f))
            }
            HudThemeMode.AUTO -> {
                drawCircle(tint, radius = r * 1.2f, center = c, style = Stroke(s))
                drawArc(tint, startAngle = -90f, sweepAngle = 180f, useCenter = true,
                    topLeft = Offset(c.x - r * 1.2f, c.y - r * 1.2f), size = Size(r * 2.4f, r * 2.4f))
            }
        }
    }
}

@Composable
fun HudRotateIcon(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.105f).coerceAtLeast(1.6f)
        drawArc(tint, -40f, 260f, false, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.64f), style = Stroke(s, cap = StrokeCap.Round))
        val tip = Path().apply {
            moveTo(w * 0.66f, h * 0.12f); lineTo(w * 0.86f, h * 0.26f); lineTo(w * 0.68f, h * 0.36f)
        }
        drawPath(tip, tint, style = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun HudDoctorIcon(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.1f).coerceAtLeast(1.6f)
        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.10f); lineTo(w * 0.84f, h * 0.24f)
            lineTo(w * 0.80f, h * 0.58f); quadraticTo(w * 0.72f, h * 0.80f, w * 0.50f, h * 0.90f)
            quadraticTo(w * 0.28f, h * 0.80f, w * 0.20f, h * 0.58f); lineTo(w * 0.16f, h * 0.24f); close()
        }
        drawPath(shield, tint, style = Stroke(s, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.50f, h * 0.64f), s * 1.1f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.35f, h * 0.49f), Offset(w * 0.65f, h * 0.49f), s * 1.1f, StrokeCap.Round)
    }
}

@Composable
fun HudLabIcon(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.1f).coerceAtLeast(1.6f)
        val flask = Path().apply {
            moveTo(w * 0.38f, h * 0.14f); lineTo(w * 0.62f, h * 0.14f)
            moveTo(w * 0.42f, h * 0.14f); lineTo(w * 0.42f, h * 0.42f)
            lineTo(w * 0.18f, h * 0.80f); quadraticTo(w * 0.14f, h * 0.86f, w * 0.24f, h * 0.86f)
            lineTo(w * 0.76f, h * 0.86f); quadraticTo(w * 0.86f, h * 0.86f, w * 0.82f, h * 0.80f)
            lineTo(w * 0.58f, h * 0.42f); lineTo(w * 0.58f, h * 0.14f)
        }
        drawPath(flask, tint, style = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.30f, h * 0.66f), Offset(w * 0.70f, h * 0.66f), s, StrokeCap.Round)
    }
}

@Composable
fun HudMediaPrevIcon(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        drawRect(tint, Offset(w * 0.20f, h * 0.20f), Size(w * 0.13f, h * 0.60f))
        val tri = Path().apply {
            moveTo(w * 0.80f, h * 0.20f); lineTo(w * 0.36f, h * 0.50f); lineTo(w * 0.80f, h * 0.80f); close()
        }
        drawPath(tri, tint)
    }
}

@Composable
fun HudMediaNextIcon(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        drawRect(tint, Offset(w * 0.67f, h * 0.20f), Size(w * 0.13f, h * 0.60f))
        val tri = Path().apply {
            moveTo(w * 0.20f, h * 0.20f); lineTo(w * 0.64f, h * 0.50f); lineTo(w * 0.20f, h * 0.80f); close()
        }
        drawPath(tri, tint)
    }
}

@Composable
fun HudMediaPlayPauseIcon(isPlaying: Boolean, tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        if (isPlaying) {
            drawRoundRect(tint, Offset(w * 0.24f, h * 0.18f), Size(w * 0.18f, h * 0.64f), CornerRadius(3f, 3f))
            drawRoundRect(tint, Offset(w * 0.58f, h * 0.18f), Size(w * 0.18f, h * 0.64f), CornerRadius(3f, 3f))
        } else {
            val tri = Path().apply {
                moveTo(w * 0.26f, h * 0.16f); lineTo(w * 0.82f, h * 0.50f); lineTo(w * 0.26f, h * 0.84f); close()
            }
            drawPath(tri, tint)
        }
    }
}

@Composable
fun HudCloseIcon(tint: Color, modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier = modifier) {
        val s = (minOf(size.width, size.height) * 0.14f).coerceAtLeast(1.8f)
        val p = size.width * 0.22f
        drawLine(tint, Offset(p, p), Offset(size.width - p, size.height - p), s, StrokeCap.Round)
        drawLine(tint, Offset(size.width - p, p), Offset(p, size.height - p), s, StrokeCap.Round)
    }
}

@Composable
fun HudExpandIcon(tint: Color, modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.12f).coerceAtLeast(1.6f)
        drawLine(tint, Offset(w * 0.16f, h * 0.16f), Offset(w * 0.44f, h * 0.16f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.16f), Offset(w * 0.16f, h * 0.44f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.84f, h * 0.16f), Offset(w * 0.56f, h * 0.16f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.84f, h * 0.16f), Offset(w * 0.84f, h * 0.44f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.44f, h * 0.84f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.16f, h * 0.56f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.84f, h * 0.84f), Offset(w * 0.56f, h * 0.84f), s, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.84f, h * 0.84f), Offset(w * 0.84f, h * 0.56f), s, StrokeCap.Round)
    }
}

@Composable
fun HudFullscreenIcon(isFullscreen: Boolean, tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    if (!isFullscreen) {
        HudExpandIcon(tint = tint, modifier = modifier)
    } else {
        Canvas(modifier = modifier) {
            val w = size.width; val h = size.height
            val s = (minOf(w, h) * 0.12f).coerceAtLeast(1.6f)
            drawLine(tint, Offset(w * 0.40f, h * 0.40f), Offset(w * 0.14f, h * 0.40f), s, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.40f, h * 0.40f), Offset(w * 0.40f, h * 0.14f), s, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.60f, h * 0.40f), Offset(w * 0.86f, h * 0.40f), s, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.60f, h * 0.40f), Offset(w * 0.60f, h * 0.14f), s, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.40f, h * 0.60f), Offset(w * 0.14f, h * 0.60f), s, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.40f, h * 0.60f), Offset(w * 0.40f, h * 0.86f), s, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.60f, h * 0.60f), Offset(w * 0.86f, h * 0.60f), s, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.60f, h * 0.60f), Offset(w * 0.60f, h * 0.86f), s, StrokeCap.Round)
        }
    }
}

@Composable
fun HudSearchIcon(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.12f).coerceAtLeast(1.6f)
        drawCircle(tint, radius = w * 0.28f, center = Offset(w * 0.42f, h * 0.42f), style = Stroke(s))
        drawLine(tint, Offset(w * 0.63f, h * 0.63f), Offset(w * 0.86f, h * 0.86f), s * 1.15f, StrokeCap.Round)
    }
}

@Composable
fun HudSendWatchIcon(tint: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val s = (minOf(w, h) * 0.11f).coerceAtLeast(1.6f)
        val p = Path().apply {
            moveTo(w * 0.14f, h * 0.50f); lineTo(w * 0.86f, h * 0.18f)
            lineTo(w * 0.60f, h * 0.86f); lineTo(w * 0.46f, h * 0.56f); close()
        }
        drawPath(p, tint, style = Stroke(s, join = StrokeJoin.Round))
    }
}
