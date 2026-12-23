package com.glasscast.app.tv

import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.chromeSurface
import com.glasscast.app.ui.rememberArtworkColors
import com.glasscast.app.ui.seaBubbleOutline
import com.glasscast.app.ui.seaglass.GlassRecipe
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.Pigment
import com.glasscast.app.ui.seaglass.SeaTokens
import com.glasscast.app.ui.seaglass.clearGlass
import com.glasscast.app.ui.seaglass.seaGlass
import com.glasscast.app.ui.seaglass.seaPigment
import com.glasscast.app.ui.seaglass.seaWash

/*
 * Sea Glass on the TV.
 *
 * The TV is always dark, so Sea Glass here is the tide: the sea-green night
 * ground, washed with the cover's colors, Newsreader for type, and the
 * controls as pieces of glass. Focus on a remote has to be unmistakable from
 * across a room, so a focused piece lights up in the cover's color and grows
 * a little, and the glass is the focus: there is no ring drawn around it, so
 * the highlight is always the shape of the piece itself.
 *
 * Covers and episode cards keep their rings. They're rectangles, and a ring
 * the shape of a rectangle around one is right.
 */

/**
 * The cover's colors as the TV draws with them: in Sea Glass, the tide's
 * grounds and ink, with the cover's glass color through them; the cover's own
 * otherwise. The mesh colors stay the cover's, so the focus rings and the
 * scrubber keep its hue.
 */
@Composable
internal fun rememberTvColors(url: String): ArtworkColors {
    val (colors, _) = rememberArtworkColors(url)
    val glass = tvLiquid()
    val tokens = LocalSea.current
    return remember(colors, glass, tokens) { colors.forTv(glass, tokens) }
}

/** A cover's colors as the look that's on draws with them: Material Glass's ([glass]), Sea Glass's, or as they are. */
internal fun ArtworkColors.forTv(glass: Boolean, tokens: SeaTokens?): ArtworkColors {
    if (tokens != null) return forSea(tokens)
    if (!glass) return this
    // Material Glass: the page is the color the cover ends in, and what
    // sits on it is the cover's accent, as on the phone.
    val t = com.glasscast.app.ui.liquid.coverTones(meshAccent, foot, dark = true)
    return copy(
        background = t.surface, wash = t.wash, elevated = t.container, accent = t.primary,
        content = t.onSurface, contentVariant = t.onSurfaceVariant, divider = t.outline, card = t.card, tones = t
    )
}

internal fun ArtworkColors.forSea(tokens: SeaTokens): ArtworkColors {
    val pigment = seaPigment(meshAccent, dark = true)
    val wash = seaWash(this, pigment, tokens)
    return copy(
        background = wash.ground,
        wash = wash.ground,
        elevated = lerp(tokens.raised, pigment.body, 0.22f),
        accent = pigment.edge,
        content = tokens.ink,
        contentVariant = tokens.muted,
        divider = tokens.hairline,
        card = lerp(tokens.card, pigment.body, 0.16f)
    )
}

/** A panel's color (the side panel, the menus, the rail): the cover's dark chrome, or in Sea Glass a card of the tide tinted with its glass. */
@Composable
internal fun tvPanelColor(colors: ArtworkColors): Color {
    colors.tones?.let { return it.cardHigh }
    val tokens = LocalSea.current ?: return colors.chromeSurface
    return remember(colors, tokens) { lerp(tokens.card, seaPigment(colors.meshAccent, dark = true).body, 0.24f) }
}

private fun lerpPigment(a: Pigment, b: Pigment, t: Float): Pigment =
    if (t <= 0f) a else if (t >= 1f) b else Pigment(lerp(a.body, b.body, t), lerp(a.edge, b.edge, t), lerp(a.ink, b.ink, t))

/** A stable pebble for a label, so the same button is the same piece every time. */
internal fun glassSeed(of: String): Int = (of.hashCode() and 0x7FFF) + 1

/**
 * A TV control: a pebble of sea glass, and in the other two looks a piece of
 * Material's color ([TvMaterialControl]).
 *
 * At rest it's clear glass, tinted by the cover ([accent]); focused, it lights
 * up as the cover's glass and grows a little; pressed, it gives and glows.
 * [filled] keeps it lit (a selected option); [rest] lights it part of the way
 * at rest (play, the player's main button). [bare] leaves nothing at rest at
 * all, for rows where only the focused or selected one is glass (the rail).
 *
 * Where lit glass already means "chosen" (a row of options, the rail's
 * current tab), [focusLights] is off: focus grows the piece and brightens it
 * without changing its color, so the chosen one and the focused one never
 * look alike. [content] gets the ink to draw in.
 */
