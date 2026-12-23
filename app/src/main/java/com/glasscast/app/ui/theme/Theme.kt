package com.glasscast.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Lesson 2: both schemes are specified in full. Leaving surfaceContainer /
 * onSurfaceVariant and friends at Material's baseline is exactly how bottom
 * sheets and dropdown menus end up unreadable in dark mode.
 */
private fun darkScheme(
    g0: Color, g1: Color, g2: Color, g3: Color, g4: Color, g5: Color,
    lowest: Color
) = darkColorScheme(
    primary = AccentPurple,
    onPrimary = Color(0xFF15040F),
    primaryContainer = AccentPurplePressed,
    onPrimaryContainer = DarkTextPrimary,
    inversePrimary = AccentPurpleLight,

    secondary = DarkTextSecondary,
    onSecondary = g0,
    secondaryContainer = g4,
    onSecondaryContainer = DarkTextPrimary,

    tertiary = AccentPurple,
    onTertiary = g0,
    tertiaryContainer = g4,
    onTertiaryContainer = DarkTextPrimary,

    background = g0,
    onBackground = DarkTextPrimary,

    surface = g0,
    onSurface = DarkTextPrimary,
    surfaceVariant = g3,
    onSurfaceVariant = DarkTextSecondary,
    surfaceTint = AccentPurple,

    surfaceContainerLowest = lowest,
    surfaceContainerLow = g1,
    surfaceContainer = g2,
    surfaceContainerHigh = g3,
    surfaceContainerHighest = g4,
    surfaceBright = g4,
    surfaceDim = g0,

    inverseSurface = LightGround0,
    inverseOnSurface = LightTextPrimary,

    error = ErrorRed,
    onError = Color(0xFF140202),
    errorContainer = Color(0xFF3B0F0C),
    onErrorContainer = Color(0xFFFFDAD5),

    outline = g5,
    outlineVariant = g4,
    scrim = Color(0xFF000000)
)

private val DarkScheme = darkScheme(
    DarkGround0, DarkGround1, DarkGround2, DarkGround3, DarkGround4, DarkGround5,
    lowest = Color(0xFF101013)
)

/**
 * AMOLED Black (2.5): the page on pure black, so an OLED screen switches those
 * pixels off, with each raised surface a step above it so cards, sheets and
 * menus still read as layers.
 */
private val BlackScheme = darkScheme(
    Color(0xFF000000), Color(0xFF0D0D10), Color(0xFF141417), Color(0xFF1C1C20), Color(0xFF26262B), Color(0xFF3A3A42),
    lowest = Color(0xFF000000)
)

private val LightScheme = lightColorScheme(
    primary = AccentPurpleLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEEDFF8),
    onPrimaryContainer = Color(0xFF2C0A3C),
    inversePrimary = AccentPurple,

    secondary = LightTextSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = LightGround2,
    onSecondaryContainer = LightTextPrimary,

    tertiary = AccentPurpleLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = LightGround2,
    onTertiaryContainer = LightTextPrimary,

    background = LightGround0,
    onBackground = LightTextPrimary,

    surface = LightGround0,
    onSurface = LightTextPrimary,
    surfaceVariant = LightGround2,
    onSurfaceVariant = LightTextSecondary,
    surfaceTint = AccentPurpleLight,

    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = LightGround0,
    surfaceContainer = LightGround1,
    surfaceContainerHigh = LightGround2,
    surfaceContainerHighest = LightGround3,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = LightGround3,

    inverseSurface = DarkGround1,
    inverseOnSurface = DarkTextPrimary,

    error = Color(0xFFC0362C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410002),

    outline = LightGround3,
    outlineVariant = LightGround2,
    scrim = Color(0xFF000000)
)

/**
 * Sea Glass's schemes: paper and ink by day, tide and foam by night, every
 * role named (lesson 2 above). Containers here are paper laid on the ground,
 * so they're lighter than it in the day, where the Original look's are a
 * step darker. The accent is the brand glass's ink: deep on paper, pale at night.
 */
