package net.ramadas.caldash.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.ramadas.caldash.R
import net.ramadas.caldash.data.settings.ThemeMode
import net.ramadas.caldash.data.settings.ThemeStyle

/** How event chips are painted. */
enum class ChipMode { TINTED, TRANSLUCENT, PASTEL, SOLID, OUTLINED }

@Immutable
data class CaldashColors(
    val style: ThemeStyle,
    val canvas: Color,
    val card: Color,
    val cardMuted: Color,
    val outline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val today: Color,
    val nowLine: Color,
    val weekend: Color,
    val isDark: Boolean,
    /** Opaque surface for Material components and sticky headers. */
    val surface: Color = card,
    val cardBorder: Color? = null,
    val cardElevation: Dp = 2.dp,
    val radius: Dp = 20.dp,
    val chipMode: ChipMode = ChipMode.TINTED,
    /** Top-leading and bottom-trailing light fields for Glass. */
    val glow: List<Color> = emptyList(),
    val paperGrain: Boolean = false,
    /** Skylight-inspired visuals: date-first clock and a ruled month grid (layout and navigation stay the same). */
    val skylightLayout: Boolean = false,
)

private val MaterialLight = CaldashColors(
    style = ThemeStyle.MATERIAL,
    canvas = Color(0xFFF8F5F0), card = Color(0xFFFFFFFF), cardMuted = Color(0xFFF1ECE4), outline = Color(0xFFE6E0D6),
    textPrimary = Color(0xFF2B2A28), textSecondary = Color(0xFF7A756C), accent = Color(0xFF2F6F73),
    today = Color(0xFFE76F51), nowLine = Color(0xFFE76F51), weekend = Color(0xFFFBF8F3), isDark = false,
)

private val MaterialDark = CaldashColors(
    style = ThemeStyle.MATERIAL,
    canvas = Color(0xFF16181C), card = Color(0xFF212429), cardMuted = Color(0xFF1B1E22), outline = Color(0xFF30343A),
    textPrimary = Color(0xFFF1EEE8), textSecondary = Color(0xFFA39F97), accent = Color(0xFF7CC4C4),
    today = Color(0xFFF08A6C), nowLine = Color(0xFFF08A6C), weekend = Color(0xFF1C1F23), isDark = true,
)

private val GlassLight = CaldashColors(
    style = ThemeStyle.GLASS,
    canvas = Color(0xFFE6EEEB), card = Color(0x8CFFFFFF), cardMuted = Color(0x66FFFFFF), outline = Color(0x0F1C1C1E),
    textPrimary = Color(0xFF1C1C1E), textSecondary = Color(0xFF515956), accent = Color(0xFF2A786B),
    today = Color(0xFFA92320), nowLine = Color(0xFFFF3B30), weekend = Color(0x1FFFFFFF), isDark = false,
    surface = Color(0xFFEDF3F0), cardBorder = Color(0x171C1C1E), cardElevation = 0.dp,
    chipMode = ChipMode.TRANSLUCENT,
    glow = listOf(Color(0xFFB3DBD1), Color(0xFFEBD9B3)),
)

private val GlassDark = CaldashColors(
    style = ThemeStyle.GLASS,
    canvas = Color(0xFF132423), card = Color(0x8C1C1C1E), cardMuted = Color(0x29FFFFFF), outline = Color(0x0FFFFFFF),
    textPrimary = Color(0xFFF2F2F7), textSecondary = Color(0xFFB0BAB6), accent = Color(0xFF78BFAF),
    today = Color(0xFFFF958A), nowLine = Color(0xFFFF453A), weekend = Color(0x0DFFFFFF), isDark = true,
    surface = Color(0xFF202C29), cardBorder = Color(0x17FFFFFF), cardElevation = 0.dp,
    chipMode = ChipMode.TRANSLUCENT,
    glow = listOf(Color(0xFF264641), Color(0xFF413826)),
)

