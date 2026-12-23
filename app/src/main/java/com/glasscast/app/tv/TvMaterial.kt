package com.glasscast.app.tv

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.chromeButton
import com.glasscast.app.ui.inGroups
import com.glasscast.app.ui.liquid.cardOf
import com.glasscast.app.ui.rememberArtworkColors
import com.glasscast.app.ui.rowColor
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.seaPigment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.GlassTones
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.drawTonePiece
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.quiet
import com.glasscast.app.ui.liquid.tile

/*
 * What the TV's pages are made of, in each look.
 *
 * They're laid out the same in all three, and the phone's rule holds: what's
 * in a page is flat, and what floats over something is what the look is about.
 * Material Glass's page is the color its cover ends in, with pieces of the
 * cover's accent on it, and glass over it. Original's is Material's flat color
 * all through. Sea Glass's is the tide, with cards of it, and pebbles to press.
 *
 * Every page here stands on a cover that's blurred already, or on a picture
 * that keeps still (TvBackground.kt), so a clear piece laid on it is frosted
 * without doing anything, and costs one draw call. Three things lie over words
 * and covers instead: the open rail, the player's side panel and the menus. In
 * Material Glass those are the phone's real glass (meltGlass) over what they
 * cover ([LocalTvBehind]), and what they cover holds still while they're up, so
 * the blur is worked out once and not on every frame.
 *
 * Focus has to read from across a room. What the remote is on is the one
 * filled piece on the screen, lifted off the page and a little bigger. Where
 * filled already means chosen (the rail, a row of options) it wears a ring
 * instead, so the chosen one and the one you're on never look alike. A card
 * or a row turns to a brighter one and rises.
 */

/** True in Material Glass (the phone's LIQUID_GLASS). */
@Composable
internal fun tvLiquid(): Boolean = LocalLiquid.current != null

/** The tones of the cover whose page this is; null in the other looks. */
@Composable
internal fun tvTones(): GlassTones? = LocalLiquid.current?.tones

/** Black or white, whichever reads on [accent] lit as glass. */
internal fun inkOn(accent: Color): Color = if (accent.luminance() > 0.5f) Color(0xFF15121A) else Color.White

/** What the open rail, the player's panel and the menus lie over, for them to refract. Null, they're flat panes. */
internal val LocalTvBehind = staticCompositionLocalOf<LiquidBackdrop?> { null }

/** What a row or a card turns to with the remote on it. */
internal fun GlassTones.under(): Color = lerp(container, primary, 0.14f).copy(alpha = 0.96f)

/** The colors of the page this is on: what's playing's, for most of them, or a show's own. */
internal val LocalTvColors = staticCompositionLocalOf<ArtworkColors?> { null }

/**
 * What a row or a card is drawn in as it rests. In a list that runs across
 * shows it's in its own show's color, [art]'s, as it is on the phone; anywhere
 * else it's the page's.
 */
@Composable
internal fun tvCard(colors: ArtworkColors, art: String? = null, playing: Boolean = false): Color {
    val theirs = if (art.isNullOrBlank()) null else rememberArtworkColors(art).first
    colors.tones?.let { t ->
        return remember(t, theirs?.meshAccent, playing) {
            // The page just shows through it.
            if (playing) t.lit.copy(alpha = 0.92f) else if (theirs != null) t.cardOf(theirs.meshAccent).copy(alpha = 0.90f) else lerp(t.card, t.container, 0.34f).copy(alpha = 0.80f)
        }
    }
    LocalSea.current?.let { sea ->
        return remember(sea, (theirs ?: colors).meshAccent, playing) {
            lerp(sea.card, seaPigment((theirs ?: colors).meshAccent, dark = true).body, if (playing) 0.42f else 0.20f)
        }
    }
    val own = rowColor(theirs ?: colors)
    return if (playing) lerp(own, colors.chromeButton, 0.22f) else own
}

/** A row of Settings, which is no show's: the page's own color a step up. */
@Composable
internal fun tvPlainCard(colors: ArtworkColors): Color {
    if (colors.tones != null || LocalSea.current != null) return tvCard(colors)
    return remember(colors) {
        val hsl = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(colors.elevated.toArgb(), hsl)
        // A deep cover's is so strong that a page of them was blue on purple.
        Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceAtMost(0.32f), 0.27f)))
    }
}

/**
 * The rail's own. In Material Glass it's the phone's bar stood on end, light
 * where the page is dark as the phone's is; in Original a dark bar, with the
 * tab you're on in a lighter pill, its symbol in the accent. Sea Glass has its
 * pebbles, and none of these.
 */
@Composable
internal fun tvRailTones(accent: Color): GlassTones? {
    LocalLiquid.current?.let { return it.flipped }
    val colors = LocalTvColors.current
    if (colors == null || LocalSea.current != null) return null
    return remember(colors, accent) {
        colors.flatTones().copy(primary = Color.White.copy(alpha = 0.16f), onPrimary = accent, onContainer = Color.White.copy(alpha = 0.84f), onSurface = Color.White)
    }
}

