package net.ramadas.caldash.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.data.WeatherCondition
import net.ramadas.caldash.ui.theme.Caldash
import kotlin.math.cos
import kotlin.math.sin

private val Sun = Color(0xFFF6B93B)
private val Moon = Color(0xFFC9D1E3)
private val CloudLight = Color(0xFFCBD5E1)
private val CloudDark = Color(0xFF94A3B8)
private val Rain = Color(0xFF4D96FF)
private val Snow = Color(0xFF9EC9F5)
private val Bolt = Color(0xFFF4A261)

/** Vector-drawn weather glyph; sun rays rotate gently when effects are enabled. */
@Composable
fun WeatherIcon(condition: WeatherCondition, modifier: Modifier = Modifier, size: Dp = 32.dp, isDay: Boolean = true) {
    val animate = Caldash.animate && size >= 40.dp
    val spin = if (animate) {
        rememberInfiniteTransition(label = "weather").animateFloat(
            0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart), label = "spin",
        ).value
    } else 0f
    Canvas(modifier.size(size)) {
        val w = this.size.width
        when (condition) {
            WeatherCondition.CLEAR -> if (isDay) sun(Offset(w / 2, w / 2), w * 0.2f, spin) else moon(Offset(w / 2, w / 2), w * 0.28f)
            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) sun(Offset(w * 0.36f, w * 0.36f), w * 0.15f, spin) else moon(Offset(w * 0.38f, w * 0.36f), w * 0.2f)
                cloud(Offset(w * 0.58f, w * 0.64f), w * 0.36f, CloudLight)
            }
            WeatherCondition.CLOUDY -> {
                cloud(Offset(w * 0.4f, w * 0.48f), w * 0.3f, CloudDark)
                cloud(Offset(w * 0.56f, w * 0.62f), w * 0.4f, CloudLight)
            }
            WeatherCondition.FOG -> {
                cloud(Offset(w * 0.5f, w * 0.45f), w * 0.4f, CloudLight)
                for (i in 0..2) {
                    val y = w * (0.68f + i * 0.1f)
                    drawLine(CloudDark, Offset(w * (0.18f + i * 0.05f), y), Offset(w * (0.82f - i * 0.05f), y), w * 0.05f, StrokeCap.Round)
                }
            }
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> {
                cloud(Offset(w * 0.5f, w * 0.42f), w * 0.42f, CloudDark)
                val drops = if (condition == WeatherCondition.RAIN) 3 else 2
                for (i in 0 until drops) {
                    val x = w * (0.32f + i * 0.36f / (drops - 1).coerceAtLeast(1))
                    drawLine(Rain, Offset(x, w * 0.68f), Offset(x - w * 0.06f, w * 0.86f), w * 0.06f, StrokeCap.Round)
                }
            }
            WeatherCondition.SNOW -> {
                cloud(Offset(w * 0.5f, w * 0.42f), w * 0.42f, CloudLight)
                for (i in 0..2) drawCircle(Snow, w * 0.05f, Offset(w * (0.3f + i * 0.2f), w * (0.75f + (i % 2) * 0.1f)))
            }
            WeatherCondition.THUNDER -> {
                cloud(Offset(w * 0.5f, w * 0.4f), w * 0.42f, CloudDark)
                val bolt = Path().apply {
                    moveTo(w * 0.52f, w * 0.56f); lineTo(w * 0.38f, w * 0.76f); lineTo(w * 0.5f, w * 0.76f)
                    lineTo(w * 0.44f, w * 0.94f); lineTo(w * 0.64f, w * 0.7f); lineTo(w * 0.52f, w * 0.7f); close()
                }
                drawPath(bolt, Bolt)
            }
        }
    }
}

private fun DrawScope.sun(c: Offset, r: Float, rotation: Float) {
    rotate(rotation, c) {
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val s = Offset(c.x + cos(a).toFloat() * r * 1.45f, c.y + sin(a).toFloat() * r * 1.45f)
            val e = Offset(c.x + cos(a).toFloat() * r * 1.95f, c.y + sin(a).toFloat() * r * 1.95f)
            drawLine(Sun, s, e, r * 0.32f, StrokeCap.Round)
        }
    }
    drawCircle(Sun, r, c)
}

private fun DrawScope.moon(c: Offset, r: Float) {
    val p = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(c, r))
    }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.45f, c.y - r * 0.35f), r * 0.85f)) }
    drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, p, cut), Moon)
}

private fun DrawScope.cloud(c: Offset, width: Float, color: Color) {
    val h = width * 0.42f
    drawRoundRect(color, Offset(c.x - width / 2, c.y - h * 0.1f), Size(width, h * 0.62f), androidx.compose.ui.geometry.CornerRadius(h * 0.31f))
    drawCircle(color, width * 0.22f, Offset(c.x - width * 0.16f, c.y))
    drawCircle(color, width * 0.28f, Offset(c.x + width * 0.08f, c.y - width * 0.06f))
}
