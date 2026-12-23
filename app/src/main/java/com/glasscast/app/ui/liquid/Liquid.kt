package com.glasscast.app.ui.liquid

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * Material Glass, the third look (the code still calls it Liquid, the name
 * its setting is saved under): Material 3's shapes and type, in colors built
 * from the cover (MaterialTones), with everything that floats made of
 * refracting glass that melts together as it moves (Melt). It follows light
 * and dark everywhere, the player included. What changes for it asks
 * LocalLiquid, which is null in the other two looks.
 */
@Immutable
class LiquidTokens(
    val dark: Boolean,
    /** A plain page (the library, a show). */
    val ground: Color,
    /** A page of grouped cards (Settings), and those cards. */
    val grouped: Color,
    val card: Color,
    val ink: Color,
    val secondary: Color,
    val tertiary: Color,
    val separator: Color,
    /** The faint fill of a track, a segmented control, an inactive capsule. */
    val fill: Color,
    val accent: Color,
    /** The Material colors all of these come from. */
    val tones: GlassTones,
    /** The same color's, the other way round: for a bar over a page that's dark in a light app. */
    val flipped: GlassTones
) {
    fun tones(dark: Boolean) = if (dark == this.dark) tones else flipped
}

/** Null unless Liquid Glass is the look. */
val LocalLiquid = staticCompositionLocalOf<LiquidTokens?> { null }

/** The Liquid Glass tokens when that look is on. */
val liquid: LiquidTokens?
    @Composable @ReadOnlyComposable get() = LocalLiquid.current

fun liquidTokens(dark: Boolean, accent: Color, black: Boolean = false): LiquidTokens =
    liquidTokens(glassTones(accent, dark, black), glassTones(accent, !dark, black))

/** A cover's own (its show's page, the player): see [coverTones]. */
fun coverTokens(dark: Boolean, accent: Color, foot: Color, player: Boolean = false): LiquidTokens =
    liquidTokens(coverTones(accent, foot, dark, player), coverTones(accent, foot, !dark, player))

/** For what's set on a pane of glass (SheetPanel) rather than on a page: see [onPane]. */
fun paneTokens(t: GlassTones, flipped: GlassTones): LiquidTokens = liquidTokens(t.onPane(), flipped)

private fun liquidTokens(t: GlassTones, flipped: GlassTones): LiquidTokens {
    return LiquidTokens(
        dark = t.dark,
        ground = t.surface,
        grouped = t.surface,
        card = t.card,
        ink = t.onSurface,
        secondary = t.onSurfaceVariant,
        tertiary = t.onSurfaceVariant.copy(alpha = 0.6f),
        separator = t.outline.copy(alpha = 0.7f),
        fill = t.onSurface.copy(alpha = 0.09f),
        accent = t.primary,
        tones = t,
        flipped = flipped
    )
}

/** Every role named (lesson 2 in Theme.kt), from the tones. */
fun liquidScheme(tokens: LiquidTokens): ColorScheme {
    val t = tokens.tones
    val base = if (t.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = t.primary,
        onPrimary = t.onPrimary,
        primaryContainer = t.container,
        onPrimaryContainer = t.onContainer,
        inversePrimary = tokens.flipped.primary,
        secondary = t.primary,
        onSecondary = t.onPrimary,
        secondaryContainer = t.cardHigh,
        onSecondaryContainer = t.onSurface,
        tertiary = t.primary,
        onTertiary = t.onPrimary,
        tertiaryContainer = t.container,
        onTertiaryContainer = t.onContainer,
        background = t.surface,
        onBackground = t.onSurface,
        surface = t.surface,
        onSurface = t.onSurface,
        surfaceVariant = t.cardHigh,
        onSurfaceVariant = t.onSurfaceVariant,
        surfaceTint = t.primary,
        surfaceContainerLowest = t.surface,
        surfaceContainerLow = t.surfaceLow,
        surfaceContainer = t.card,
        surfaceContainerHigh = t.card,
        surfaceContainerHighest = t.cardHigh,
        surfaceBright = if (t.dark) t.cardHigh else t.surface,
        surfaceDim = if (t.dark) t.surface else t.cardHigh,
        inverseSurface = tokens.flipped.card,
        inverseOnSurface = tokens.flipped.onSurface,
        outline = t.outline,
        outlineVariant = t.outline.copy(alpha = 0.6f),
        scrim = Color.Black
    )
}