private fun seaScheme(t: com.glasscast.app.ui.seaglass.SeaTokens, accent: Color): androidx.compose.material3.ColorScheme =
    if (!t.dark) {
        lightColorScheme(
            primary = accent,
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = t.brand.body,
            onPrimaryContainer = t.brand.ink,
            inversePrimary = t.brand.edge,
            secondary = t.muted,
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE9ECE4),
            onSecondaryContainer = t.ink,
            tertiary = accent,
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFE9ECE4),
            onTertiaryContainer = t.ink,
            background = t.ground,
            onBackground = t.ink,
            surface = t.ground,
            onSurface = t.ink,
            surfaceVariant = Color(0xFFE9ECE4),
            onSurfaceVariant = t.muted,
            surfaceTint = accent,
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF8F8F3),
            surfaceContainer = t.card,
            surfaceContainerHigh = Color(0xFFFDFCF8),
            surfaceContainerHighest = Color(0xFFE6EAE2),
            surfaceBright = Color(0xFFFFFFFF),
            surfaceDim = Color(0xFFE6EAE2),
            inverseSurface = Color(0xFF16211F),
            inverseOnSurface = Color(0xFFE8EEEA),
            error = Color(0xFFB0412E),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFF8DDD5),
            onErrorContainer = Color(0xFF4A1206),
            outline = t.hairline,
            outlineVariant = Color(0xFFE7ECE4),
            scrim = Color(0xFF0E1716)
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF0E1716),
            primaryContainer = t.brand.body,
            onPrimaryContainer = t.brand.ink,
            inversePrimary = t.brand.body,
            secondary = t.muted,
            onSecondary = t.ground,
            secondaryContainer = Color(0xFF23302D),
            onSecondaryContainer = t.ink,
            tertiary = accent,
            onTertiary = t.ground,
            tertiaryContainer = Color(0xFF23302D),
            onTertiaryContainer = t.ink,
            background = t.ground,
            onBackground = t.ink,
            surface = t.ground,
            onSurface = t.ink,
            surfaceVariant = Color(0xFF23302D),
            onSurfaceVariant = t.muted,
            surfaceTint = accent,
            surfaceContainerLowest = Color(0xFF09100F),
            surfaceContainerLow = Color(0xFF121C1A),
            surfaceContainer = t.card,
            surfaceContainerHigh = t.raised,
            surfaceContainerHighest = Color(0xFF24312E),
            surfaceBright = Color(0xFF2A3734),
            surfaceDim = t.ground,
            inverseSurface = Color(0xFFF4F5F0),
            inverseOnSurface = Color(0xFF233C37),
            error = Color(0xFFF2836F),
            onError = Color(0xFF2A0A04),
            errorContainer = Color(0xFF4A1C14),
            onErrorContainer = Color(0xFFFFDAD2),
            outline = t.hairline,
            outlineVariant = Color(0xFF1F2A28),
            scrim = Color(0xFF000000)
        )
    }

/** True when the *in-app* theme setting resolves to dark, not the system's. */
val LocalIsDark = compositionLocalOf { true }

/** The brand accent for the active mode. Artwork-derived accents override this locally. */
val LocalBrandAccent = compositionLocalOf { AccentPurple }

@Composable
fun GlassCastTheme(
    themeMode: com.glasscast.app.data.ThemeMode,
    /** Supplied when dynamic color is on and something is playing. */
    showAccent: Color? = null,
    /** Original, Sea Glass or Glass (Settings > Appearance, on the phone and the TV). */
    look: com.glasscast.app.data.Look = com.glasscast.app.data.Look.ORIGINAL,
    /** Dark mode on pure black (Settings > Appearance > AMOLED Black). Glass is black already. */
    black: Boolean = false,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        com.glasscast.app.data.ThemeMode.SYSTEM -> isSystemInDarkTheme()
        com.glasscast.app.data.ThemeMode.LIGHT -> false
        com.glasscast.app.data.ThemeMode.DARK -> true
    }
    LookTheme(dark, showAccent, look, black) {
        val ground = MaterialTheme.colorScheme.background
        // Each look has its own bounce (Motion).
        SideEffect {
            com.glasscast.app.ui.Motion.bounce = when (look) {
                com.glasscast.app.data.Look.LIQUID_GLASS -> 1f
                com.glasscast.app.data.Look.ORIGINAL -> 0.55f
                com.glasscast.app.data.Look.SEA_GLASS -> 0f
            }
        }
        val view = LocalView.current
        if (!view.isInEditMode) {
            BarIconsFollow(dark)
            SideEffect {
                val window = (view.context as Activity).window
                // The window behind the app is the page's ground (lesson: window
                // colors equal grounds). The resources hold the Original look's,
                // for the launch screen; Sea Glass repaints it once it's running.
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(ground.toArgb()))
            }
        }
        content()
    }
}

/**
 * [look] itself, by day or at night: its colors in [showAccent], its type, its
 * glass. Only that, and nothing outside what's in it, so there can be one
 * inside another (Settings' little phones).
 */
