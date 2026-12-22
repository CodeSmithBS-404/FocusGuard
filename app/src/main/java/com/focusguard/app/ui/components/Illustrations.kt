package com.focusguard.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OnboardingHeroIllustration(modifier: Modifier = Modifier.size(160.dp)) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val bg = MaterialTheme.colorScheme.surfaceContainerHigh
    val pulse by rememberInfiniteTransition(label = "hero_pulse").animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = size.minDimension * 0.44f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.25f), Color.Transparent),
                center = Offset(cx, cy),
                radius = baseR * 1.15f * pulse
            ),
            radius = baseR * 1.15f * pulse
        )
        drawCircle(
            color = primary.copy(alpha = 0.22f),
            radius = baseR * 0.92f,
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawCircle(
            color = secondary.copy(alpha = 0.25f),
            radius = baseR * 0.72f,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Geometric shield
        val sw = baseR * 0.85f
        val sh = baseR * 1.05f
        val shield = Path().apply {
            moveTo(cx, cy - sh * 0.56f)
            lineTo(cx + sw * 0.56f, cy - sh * 0.30f)
            lineTo(cx + sw * 0.56f, cy + sh * 0.08f)
            cubicTo(cx + sw * 0.52f, cy + sh * 0.38f, cx + sw * 0.24f, cy + sh * 0.52f, cx, cy + sh * 0.62f)
            cubicTo(cx - sw * 0.24f, cy + sh * 0.52f, cx - sw * 0.52f, cy + sh * 0.38f, cx - sw * 0.56f, cy + sh * 0.08f)
            lineTo(cx - sw * 0.56f, cy - sh * 0.30f)
            close()
        }
        drawPath(shield, color = bg)
        drawPath(shield, brush = Brush.verticalGradient(listOf(primary, secondary)), style = Stroke(width = 3.dp.toPx()))

        // Calm eye contour inside shield
        val eyeW = sw * 0.52f
        val eyePath = Path().apply {
            moveTo(cx - eyeW, cy)
            quadraticTo(cx, cy - eyeW * 0.55f, cx + eyeW, cy)
            quadraticTo(cx, cy + eyeW * 0.55f, cx - eyeW, cy)
        }
        drawPath(eyePath, color = primary, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color = primary, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
        drawCircle(color = secondary, radius = 2.5.dp.toPx(), center = Offset(cx, cy - sh * 0.28f))
    }
}

@Composable
fun EmptyNotesIllustration(modifier: Modifier = Modifier.size(130.dp)) {
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val outline = MaterialTheme.colorScheme.outline

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Back tilted card
        rotate(degrees = -7f, pivot = Offset(w * 0.45f, h * 0.5f)) {
            drawRoundRect(
                color = surface.copy(alpha = 0.65f),
                topLeft = Offset(w * 0.16f, h * 0.18f),
                size = Size(w * 0.56f, h * 0.66f),
                cornerRadius = CornerRadius(14.dp.toPx())
            )
            drawRoundRect(
                color = outline.copy(alpha = 0.4f),
                topLeft = Offset(w * 0.16f, h * 0.18f),
                size = Size(w * 0.56f, h * 0.66f),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        // Front note card
        drawRoundRect(
            color = surface,
            topLeft = Offset(w * 0.28f, h * 0.2f),
            size = Size(w * 0.56f, h * 0.66f),
            cornerRadius = CornerRadius(14.dp.toPx())
        )
        drawRoundRect(
            color = primary.copy(alpha = 0.55f),
            topLeft = Offset(w * 0.28f, h * 0.2f),
            size = Size(w * 0.56f, h * 0.66f),
            cornerRadius = CornerRadius(14.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Note lines
        val lx = w * 0.36f
        drawLine(primary, Offset(lx, h * 0.36f), Offset(w * 0.68f, h * 0.36f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawLine(outline, Offset(lx, h * 0.49f), Offset(w * 0.74f, h * 0.49f), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(outline.copy(alpha = 0.7f), Offset(lx, h * 0.60f), Offset(w * 0.64f, h * 0.60f), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(outline.copy(alpha = 0.5f), Offset(lx, h * 0.71f), Offset(w * 0.56f, h * 0.71f), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)

        // Pin glow dot
        drawCircle(primary.copy(alpha = 0.24f), radius = 11.dp.toPx(), center = Offset(w * 0.74f, h * 0.22f))
        drawCircle(primary, radius = 5.dp.toPx(), center = Offset(w * 0.74f, h * 0.22f))
    }
}

@Composable
fun EmptyTasksIllustration(modifier: Modifier = Modifier.size(130.dp)) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val rowY = listOf(h * 0.28f, h * 0.50f, h * 0.72f)
        val widths = listOf(0.52f, 0.42f, 0.34f)
        rowY.forEachIndexed { idx, y ->
            drawRoundRect(
                color = surface,
                topLeft = Offset(w * 0.14f, y - 10.dp.toPx()),
                size = Size(w * 0.72f, 20.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx())
            )
            drawCircle(
                color = if (idx == 0) primary else secondary.copy(alpha = 0.5f),
                radius = 5.5.dp.toPx(),
                center = Offset(w * 0.24f, y)
            )
            drawLine(
                color = if (idx == 0) primary.copy(alpha = 0.85f) else secondary.copy(alpha = 0.35f),
                start = Offset(w * 0.34f, y),
                end = Offset(w * (0.34f + widths[idx]), y),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun EyeRestIllustration(
    active: Boolean,
    sizeDp: Dp = 44.dp
) {
    val color = MaterialTheme.colorScheme.secondary
    val transition = rememberInfiniteTransition(label = "eye_rest")
    val scale by transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eye_scale"
    )
    val factor = if (active) scale else 0.9f

    Canvas(modifier = Modifier.size(sizeDp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.44f
        drawCircle(color.copy(alpha = 0.18f), radius = r * factor)
        drawCircle(color.copy(alpha = 0.45f), radius = r * 0.72f * factor, style = Stroke(width = 1.5.dp.toPx()))
        val eyeW = r * 0.72f
        val p = Path().apply {
            moveTo(cx - eyeW, cy)
            quadraticTo(cx, cy - eyeW * 0.58f, cx + eyeW, cy)
            quadraticTo(cx, cy + eyeW * 0.58f, cx - eyeW, cy)
        }
        drawPath(p, color = color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, radius = 3.2.dp.toPx(), center = Offset(cx, cy))
    }
}

@Composable
fun HeadphoneSafeMeter(
    volumePercent: Int,
    modifier: Modifier = Modifier
) {
    val safeColor = MaterialTheme.colorScheme.primary
    val cautionColor = MaterialTheme.colorScheme.tertiary
    val dangerColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Canvas(modifier = modifier.size(width = 180.dp, height = 104.dp)) {
        val stroke = 12.dp.toPx()
        val diameter = size.width - stroke * 2f
        val topLeft = Offset(stroke, stroke)
        val arcSize = Size(diameter, diameter)

        // Track
        drawArc(
            color = trackColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // Safe zone (0-60% -> 108 deg)
        drawArc(
            color = safeColor,
            startAngle = 180f,
            sweepAngle = 106f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Caution zone (61-79% -> 34 deg)
        drawArc(
            color = cautionColor,
            startAngle = 288f,
            sweepAngle = 32f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Danger zone (80-100% -> 36 deg)
        drawArc(
            color = dangerColor,
            startAngle = 322f,
            sweepAngle = 38f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )

        // Needle
        val pct = volumePercent.coerceIn(0, 100) / 100f
        val angleRad = PI * (1.0 - pct)
        val pivot = Offset(size.width / 2f, stroke + diameter / 2f)
        val needleLen = diameter * 0.40f
        val tip = Offset(
            pivot.x + (cos(angleRad) * needleLen).toFloat(),
            pivot.y - (sin(angleRad) * needleLen).toFloat()
        )
        val needleColor = when {
            volumePercent >= 80 -> dangerColor
            volumePercent >= 61 -> cautionColor
            else -> safeColor
        }
        drawLine(needleColor, pivot, tip, strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(needleColor, radius = 6.dp.toPx(), center = pivot)
    }
}

@Composable
fun ExtremeShieldIllustration(
    active: Boolean,
    modifier: Modifier = Modifier.size(44.dp)
) {
    val color = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val w = size.width * 0.72f
        val h = size.height * 0.80f
        val shield = Path().apply {
            moveTo(cx, cy - h * 0.48f)
            lineTo(cx + w * 0.48f, cy - h * 0.24f)
            lineTo(cx + w * 0.48f, cy + h * 0.08f)
            cubicTo(cx + w * 0.44f, cy + h * 0.34f, cx + w * 0.20f, cy + h * 0.46f, cx, cy + h * 0.54f)
            cubicTo(cx - w * 0.20f, cy + h * 0.46f, cx - w * 0.44f, cy + h * 0.34f, cx - w * 0.48f, cy + h * 0.08f)
            lineTo(cx - w * 0.48f, cy - h * 0.24f)
            close()
        }
        drawPath(shield, color = color.copy(alpha = 0.16f))
        drawPath(shield, color = color, style = Stroke(width = 2.2.dp.toPx()))
        // Lock body inside shield
        drawRoundRect(
            color = color,
            topLeft = Offset(cx - 5.dp.toPx(), cy - 1.dp.toPx()),
            size = Size(10.dp.toPx(), 8.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - 3.5.dp.toPx(), cy - 5.5.dp.toPx()),
            size = Size(7.dp.toPx(), 7.dp.toPx()),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
