package net.ramadas.caldash.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/** Full-screen backdrop for the active style: solid, glass glow, or paper grain. */
@Composable
fun CaldashBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Caldash.colors
    Box(modifier.fillMaxSize().background(c.canvas)) {
        if (c.glow.isNotEmpty()) GlassGlow(c)
        if (c.paperGrain) PaperGrain(c.isDark)
        content()
    }
}

@Composable
private fun GlassGlow(c: CaldashColors) {
    // Large soft colour fields; blurred once by RenderEffect (API 31+), static afterwards.
    Canvas(Modifier.fillMaxSize().blur(90.dp)) {
        val w = size.width
        val h = size.height
        val spots = listOf(Offset(0.15f, 0.2f), Offset(0.85f, 0.15f), Offset(0.75f, 0.85f), Offset(0.2f, 0.9f))
        c.glow.forEachIndexed { i, color ->
            val p = spots[i % spots.size]
            drawCircle(color.copy(alpha = if (c.isDark) 0.75f else 0.85f), radius = maxOf(w, h) * 0.38f, center = Offset(p.x * w, p.y * h))
        }
    }
}

@Composable
private fun PaperGrain(dark: Boolean) {
    // A small random-noise tile repeated across the screen gives a printed-paper texture.
    val brush = remember(dark) {
        val size = 160
        val rnd = Random(7)
        val pixels = IntArray(size * size) {
            val a = rnd.nextInt(0, if (dark) 14 else 22)
            val v = if (dark) 255 else 0
            (a shl 24) or (v shl 16) or (v shl 8) or v
        }
        val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
    Box(Modifier.fillMaxSize().background(brush))
}
