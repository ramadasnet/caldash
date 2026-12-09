package net.ramadas.caldash.ui.theme

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import net.ramadas.caldash.ui.components.LocalGlassBackdrop
import kotlin.random.Random

/** Full-screen backdrop for the active style: solid, glass glow, or paper grain. */
@Composable
fun CaldashBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Caldash.colors
    val glass = c.glow.isNotEmpty()
    val hazeState = rememberHazeState()
    val haze = if (glass) hazeState else null
    val config = LocalConfiguration.current
    // Haze picks light or dark glass from the configuration's night mode; follow the app theme instead of the system.
    val contentConfig = remember(config, glass, c.isDark) {
        if (!glass) config
        else Configuration(config).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (c.isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(c.canvas)
                .then(if (haze != null) Modifier.hazeSource(haze, zIndex = 0f) else Modifier),
        ) {
            if (glass) GlassGlow(c)
        }
        if (c.paperGrain) PaperGrain(c.isDark)
        // Keep a single call site for content: switching styles must not dispose the UI below
        // (that reset state such as the settings scroll position when picking or leaving Glass).
        CompositionLocalProvider(LocalGlassBackdrop provides haze, LocalConfiguration provides contentConfig) { content() }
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