private val StarlightLight = CaldashColors(
    style = ThemeStyle.STARLIGHT,
    canvas = Color(0xFFF4F1FE), card = Color(0xFFFFFFFF), cardMuted = Color(0xFFECE8FB), outline = Color(0xFFE6E1F5),
    textPrimary = Color(0xFF231F35), textSecondary = Color(0xFF7D7894), accent = Color(0xFF7C5CFC),
    today = Color(0xFFFF7A59), nowLine = Color(0xFFFF7A59), weekend = Color(0xFFFAF8FF), isDark = false,
    cardElevation = 8.dp, radius = 32.dp, chipMode = ChipMode.SOLID, skylightLayout = true,
)

private val StarlightDark = CaldashColors(
    style = ThemeStyle.STARLIGHT,
    canvas = Color(0xFF14121E), card = Color(0xFF1F1C2D), cardMuted = Color(0xFF2A2640), outline = Color(0xFF2E2A42),
    textPrimary = Color(0xFFF4F1FA), textSecondary = Color(0xFFA8A2BE), accent = Color(0xFFA28BFF),
    today = Color(0xFFFF8F73), nowLine = Color(0xFFFF8F73), weekend = Color(0xFF1A1826), isDark = true,
    cardElevation = 0.dp, radius = 32.dp, chipMode = ChipMode.SOLID, skylightLayout = true,
)

private val PaperLight = CaldashColors(
    style = ThemeStyle.PAPER,
    canvas = Color(0xFFEFEDE6), card = Color(0xFFF4F2EC), cardMuted = Color(0xFFE6E3DA), outline = Color(0xFFCBC7BC),
    textPrimary = Color(0xFF1E1E1E), textSecondary = Color(0xFF5E5C57), accent = Color(0xFF1E1E1E),
    today = Color(0xFF1E1E1E), nowLine = Color(0xFF1E1E1E), weekend = Color(0xFFE9E6DE), isDark = false,
    cardBorder = Color(0xFF3A3A3A), cardElevation = 0.dp, radius = 6.dp, chipMode = ChipMode.OUTLINED, paperGrain = true,
)

private val PaperDark = CaldashColors(
    style = ThemeStyle.PAPER,
    canvas = Color(0xFF1E1E1C), card = Color(0xFF232321), cardMuted = Color(0xFF2A2A27), outline = Color(0xFF3D3C38),
    textPrimary = Color(0xFFE8E6E0), textSecondary = Color(0xFFA09D96), accent = Color(0xFFE8E6E0),
    today = Color(0xFFE8E6E0), nowLine = Color(0xFFE8E6E0), weekend = Color(0xFF21211F), isDark = true,
    cardBorder = Color(0xFF8A8780), cardElevation = 0.dp, radius = 6.dp, chipMode = ChipMode.OUTLINED, paperGrain = true,
)

fun caldashColors(style: ThemeStyle, dark: Boolean): CaldashColors = when (style) {
    ThemeStyle.MATERIAL -> if (dark) MaterialDark else MaterialLight
    ThemeStyle.GLASS -> if (dark) GlassDark else GlassLight
    ThemeStyle.STARLIGHT -> if (dark) StarlightDark else StarlightLight
    ThemeStyle.PAPER -> if (dark) PaperDark else PaperLight
}

val LocalCaldashColors = staticCompositionLocalOf { MaterialLight }
val LocalAnimationsEnabled = staticCompositionLocalOf { true }
val LocalTextScale = staticCompositionLocalOf { 1f }

/** Spacing factor from the "Density" setting; 1 = compact. Read it through [spaced]. */
val LocalSpacing = staticCompositionLocalOf { 1f }

object Caldash {
    val colors: CaldashColors
        @Composable @ReadOnlyComposable get() = LocalCaldashColors.current
    val animate: Boolean
        @Composable @ReadOnlyComposable get() = LocalAnimationsEnabled.current
    /** Font size factor of the surrounding [ScaledText]; multiply text-sized layout (row heights, gutters) by it. */
    val textScale: Float
        @Composable @ReadOnlyComposable get() = LocalTextScale.current
}