@Composable
internal fun LookTheme(
    dark: Boolean,
    showAccent: Color?,
    look: com.glasscast.app.data.Look,
    black: Boolean = false,
    content: @Composable () -> Unit
) {
    val base = when {
        !dark -> LightScheme
        black -> BlackScheme
        else -> DarkScheme
    }

    /*
     * The player's accent is clamped for the player's ground, which is dark
     * whatever the theme. Reusing it here drops a 0.7-lightness yellow onto a
     * white library screen, where it is a highlighter — so it gets a second
     * clamp for the app's own ground before becoming the primary.
     */
    // Dynamic color is decided by the caller: an accent arrives only when it's
    // on and something is playing, in light or dark alike.
    val tinted = showAccent?.let { com.glasscast.app.ui.themeAccent(it, dark) }

    val scheme = if (tinted == null) {
        base
    } else {
        base.copy(
            primary = tinted,
            secondary = tinted,
            tertiary = tinted,
            surfaceTint = tinted,
            onPrimary = if (tinted.luminanceOf() > 0.62f) Color(0xFF101014) else Color.White
        )
    }

    // Sea Glass: its own grounds and type, and glass in the accent's color
    // (GlassCast's purple, the cover's, or the one picked).
    val seaGlass = look == com.glasscast.app.data.Look.SEA_GLASS
    val seaTokens = if (seaGlass) {
        androidx.compose.runtime.remember(dark, showAccent, black) {
            com.glasscast.app.ui.seaglass.seaTokens(dark, showAccent ?: if (dark) AccentPurple else AccentPurpleLight, black)
        }
    } else {
        null
    }
    // Material Glass: Google Sans, and every color a tone of the accent
    // (GlassCast's purple, the cover's, or the one picked).
    val liquidTokens = if (look == com.glasscast.app.data.Look.LIQUID_GLASS) {
        val accent = tinted ?: if (dark) AccentPurple else AccentPurpleLight
        androidx.compose.runtime.remember(dark, accent, black) { com.glasscast.app.ui.liquid.liquidTokens(dark, accent, black) }
    } else {
        null
    }
    val finalScheme = when {
        // The accent is the brand glass's ink, so a button in it sits with the glass.
        seaTokens != null -> seaScheme(seaTokens, accent = if (dark) seaTokens.brand.edge else seaTokens.brand.ink).let { s ->
            if (dark && black) s.copy(surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF080D0C)) else s
        }
        liquidTokens != null -> androidx.compose.runtime.remember(liquidTokens) { com.glasscast.app.ui.liquid.liquidScheme(liquidTokens) }
        else -> scheme
    }

    if (seaTokens != null) SeaFaces.ready(androidx.compose.ui.platform.LocalContext.current)
    CompositionLocalProvider(
        LocalIsDark provides dark,
        LocalBrandAccent provides (if (seaTokens != null || liquidTokens != null) finalScheme.primary else tinted ?: if (dark) AccentPurple else AccentPurpleLight),
        com.glasscast.app.ui.seaglass.LocalSea provides seaTokens,
        com.glasscast.app.ui.liquid.LocalLiquid provides liquidTokens
    ) {
        com.glasscast.app.ui.FeltTheme(
            colorScheme = finalScheme,
            typography = when {
                seaTokens != null -> SeaType
                liquidTokens != null -> MaterialGlassType
                else -> GlassType
            },
            content = content
        )
    }
}


/**
 * The look that's on, in [accent] instead of the playing cover's color or the
 * one picked: for a part of the app that has a color of its own (the welcome
 * tour's purple). Ground, cards, glass and all, not just the buttons.
 */
@Composable
internal fun InAccent(accent: Color, content: @Composable () -> Unit) {
    val dark = LocalIsDark.current
    val black = dark && MaterialTheme.colorScheme.background == Color.Black
    val sea = if (com.glasscast.app.ui.seaglass.LocalSea.current == null) null
    else androidx.compose.runtime.remember(dark, accent, black) { com.glasscast.app.ui.seaglass.seaTokens(dark, accent, black) }
    val glass = if (com.glasscast.app.ui.liquid.LocalLiquid.current == null) null
    else androidx.compose.runtime.remember(dark, accent, black) { com.glasscast.app.ui.liquid.liquidTokens(dark, accent, black) }
    val scheme = when {
        sea != null -> seaScheme(sea, accent = if (dark) sea.brand.edge else sea.brand.ink)
        glass != null -> com.glasscast.app.ui.liquid.liquidScheme(glass)
        else -> MaterialTheme.colorScheme.copy(
            primary = accent,
            secondary = accent,
            tertiary = accent,
            surfaceTint = accent,
            onPrimary = if (accent.luminanceOf() > 0.62f) Color(0xFF101014) else Color.White
        )
    }
    CompositionLocalProvider(
        LocalBrandAccent provides scheme.primary,
        com.glasscast.app.ui.seaglass.LocalSea provides sea,
        com.glasscast.app.ui.liquid.LocalLiquid provides glass
    ) {
        com.glasscast.app.ui.FeltTheme(colorScheme = scheme, content = content)
    }
}

/**
 * What the system bars' icons should be over something that covers the page
 * (the player): dark or not, or null for the page's own. It's asked for here
 * rather than set on the window: the theme sets it too, every time a cover's
 * color changes it, and the player lost its icons whenever the next episode
 * did.
 */
internal object BarIcons {
    var status by androidx.compose.runtime.mutableStateOf<Boolean?>(null)
    var foot by androidx.compose.runtime.mutableStateOf<Boolean?>(null)
}

/** Bars follow the in-app theme, not the system's, or what's over the page. */
@Composable
private fun BarIconsFollow(dark: Boolean) {
    val view = LocalView.current
    val status = BarIcons.status ?: !dark
    val foot = BarIcons.foot ?: !dark
    SideEffect {
        WindowCompat.getInsetsController((view.context as Activity).window, view).apply {
            isAppearanceLightStatusBars = status
            isAppearanceLightNavigationBars = foot
        }
    }
}

private fun Color.luminanceOf(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