@Composable
internal fun TvGlass(
    accent: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    rest: Float = 0f,
    bare: Boolean = false,
    /** False where lit glass already means something else (the rail's current tab): focus shows clear glass. */
    focusLights: Boolean = true,
    recipe: GlassRecipe = GlassRecipe.Pebble,
    seed: Int = 1,
    corner: Float = 1f,
    grow: Float = 1.06f,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    turn: () -> Float = { 0f },
    onLongClick: (() -> Unit)? = null,
    /** Other tones than the page's (the rail's, which in Material Glass are the page's turned light). */
    glass: com.glasscast.app.ui.liquid.GlassTones? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.(ink: Color) -> Unit
) {
    val tokens = LocalSea.current
    if (tokens == null) {
        val colors = LocalTvColors.current
        // Original's are flat, in tones made of its own colors.
        val flat = remember(colors) { colors?.flatTones() }
        TvMaterialControl(
            tones = glass ?: tvTones() ?: flat ?: return, light = if (tvLiquid()) 1f else 0f,
            accent = accent, modifier = modifier, filled = filled, rest = rest, bare = bare,
            focusLights = focusLights, corner = corner, grow = grow, enabled = enabled,
            focusRequester = focusRequester, onLongClick = onLongClick, onClick = onClick, content = content
        )
        return
    }
    val lit = remember(accent) { seaPigment(accent, dark = true) }
    val clear = remember(tokens, lit) { tokens.clearGlass(lit) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val focus by animateFloatAsState(if (focused) 1f else 0f, tween(180), label = "glassFocus")
    val squash by animateFloatAsState(
        if (pressed) 0.94f else 1f,
        spring(dampingRatio = 0.8f, stiffness = 700f),
        label = "glassSquash"
    )
    // Focus that doesn't change the glass's color brightens it instead, as
    // glass tilted toward the light does.
    val glow by animateFloatAsState(
        when {
            pressed -> 1f
            focused && filled -> 0.35f
            focused && !focusLights -> 0.6f
            else -> 0f
        },
        tween(if (pressed) 90 else 260),
        label = "glassGlow"
    )
    val amount = when {
        filled -> 1f
        focusLights -> rest + (1f - rest) * focus
        else -> rest
    }
    val pigment = lerpPigment(clear, lit, amount)
    val ink = lerp(clear.ink, lit.ink, amount)
    val shows = filled || !bare

    Box(
        modifier
            .graphicsLayer {
                val s = (1f + (grow - 1f) * focus) * squash
                scaleX = s
                scaleY = s
                alpha = if (enabled) 1f else 0.4f
            }
            .then(
                if (LocalTvShown.current) Modifier else Modifier
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .tvKeepsFocus()
                    .then(if (onLongClick != null && enabled) Modifier.holdSelect(onClick, onLongClick) else Modifier)
                    .tvPress(interaction, enabled, onClick)
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = if (shows) 1f else focus }
                .seaGlass(
                    pigment = pigment,
                    recipe = recipe,
                    seed = seed,
                    corner = corner,
                    dark = true,
                    groundStrength = { 0.55f + 0.45f * focus },
                    glow = { glow },
                    turn = turn
                )
        )
        content(ink)
    }
}

/** The rail bubble's pebble: the phone's Sea Glass bubble shape, held still. */
internal object SeaBubbleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        seaBubbleOutline(path, size.width, size.height, density.density, e = 1f, cornerDp = 0f, turn = 0f)
        return Outline.Generic(path)
    }
}

/**
 * [TvGlass] in Material Glass and Original: the same states (filled when it's
 * chosen or focused, [rest] part of the way at rest, [bare] nothing until
 * focused, a ring for focus where filled already means chosen), as a piece of
 * the look's own (TvMaterial.kt), a capsule at [corner] 1.
 */
@Composable
private fun TvMaterialControl(
    tones: com.glasscast.app.ui.liquid.GlassTones,
    /** None, and it's flat. */
    light: Float,
    accent: Color,
    modifier: Modifier,
    filled: Boolean,
    rest: Float,
    bare: Boolean,
    focusLights: Boolean,
    corner: Float,
    grow: Float,
    enabled: Boolean,
    focusRequester: FocusRequester?,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit,
    content: @Composable BoxScope.(ink: Color) -> Unit
) {
    // A color of its own (Unfollow's red) in place of the cover's.
    val own = remember(tones, accent, filled) {
        if (!filled || accent.luminance() > 0.42f || accent == tones.primary) tones else tones.copy(primary = accent, onPrimary = inkOn(accent))
    }
    val shown = LocalTvShown.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    // A small bounce as it's picked up; put down, it just goes.
    val focus = animateFloatAsState(
        if (focused) 1f else 0f,
        if (focused) spring(dampingRatio = 0.62f, stiffness = 620f) else tween(120),
        label = "tvFocus"
    )
    val squash = animateFloatAsState(
        if (pressed) 0.93f else 1f,
        spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "tvPress"
    )
    val glow = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 80 else 240), label = "tvGlow")
    val ringed = filled || !focusLights
    val amountOf = {
        when {
            filled -> 1f
            focusLights -> rest + (1f - rest) * focus.value
            else -> rest
        }
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = (50f * corner.coerceIn(0f, 1f)).toInt())
    // The ink is chosen in composition only when it's filled enough to flip
    // it, not every frame of the focus animation.
    val lit by remember(filled, focusLights, rest) { androidx.compose.runtime.derivedStateOf { amountOf() > 0.5f } }
    Box(
        modifier
            .graphicsLayer {
                val s = (1f + (grow - 1f) * focus.value) * squash.value
                scaleX = s
                scaleY = s
                alpha = if (enabled) 1f else 0.4f
            }
            .then(
                if (shown) Modifier else Modifier
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .tvKeepsFocus()
                    .then(if (onLongClick != null && enabled) Modifier.holdSelect(onClick, onLongClick) else Modifier)
            )
            .tvGlassControl(
                shape = shape,
                tones = own,
                amount = amountOf,
                glow = { glow.value },
                lift = { focus.value },
                ring = { if (ringed) focus.value else 0f },
                // Where there's no room to grow (the rail), there's little for the ring either.
                ringGap = if (grow <= 1f) 2.5.dp else 4.5.dp,
                light = light,
                visible = { if (filled || !bare) 1f else focus.value }
            )
            .then(
                if (shown) Modifier else Modifier
                    .tvPress(interaction, enabled, onClick)
            ),
        contentAlignment = Alignment.Center
    ) {
        content(if (lit) own.onPrimary else own.onContainer)
    }
}