/** This padding or gap, widened by the "Density" setting (unchanged in Compact). */
@Composable
@ReadOnlyComposable
fun Dp.spaced(): Dp = this * LocalSpacing.current

/** Extra room for fixed-size rows: 0 in Compact, [extra] times how much Default widens spacing. */
@Composable
@ReadOnlyComposable
fun extraRoom(extra: Dp): Dp = extra * (LocalSpacing.current - 1f) * 2f

/**
 * Scales all text in [content] by [scale] (on top of the system font size), for the "Font size" setting.
 * Layout that is sized to fit text should multiply its dp values by [Caldash.textScale].
 */
@Composable
fun ScaledText(scale: Float, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(d.density, d.fontScale * scale),
        LocalTextScale provides scale,
        content = content,
    )
}

/** Animation spec that collapses to an instant change when effects are disabled. */
@Composable
@ReadOnlyComposable
fun <T> motion(durationMs: Int = 350): FiniteAnimationSpec<T> =
    if (LocalAnimationsEnabled.current) tween(durationMs) else snap()

@Composable
@ReadOnlyComposable
fun <T> springy(): FiniteAnimationSpec<T> =
    if (LocalAnimationsEnabled.current) spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow) else snap()

/** Non-composable variant for lambdas such as AnimatedContent.transitionSpec. */
fun <T> motionOf(animate: Boolean, durationMs: Int = 350): FiniteAnimationSpec<T> = if (animate) tween(durationMs) else snap()

/** Text colour for content on a solid [this] background. */
fun Color.onColor(): Color = if (luminance() > 0.55f) Color(0xFF1F1F1F) else Color.White

/** WCAG contrast ratio between two opaque colours (1..21). */
fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** Dark or white text, whichever reads better on [this]. Used where legibility beats style (dialogs). */
fun Color.legibleContent(): Color {
    val dark = Color(0xFF1F1F1F)
    return if (contrast(dark, this) >= contrast(Color.White, this)) dark else Color.White
}

/**
 * This colour, darkened (on light backgrounds) or lightened (on dark ones) just enough to reach
 * [minContrast] against [background]. Keeps the hue, so a yellow calendar becomes a readable mustard.
 * Use 4.5 for text and 3 for graphics such as rings and bars.
 */
fun Color.legibleOn(background: Color, minContrast: Float = 4.5f): Color {
    val target = if (background.luminance() > 0.5f) Color.Black else Color.White
    var t = 0f
    var result = this
    while (contrast(result, background) < minContrast && t < 1f) {
        t = (t + 0.04f).coerceAtMost(1f)
        result = lerp(this, target, t)
    }
    return result
}

/** Solid background for dialogs: translucent cards (Glass) are blended onto the surface so nothing shows through. */
val CaldashColors.dialog: Color get() = card.compositeOver(surface)

@Immutable
data class ChipColors(val background: Color, val content: Color, val border: Color?, val solid: Boolean = false)

@Immutable
data class BadgeColors(val background: Color, val content: Color)

val CaldashColors.todayBadge: BadgeColors
    get() = BadgeColors(today, if (style == ThemeStyle.GLASS) today.legibleContent() else today.onColor())

val CaldashColors.todayCellTint: Color get() = today.copy(alpha = 0.07f)
val CaldashColors.todayCellOutline: Color get() = today.copy(alpha = if (style == ThemeStyle.GLASS) 0.82f else 0.5f)

/** Glass uses a solid pill so the tinted event chip beneath it cannot affect contrast. */
fun CaldashColors.overdueBadge(onSolid: Boolean): BadgeColors =
    when {
        style == ThemeStyle.GLASS -> todayBadge
        onSolid -> BadgeColors(surface, today.legibleOn(surface))
        else -> BadgeColors(today.copy(alpha = 0.15f), today)
    }