/** A row on a panel (Up Next in the player): a shade of the panel it's on. */
@Composable
internal fun tvPanelTile(): Color = tvTones()?.tile() ?: Color.White.copy(alpha = 0.07f)

/** What a row or a card does with the remote on it: the color it turns to, and the line round it. */
@Immutable
internal data class TvLift(val fill: Color, val ring: Color, /** Whether it's a piece of glass that comes up under it. */ val glass: Boolean)

@Composable
internal fun tvLift(accent: Color): TvLift {
    tvTones()?.let { return TvLift(it.under(), Color.Transparent, glass = true) }
    val colors = LocalTvColors.current
    val sea = LocalSea.current
    return remember(colors, sea, accent) {
        when {
            colors == null -> TvLift(accent.copy(alpha = 0.22f), accent, glass = false)
            // The show's own glass comes up through the card.
            sea != null -> TvLift(lerp(sea.card, seaPigment(colors.meshAccent, dark = true).body, 0.72f), accent, glass = false)
            else -> TvLift(lerp(colors.elevated, colors.chromeButton, 0.24f), accent, glass = false)
        }
    }
}

/** [tvLift] for a row or a card in a show's own color, [own]: with the remote on it it's still that show's, only brighter. */
@Composable
internal fun tvLift(accent: Color, own: Color): TvLift {
    val page = tvLift(accent)
    val sea = LocalSea.current
    return remember(page, own, sea) {
        val solid = own.copy(alpha = 1f)
        page.copy(
            fill = when {
                page.glass -> lerp(solid, Color.White, 0.17f).copy(alpha = 0.97f)
                // As much of the show's glass in it as the page's own has.
                sea != null -> {
                    fun on(from: Float, to: Float) = (from + (to - from) * 3f).coerceIn(0f, 1f)
                    Color(on(sea.card.red, solid.red), on(sea.card.green, solid.green), on(sea.card.blue, solid.blue))
                }
                else -> lerp(solid, Color.White, 0.16f)
            }
        )
    }
}

/**
 * Original's buttons, chips and choices, in the tones Material Glass has for
 * its own, so that they behave the same (TvMaterialControl): what's chosen is
 * filled, and the ring of the one you're on stands off it. (It was drawn on
 * its edge, in the color it was filled with, and couldn't be seen.)
 */
internal fun ArtworkColors.flatTones(): GlassTones = GlassTones(
    dark = true,
    primary = accent, onPrimary = onAccent,
    container = content.copy(alpha = 0.13f), onContainer = content, button = content.copy(alpha = 0.13f), chip = content.copy(alpha = 0.13f),
    surface = background, surfaceLow = background, card = elevated, cardHigh = elevated,
    onSurface = content, onSurfaceVariant = contentVariant, outline = divider, wash = wash, lit = elevated
)

internal fun Shape.roundRect(size: Size, scope: DrawScope): RoundRect = roundRect(size, scope.layoutDirection, scope)

internal fun Shape.roundRect(
    size: Size,
    direction: androidx.compose.ui.unit.LayoutDirection,
    density: androidx.compose.ui.unit.Density
): RoundRect = when (val o = createOutline(size, direction, density)) {
    is Outline.Rounded -> o.roundRect
    is Outline.Rectangle -> RoundRect(o.rect)
    is Outline.Generic -> RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.minDimension / 2f))
}

/**
 * A control's glass. [amount]: 0 as it rests, 1 filled. [glow] brightens it
 * (a press). [lift] raises it. [ring] is the line round one that's focused
 * where filled means chosen. [visible] fades the whole piece (glass that's
 * only there on focus). All read while drawing, so focus never recomposes
 * the control.
 */
internal fun Modifier.tvGlassControl(
    shape: Shape,
    tones: GlassTones,
    amount: () -> Float,
    glow: () -> Float = { 0f },
    lift: () -> Float = { 0f },
    ring: () -> Float = { 0f },
    /** How far off the ring stands. */
    ringGap: androidx.compose.ui.unit.Dp = 4.5.dp,
    /** None of it, and it's flat: Original's. */
    light: Float = 1f,
    visible: () -> Float = { 1f }
): Modifier = this.drawWithCache {
    val at = shape.roundRect(size, layoutDirection, this)
    val quiet = tones.quiet()
    val filled = tones.filled()
    val gap = ringGap.toPx()
    val line = 2.5.dp.toPx()
    onDrawBehind {
        val v = visible().coerceIn(0f, 1f)
        val r = ring().coerceIn(0f, 1f)
        if (v > 0.001f) {
            val g = glow().coerceIn(0f, 1f)
            val body = lerp(quiet, filled, amount().coerceIn(0f, 1f))
            drawTonePiece(at, if (g > 0f) lerp(body, Color.White.copy(alpha = body.alpha), 0.18f * g) else body, soft = true, strength = v, light = light)
        }
        if (r > 0.001f) {
            val by = gap * (0.55f + 0.45f * r)
            fun grown(c: CornerRadius) = CornerRadius(c.x + by, c.y + by)
            drawRoundRect(
                tones.onSurface.copy(alpha = 0.95f * r),
                topLeft = androidx.compose.ui.geometry.Offset(at.left - by, at.top - by),
                size = Size(at.width + by * 2f, at.height + by * 2f),
                cornerRadius = grown(at.topLeftCornerRadius),
                style = Stroke(line)
            )
        }
    }
}

