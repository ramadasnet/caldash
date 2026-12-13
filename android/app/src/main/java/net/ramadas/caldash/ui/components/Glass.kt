package net.ramadas.caldash.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.ContinuousRoundedCornerShape
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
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
    frosted: Boolean = false,
): Modifier = composed {
    val state = LocalGlassBackdrop.current
    if (state == null) {
        this.clip(shape).background(fallback)
    } else {
        val c = Caldash.colors
        val dark = c.isDark
        val animatePress = interactionSource != null && Caldash.animate
        val tint = when {
            panel -> c.card.copy(alpha = 0.72f)
            frosted -> c.card
            dark -> Color.White.copy(alpha = 0.08f)
            else -> Color.White.copy(alpha = 0.22f)
        }
        val fallbackTint = if (panel || frosted) tint else c.cardMuted
        val glassShape = if (shape === CircleShape) RoundedCornerShape(percent = 50) else shape
        val style = remember(glassShape, frosted, dark, animatePress, tint, fallbackTint, c.canvas) {
            GlassStyle.regular.then {
                when (glassShape) {
                    is ContinuousRoundedCornerShape -> shape(glassShape)
                    is RoundedCornerShape -> shape(glassShape)
                }
                backgroundColor(c.canvas)
                tint(tint)
                fallbackColor(fallbackTint)
                if (frosted) {
                    optics(GlassOptics(
                        refractionStrength = 0f,
                        blurRadius = OpticalSizeValue.Fixed(18.dp),
                        refractionDetailIntensity = 0f,
                    ))
                    edgeOutline(Color.Transparent, 0.dp)
                    edgeShadow(Color.Transparent)
                    rimHighlight(0f, 0.dp, 0f)
                    specularIntensity(0f)
                    ambientResponse(0f)
                    whitePoint(0f)
                    chromaMultiplier(1f)
                    contrast(0f)
                } else {
                    specularIntensity(if (dark) 0.62f else 0.74f)
                    edgeOutline(Color.Black.copy(alpha = if (dark) 0.35f else 0.16f), 0.7.dp)
                    rimHighlight(if (dark) 0.38f else 0.84f, 1.dp, sides = 0.12f)
                    chromaMultiplier(1f)
                    whitePoint(if (dark) -0.15f else 0.16f)
                }
                if (animatePress) {
                    pressed {
                        lightingIntensity(1f)
                    }
                }
            }
        }
        val glassInput = remember(input, state) { input ?: HazeInput.Backdrop(state) }
        if (frosted) {
            this.clip(shape).hazeGlass(input = glassInput, style = style)
                .border(1.dp, c.cardBorder ?: Color.Transparent, shape)
        } else {
            this.shadow(if (panel) 12.dp else 4.dp, shape, clip = false)
                .hazeGlass(input = glassInput, style = style, interactionSource = interactionSource)
                .clip(shape)
        }
    }
}