/** Event chip colours for the current style. [solid] is used for all-day and multi-day events. */
fun CaldashColors.chip(color: Color, solid: Boolean = false): ChipColors = when {
    chipMode == ChipMode.TRANSLUCENT -> ChipColors(color.copy(alpha = 0.19f), textPrimary, null)
    solid && chipMode != ChipMode.OUTLINED -> ChipColors(color, color.onColor(), null, solid = true)
    chipMode == ChipMode.SOLID -> ChipColors(color, color.onColor(), null, solid = true)
    chipMode == ChipMode.PASTEL -> if (isDark) ChipColors(lerp(color, Color.Black, 0.35f), Color.White, null, solid = true)
    else ChipColors(lerp(color, Color.White, 0.6f), Color(0xFF2D2A32), null)
    // Paper: the calendar colour (already near-greyscale via tint()) fills solid chips and washes
    // outlined ones, with an ink border, so calendars stay apart like on a colour e-ink panel.
    chipMode == ChipMode.OUTLINED -> if (solid) ChipColors(color, color.legibleContent(), textPrimary.copy(alpha = 0.7f), solid = true)
    else ChipColors(color.copy(alpha = if (isDark) 0.35f else 0.3f).compositeOver(card), textPrimary, lerp(color, textPrimary, 0.5f))
    isDark -> ChipColors(color.copy(alpha = 0.28f).compositeOver(Color(0xFF212429)), Color(0xFFF1EEE8), null)
    else -> ChipColors(color.copy(alpha = 0.18f).compositeOver(Color.White), lerp(Color.Black, color, 0.55f), null)
}

/**
 * Colours for a surface filled with [color] (popup headers and their buttons): the same text colour as
 * solid event chips (or [Color.onColor] when the style keeps chips translucent), with the fill darkened or
 * lightened (same hue) just enough for that text to reach [minContrast]. A mid-tone blue keeps white text,
 * like its chips, instead of switching to black.
 */
fun CaldashColors.filled(color: Color, minContrast: Float = 4.5f): ChipColors {
    val solidChip = chip(color, solid = true)
    val content = if (solidChip.solid) solidChip.content else color.onColor()
    return ChipColors(color.legibleOn(content, minContrast), content, null, solid = true)
}

/**
 * Calendar colour as drawn in this style. Paper turns colours almost to greyscale, keeping only
 * a faint hint of the hue (about 13% of the original saturation) so calendars stay distinguishable.
 */