/**
 * [content] all in [colors], a cover's own, as the phone's player and show
 * pages are. One way in for every look, or changing it in Settings would build
 * the whole page again and leave the remote with nothing to be on.
 */
@Composable
internal fun TvCoverTones(colors: ArtworkColors, content: @Composable () -> Unit) {
    val glass = if (LocalLiquid.current == null) null else remember(colors.meshAccent, colors.foot) {
        com.glasscast.app.ui.liquid.coverTokens(dark = true, accent = colors.meshAccent, foot = colors.foot, player = true)
    }
    val scheme = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalLiquid provides glass, LocalTvColors provides colors) {
        com.glasscast.app.ui.FeltTheme(
            colorScheme = remember(glass, scheme) { if (glass == null) scheme else com.glasscast.app.ui.liquid.liquidScheme(glass) },
            content = content
        )
    }
}

/** The look's own switch, for a row to show how it's set. It's the row that's pressed. */
@Composable
internal fun TvSwitch(checked: Boolean, accent: Color) = com.glasscast.app.ui.AppSwitch(
    checked = checked,
    onCheckedChange = null,
    accent = accent,
    // Original's, in the page's color and not the app's.
    colors = androidx.compose.material3.SwitchDefaults.colors(
        checkedTrackColor = accent, checkedThumbColor = inkOn(accent), checkedBorderColor = Color.Transparent,
        uncheckedTrackColor = Color.White.copy(alpha = 0.16f), uncheckedThumbColor = Color.White.copy(alpha = 0.86f), uncheckedBorderColor = Color.Transparent
    )
)

// ------------------------------------------------------- rows and tiles

/** The room inside a tile's edge, where what comes up under it shows round its cover. */
internal val TvTilePad = 10.dp

/** Between two tiles: what's left of the usual gap once each has its own room. */
internal val TvTileGap = TvSpacing.tileGap - TvTilePad * 2

/** A grid's side margin, so a tile's cover still lines up with the page's words. */
internal val TvTileMargin = TvSpacing.overscanH - TvTilePad

/** A tile's corner, a wide card's, and the cover's inside either. */
internal val TvTileCorner = 26.dp
internal val TvCardCorner = 30.dp
internal val TvCoverCorner = 18.dp

/** Between two rows: a hair in a group, and a little more between Sea Glass's cards. */
@Composable
internal fun tvRowGap(): androidx.compose.ui.unit.Dp = if (inGroups()) 4.dp else 8.dp

/**
 * A row's corners. A list is one group, its ends round and its middles nearly
 * square, the one playing round on every corner; in Sea Glass each row is a
 * card of its own.
 */
@Composable
internal fun tvRowShape(first: Boolean, last: Boolean, playing: Boolean = false): androidx.compose.foundation.shape.RoundedCornerShape {
    if (!inGroups()) return androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    val top = if (playing || first) 26.dp else 8.dp
    val foot = if (playing || last) 26.dp else 8.dp
    return androidx.compose.foundation.shape.RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = foot, bottomStart = foot)
}

/** How dark a page goes under a menu: less under glass, which has it to show. */
@Composable
internal fun tvScrim(other: Float = 0.62f): Color = Color.Black.copy(alpha = if (tvLiquid()) 0.36f else other)

/** Fades what it draws out toward the sides given, so a cover melts into the page: each a share of its width or height. */
internal fun Modifier.meltsInto(right: Float = 0f, left: Float = 0f, foot: Float = 0f): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithCache {
        fun ramp(reverse: Boolean): Array<Pair<Float, Color>> = Array(9) { i ->
            val t = i / 8f
            val a = t * t * (3f - 2f * t)
            (if (reverse) 1f - t else t) to Color.Black.copy(alpha = a)
        }.let { if (reverse) it.reversedArray() else it }
        val w = size.width
        val h = size.height
        val masks = listOfNotNull(
            if (left > 0f) androidx.compose.ui.graphics.Brush.horizontalGradient(*ramp(false), startX = 0f, endX = w * left) else null,
            if (right > 0f) androidx.compose.ui.graphics.Brush.horizontalGradient(*ramp(true), startX = w * (1f - right), endX = w) else null,
            if (foot > 0f) androidx.compose.ui.graphics.Brush.verticalGradient(*ramp(true), startY = h * (1f - foot), endY = h) else null
        )
        onDrawWithContent {
            drawContent()
            masks.forEach { drawRect(it, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
        }
    }
