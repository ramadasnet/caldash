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

private data class WeatherPalette(val sun: Color, val moon: Color, val cloudLight: Color, val cloudDark: Color, val rain: Color, val snow: Color, val bolt: Color)

private val DarkPalette = WeatherPalette(
    Color(0xFFF6B93B), Color(0xFFC9D1E3), Color(0xFFCBD5E1), Color(0xFF94A3B8), Color(0xFF4D96FF), Color(0xFF9EC9F5), Color(0xFFF4A261),
)
/** Light themes use darker shades so the icons stay legible on white cards and the light Glass gradient. */
private val LightPalette = WeatherPalette(
    Color(0xFFE08A00), Color(0xFF6F7FA3), Color(0xFF7F8EA6), Color(0xFF5B6880), Color(0xFF2A72DB), Color(0xFF3D86D6), Color(0xFFE07A1F),
)

/** Vector-drawn weather glyph; sun rays rotate gently when effects are enabled. */
@Composable
fun WeatherIcon(condition: WeatherCondition, modifier: Modifier = Modifier, size: Dp = 32.dp, isDay: Boolean = true) {
    val p = if (Caldash.colors.isDark) DarkPalette else LightPalette
    val animate = Caldash.animate && size >= 40.dp
    val spin = if (animate) {
        rememberInfiniteTransition(label = "weather").animateFloat(
            0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart), label = "spin",
        ).value
    } else 0f
    Canvas(modifier.size(size)) {
        val w = this.size.width
        when (condition) {
            WeatherCondition.CLEAR -> if (isDay) sun(Offset(w / 2, w / 2), w * 0.2f, spin, p.sun) else moon(Offset(w / 2, w / 2), w * 0.28f, p.moon)
            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) sun(Offset(w * 0.36f, w * 0.36f), w * 0.15f, spin, p.sun) else moon(Offset(w * 0.38f, w * 0.36f), w * 0.2f, p.moon)
                cloud(Offset(w * 0.58f, w * 0.64f), w * 0.36f, p.cloudLight)
            }
            WeatherCondition.CLOUDY -> {
                cloud(Offset(w * 0.4f, w * 0.48f), w * 0.3f, p.cloudDark)
                cloud(Offset(w * 0.56f, w * 0.62f), w * 0.4f, p.cloudLight)
            }
            WeatherCondition.FOG -> {
                cloud(Offset(w * 0.5f, w * 0.45f), w * 0.4f, p.cloudLight)
                for (i in 0..2) {
                    val y = w * (0.68f + i * 0.1f)
                    drawLine(p.cloudDark, Offset(w * (0.18f + i * 0.05f), y), Offset(w * (0.82f - i * 0.05f), y), w * 0.05f, StrokeCap.Round)
                }
            }
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> {
                cloud(Offset(w * 0.5f, w * 0.42f), w * 0.42f, p.cloudDark)
                val drops = if (condition == WeatherCondition.RAIN) 3 else 2
                for (i in 0 until drops) {
                    val x = w * (0.32f + i * 0.36f / (drops - 1).coerceAtLeast(1))
                    drawLine(p.rain, Offset(x, w * 0.68f), Offset(x - w * 0.06f, w * 0.86f), w * 0.06f, StrokeCap.Round)
                }
            }
            WeatherCondition.SNOW -> {
                cloud(Offset(w * 0.5f, w * 0.42f), w * 0.42f, p.cloudLight)
                for (i in 0..2) drawCircle(p.snow, w * 0.05f, Offset(w * (0.3f + i * 0.2f), w * (0.75f + (i % 2) * 0.1f)))
            }
            WeatherCondition.THUNDER -> {
                cloud(Offset(w * 0.5f, w * 0.4f), w * 0.42f, p.cloudDark)
                val bolt = Path().apply {
                    moveTo(w * 0.52f, w * 0.56f); lineTo(w * 0.38f, w * 0.76f); lineTo(w * 0.5f, w * 0.76f)
                    lineTo(w * 0.44f, w * 0.94f); lineTo(w * 0.64f, w * 0.7f); lineTo(w * 0.52f, w * 0.7f); close()
                }
                drawPath(bolt, p.bolt)
            }
        }
    }
}

private fun DrawScope.sun(c: Offset, r: Float, rotation: Float, color: Color) {
    rotate(rotation, c) {
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val s = Offset(c.x + cos(a).toFloat() * r * 1.45f, c.y + sin(a).toFloat() * r * 1.45f)
            val e = Offset(c.x + cos(a).toFloat() * r * 1.95f, c.y + sin(a).toFloat() * r * 1.95f)
            drawLine(color, s, e, r * 0.32f, StrokeCap.Round)
        }
    }
    drawCircle(color, r, c)
}

private fun DrawScope.moon(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(c, r))
    }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.45f, c.y - r * 0.35f), r * 0.85f)) }
    drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, p, cut), color)
}

private fun DrawScope.cloud(c: Offset, width: Float, color: Color) {
    val h = width * 0.42f
    drawRoundRect(color, Offset(c.x - width / 2, c.y - h * 0.1f), Size(width, h * 0.62f), androidx.compose.ui.geometry.CornerRadius(h * 0.31f))
    drawCircle(color, width * 0.22f, Offset(c.x - width * 0.16f, c.y))
    drawCircle(color, width * 0.28f, Offset(c.x + width * 0.08f, c.y - width * 0.06f))
}