fun CaldashColors.tint(argb: Int): Int {
    if (style != ThemeStyle.PAPER) return argb
    val c = Color(argb)
    val gray = 0.3f * c.red + 0.59f * c.green + 0.11f * c.blue
    val muted = Color(lerp(c.red, gray, 0.84f), lerp(c.green, gray, 0.84f), lerp(c.blue, gray, 0.84f))
    return lerp(muted, if (isDark) Color(0xFFBDBAB2) else Color(0xFF3A3A3A), 0.2f).let {
        android.graphics.Color.argb(255, (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun scheme(c: CaldashColors): ColorScheme = if (c.isDark) darkColorScheme(
    primary = c.accent, onPrimary = c.accent.onColor(), background = c.canvas, surface = c.surface,
    surfaceVariant = c.surface, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
    outline = c.outline, secondary = c.today, surfaceContainerHigh = c.surface, surfaceContainer = c.surface,
    surfaceContainerHighest = c.surface, surfaceContainerLow = c.surface,
) else lightColorScheme(
    primary = c.accent, onPrimary = c.accent.onColor(), background = c.canvas, surface = c.surface,
    surfaceVariant = c.surface, onSurface = c.textPrimary, onSurfaceVariant = c.textSecondary,
    outline = c.outline, secondary = c.today, surfaceContainerHigh = c.surface, surfaceContainer = c.surface,
    surfaceContainerHighest = c.surface, surfaceContainerLow = c.surface,
)

// Starlight uses Lora: a serif in the spirit of Paper's Noto Serif, but softer and more rounded.
// Variable font, weights 400..700.
private fun lora(weight: Int) = Font(R.font.lora, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

private val Lora = FontFamily(lora(400), lora(500), lora(600), lora(700))

private data class TypeSpec(val family: FontFamily, val display: FontWeight, val heading: FontWeight, val body: FontWeight, val label: FontWeight)

private fun typeSpec(style: ThemeStyle) = when (style) {
    ThemeStyle.MATERIAL -> TypeSpec(FontFamily.SansSerif, FontWeight.Light, FontWeight.SemiBold, FontWeight.Normal, FontWeight.Medium)
    ThemeStyle.GLASS -> TypeSpec(FontFamily.SansSerif, FontWeight.SemiBold, FontWeight.Bold, FontWeight.Normal, FontWeight.Medium)
    ThemeStyle.STARLIGHT -> TypeSpec(Lora, FontWeight.SemiBold, FontWeight.Bold, FontWeight.Normal, FontWeight.SemiBold)
    ThemeStyle.PAPER -> TypeSpec(FontFamily.Serif, FontWeight.Normal, FontWeight.Bold, FontWeight.Normal, FontWeight.Medium)
}

private fun typography(style: ThemeStyle): Typography {
    val t = typeSpec(style)
    fun s(size: Int, w: FontWeight, line: Int? = null, track: Double = 0.0) = TextStyle(
        fontFamily = t.family, fontWeight = w, fontSize = size.sp,
        lineHeight = line?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified, letterSpacing = track.sp,
    )
    return Typography(
        displayLarge = s(64, t.display, track = -1.5),
        displayMedium = s(48, t.display, track = -1.0),
        headlineLarge = s(30, t.heading),
        headlineMedium = s(24, t.heading),
        headlineSmall = s(20, t.heading),
        titleLarge = s(20, t.heading),
        titleMedium = s(16, t.heading),
        titleSmall = s(14, t.label),
        bodyLarge = s(16, t.body, 22),
        bodyMedium = s(14, t.body, 19),
        bodySmall = s(12, t.body, 16),
        labelLarge = s(14, t.heading),
        labelMedium = s(12, t.label),
        labelSmall = s(11, t.label),
    )
}

private fun shapes(radius: Dp) = Shapes(
    extraSmall = RoundedCornerShape(radius * 0.3f),
    small = RoundedCornerShape(radius * 0.5f),
    medium = RoundedCornerShape(radius * 0.8f),
    large = RoundedCornerShape(radius * 1.2f),
    extraLarge = RoundedCornerShape(radius * 1.6f),
)

@Composable
fun CaldashTheme(themeMode: ThemeMode, style: ThemeStyle, animations: Boolean, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = caldashColors(style, dark)
    // Paper imitates e-ink, which redraws instantly instead of animating.
    val animate = animations && style != ThemeStyle.PAPER
    CompositionLocalProvider(LocalCaldashColors provides colors, LocalAnimationsEnabled provides animate) {
        MaterialTheme(colorScheme = scheme(colors), typography = typography(style), shapes = shapes(colors.radius), content = content)
    }
}

/** Palette offered when customising a calendar colour (Skylight-like friendly hues). */
val CalendarPalette = listOf(
    0xFFE76F51, 0xFFF4A261, 0xFFE9C46A, 0xFF8AB17D, 0xFF2A9D8F, 0xFF2F6F73,
    0xFF4D96FF, 0xFF7B8CDE, 0xFF9B5DE5, 0xFFF15BB5, 0xFFD62828, 0xFF6D6875,
    0xFF00A6A6, 0xFF8D6E63, 0xFF43AA8B, 0xFFFF8FAB,
).map { it.toInt() }
