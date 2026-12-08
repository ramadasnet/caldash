package net.ramadas.caldash.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import net.ramadas.caldash.ui.theme.Caldash

val LocalGlassBackdrop = staticCompositionLocalOf<HazeState?> { null }

/** A Liquid Glass control or panel when Glass is active; otherwise the theme's normal flat surface. */
fun Modifier.glassSurface(
    shape: Shape,
    fallback: Color,
    interactionSource: MutableInteractionSource? = null,
    panel: Boolean = false,
    input: HazeInput? = null,
): Modifier = composed {
    val state = LocalGlassBackdrop.current
    if (state == null) {
        this.clip(shape).background(fallback)
    } else {
        val dark = Caldash.colors.isDark
        val animatePress = interactionSource != null && Caldash.animate
        val panelColor = if (dark) Color(0xFF1C1C1E).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.55f)
        val glassShape = if (shape === CircleShape) RoundedCornerShape(percent = 50) else shape
        val style = remember(glassShape, panel, dark, animatePress, panelColor) {
            GlassStyle.regular.then {
                if (glassShape is RoundedCornerShape) shape(glassShape)
                if (panel) {
                    tint(panelColor)
                    backgroundColor(panelColor)
                }
                if (animatePress) {
                    pressed {
                        lightingIntensity(1f)
                    }
                }
            }
        }
        val glassInput = remember(input, state) { input ?: HazeInput.Backdrop(state) }
        this.clip(shape).hazeGlass(input = glassInput, style = style, interactionSource = interactionSource)
    }
}
