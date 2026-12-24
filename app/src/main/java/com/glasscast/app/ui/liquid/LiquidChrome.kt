package com.glasscast.app.ui.liquid

import com.glasscast.app.data.art
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.ui.Artwork
import com.glasscast.app.ui.FlightClip
import com.glasscast.app.ui.GlassTab
import com.glasscast.app.ui.TabStrip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import com.glasscast.app.ui.Haptic
import com.glasscast.app.ui.LocalPlayerScope
import com.glasscast.app.ui.MiniArtKey
import com.glasscast.app.ui.MiniArtShape
import com.glasscast.app.ui.MiniHome
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import com.glasscast.app.ui.rememberHaptics
import com.glasscast.app.ui.sharedArtwork
import kotlin.math.roundToInt

/** The bar (and the bubble, which matches it), the mini player above it, and the gap between them. */
internal val LiquidBarHeight = 62.dp
internal val LiquidAccessoryHeight = 68.dp
internal val LiquidGap = 8.dp
private val LiquidSide = 14.dp

/**
 * Material Glass's floating chrome (the code calls the look Liquid; see
 * Liquid.kt): a capsule of glass with every tab in it, Search included,
 * the mini player riding above it as the bar's accessory.
 *
 * Scrolling down a page, as in the Original look, the mini player becomes a
 * bubble beside the bar and the bar narrows to make room for it, its names
 * folding away to icons. Scrolling back up brings the mini player back
 * above. With nothing playing nothing changes. [minimize] (0 out, 1
 * bubble) is read only while placing and drawing, so the whole morph is
 * layout and paint; nothing recomposes for it.
 *
 * They're two separate pieces of glass, and never touch: the bar has given
 * up its end before the bubble gets there. (They were one melting body at
 * first, and the mini player reached for the bar on its way past.)
 *
 * [dark] is the glass's own appearance, the opposite of the page it's over:
 * dark on a light page, pale on a dark one, so it always stands off it (see
 * GlassCastRoot).
 */
@Composable
fun LiquidChrome(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    minimize: State<Float>,
    minimized: Boolean,
    dark: Boolean,
    hasAccessory: Boolean,
    accessory: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalLiquid.current ?: return
    val backdrop = LocalLiquidBackdrop.current
    val tones = t.tones(dark)
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            // The strip's own touches: a tap beside or between the glass
            // shouldn't open whatever is on the page behind it.
            Box(Modifier.pointerInput(Unit) {})
            LiquidTabBar(
                tabs = tabs,
                selected = selected,
                onSelect = onSelect,
                compact = minimized && hasAccessory,
                tones = tones,
                backdrop = backdrop
            )
            Box { if (hasAccessory) accessory() }
        }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val g = chromeGeometry(width / density, minimize.value, hasAccessory)
        fun px(v: Float) = (v * density).roundToInt()
        val height = px(g.height)
        val bar = measurables[1].measure(Constraints.fixed(px(g.barW).coerceAtLeast(1), px(LiquidBarHeight.value)))
        val acc = if (hasAccessory) {
            measurables[2].measure(Constraints.fixed(px(g.accW).coerceAtLeast(1), px(g.accH).coerceAtLeast(1)))
        } else {
            null
        }
        val top = if (hasAccessory) px(minOf(g.accY, g.barY)).coerceIn(0, height) else px(g.barY)
        val guard = measurables[0].measure(Constraints.fixed(width, height - top))
        layout(width, height) {
            guard.place(0, top)
            bar.place(px(g.barX), px(g.barY))
            acc?.place(px(g.accX), px(g.accY))
        }
    }
}

/** Where the bar and the mini player are, in dp, at [minimize] (which springs a little past both ends). */
internal class ChromeGeometry(
    val height: Float,
    val barX: Float, val barY: Float, val barW: Float,
    val accX: Float, val accY: Float, val accW: Float, val accH: Float,
    val corner: Float
)

/**
 * The mini player draws in toward its right end until it's round, then rolls
 * down into the place beside the bar, its edge scalloping as it goes; on the
 * way back it rolls up and opens out. The bar gives up its end over the
 * first half, before the bubble arrives.
 */
internal fun chromeGeometry(width: Float, minimize: Float, hasAccessory: Boolean): ChromeGeometry {
    val side = LiquidSide.value
    val barH = LiquidBarHeight.value
    val accFull = LiquidAccessoryHeight.value
    val gap = LiquidGap.value
    val fullW = (width - side * 2f).coerceAtLeast(barH * 2f)
    if (!hasAccessory) return ChromeGeometry(barH, side, 0f, fullW, 0f, 0f, 0f, 0f, 0f)
    val m = minimize.coerceIn(-0.1f, 1.12f)
    val a = liquidSlide(m)
    val b = liquidDrop(m)
    val barY = gap + accFull
    val barW = fullW - (barH + gap) * smooth(0f, 0.52f, m)
    // Landing, it squashes a little on the spring and comes back; opening out, the card does.
    val over = (m - 1f).coerceAtLeast(0f)
    val under = (-m).coerceAtLeast(0f)
    val accH = accFull + (barH - accFull) * b - barH * over * 0.9f + accFull * under * 0.5f
    val accW = fullW + (accFull - fullW) * a + (barH - accFull) * b + barH * over * 0.7f
    return ChromeGeometry(
        height = barH + gap + accFull,
        barX = side, barY = barY, barW = barW,
        accX = width - side - accW + barH * over * 0.35f, accY = barY * b + barH * over * 0.9f - accFull * under * 0.5f, accW = accW, accH = accH,
        // The Original card's corner at full width, round once it's a bubble.
        corner = LiquidMiniCorner.value + (accH / 2f - LiquidMiniCorner.value) * a
    )
}

/** The bubble's two moves: drawing in to the right over the first half, dropping over the rest. */
internal fun liquidSlide(m: Float) = smooth(0f, 0.56f, m)
internal fun liquidDrop(m: Float) = smooth(0.44f, 1f, m)

/** How much of a cookie its edge is: none until it's round. */
private fun liquidCookie(m: Float) = smooth(0.52f, 0.92f, m)

/** It rolls a lobe and a half on its way down, and back again on its way up. */
private fun liquidRoll(m: Float) = (1f - liquidDrop(m)) * -1.5f * (2f * Math.PI.toFloat() / 7f)

/** How tall the chrome stands over the page when it's fully out. */
internal fun liquidChromeHeight(withAccessory: Boolean) =
    LiquidBarHeight + if (withAccessory) LiquidGap + LiquidAccessoryHeight else 0.dp

/** How tall it stands with the mini player as the bubble: the bar's row. */
internal val LiquidChromeMinimizedHeight = LiquidBarHeight

@Composable
private fun LiquidTabBar(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    compact: Boolean,
    tones: GlassTones,
    backdrop: LiquidBackdrop?
) {
    val soft = softPieces
    Box(
        Modifier
            .fillMaxSize()
            .meltGlass(backdrop, tones.dark, blur = GlassFinish.barBlur) { d ->
                piece(0f, 0f, d.size.width / d.density, d.size.height / d.density, tones.container, GlassFinish.Color, tones.onContainer)
            }
            .clip(CircleShape)
            .padding(7.dp)
    ) {
        // The tabs, as every look's bar lays them out (TabStrip): icons, and
        // the one you're on widened to show its whole name beside its icon,
        // folded to icons alone while the bubble shares the row.
        TabStrip(
            tabs = tabs,
            selectedIndex = selected,
            onTabSelected = onSelect,
            compact = compact,
            ink = { tones.onContainer },
            selectedInk = { tones.onPrimary },
            restAlpha = 1f,
            // The selection: Material's filled shape, with a little of the bar's own light on its edge.
            drawPill = { x, w ->
                drawTonePiece(androidx.compose.ui.geometry.RoundRect(x, 0f, x + w, size.height, CornerRadius(size.height / 2f)), tones.filled(), soft, light = 0.6f)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * What's on the mini player beside its cover: the episode and its show, the
 * line, and play. By itself, so the player can put it on as it closes and
 * land as the mini player (see MiniHome.tones).
 */
@Composable
internal fun LiquidMiniWords(
    title: String,
    show: String,
    progress: Float,
    isPlaying: Boolean,
    waveLine: Boolean,
    loading: Boolean,
    tones: GlassTones,
    modifier: Modifier = Modifier,
    /** How much further right than its place the cover still reaches; the words start that much later. */
    clearOf: (() -> Float)? = null,
    /** What the wave's height follows; null for an even one. */
    voice: (() -> Float)? = Speaking,
    /** It's the app's own mini player, and says where each of these is ([MiniHome]). */
    home: Boolean = false,
    /** Only what stays behind on the way to the player: the show. The rest goes along, and is the player's own by then. */
    rest: Boolean = false,
    onPlayPause: () -> Unit = {}
) {
    fun Modifier.said(tell: (androidx.compose.ui.geometry.Rect) -> Unit) = if (!home) this else with(MiniHome) { told(tell) }
    Row(
        modifier.padding(start = LiquidArtInset + LiquidArt + 14.dp, end = LiquidArtInset),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier
                .weight(1f)
                .then(
                    if (clearOf == null) Modifier else Modifier
                        .graphicsLayer { translationX = clearOf() }
                        .drawWithContent { clipRect(right = size.width - clearOf()) { this@drawWithContent.drawContent() } }
                )
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (rest) Color.Transparent else tones.onContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.said { MiniHome.title = it }
            )
            Text(
                text = show,
                style = MaterialTheme.typography.bodySmall,
                color = tones.onContainer.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(5.dp))
            if (rest) Spacer(Modifier.height(8.dp)) else com.glasscast.app.ui.WavySlider(
                progress = progress,
                playing = isPlaying && waveLine,
                color = tones.primary,
                enabled = false,
                height = 8.dp,
                amplitude = 1.8.dp,
                wavelength = 18.dp,
                strokeWidth = 2.6.dp,
                showThumb = false,
                loading = loading,
                frameRate = 30,
                voice = voice,
                modifier = Modifier.said { MiniHome.line = it }
            )
        }
        Spacer(Modifier.width(12.dp))
        if (rest) Spacer(Modifier.width(48.dp)) else Box(Modifier.said { MiniHome.play = it }) {
            com.glasscast.app.ui.MiniPlayButton(
                isPlaying = isPlaying,
                fill = tones.filled(),
                tint = tones.onPrimary,
                onClick = onPlayPause
            )
        }
    }
}

/**
 * The mini player: the Original look's card, in glass. The same size, corner,
 * cover, type and play button, and the same wave running with the voice (a
 * plain line with Wave Line off).
 *
 * As the bar minimizes it becomes the bubble: the card draws in, everything
 * but the cover fades, and it rolls down beside the bar with its edge
 * scalloping into Material's seven-sided cookie. The cover, the glass round
 * it and the time running between them all have that same edge, and it turns
 * slowly while something's playing. One element all the way, so the morph is
 * layout and paint ([minimize]).
 */
@Composable
fun LiquidAccessory(
    episode: Episode,
    feed: Feed?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    minimize: State<Float>,
    dark: Boolean,
    waveLine: Boolean,
    /** Waiting for the audio: the wave snakes along the line until it's here. */
    loading: Boolean = false,
    onPlayPause: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) = LiquidMini(
    title = episode.title,
    show = feed?.title.orEmpty(),
    progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
    isPlaying = isPlaying,
    minimize = minimize,
    dark = dark,
    waveLine = waveLine,
    loading = loading,
    onPlayPause = onPlayPause,
    onOpen = onOpen,
    modifier = modifier
) {
    Artwork(
        url = episode.art(feed),
        sizeDp = LiquidArt,
        corner = 0.dp,
        fill = true,
        modifier = Modifier.sharedArtwork(MiniArtKey, LocalPlayerScope.current, clip = FlightClip)
    )
}

/** The mini player itself, whatever its [cover] is drawn from: the welcome tour has one with a cover of its own. */
@Composable
internal fun LiquidMini(
    title: String,
    show: String,
    progress: Float,
    isPlaying: Boolean,
    minimize: State<Float>,
    dark: Boolean,
    waveLine: Boolean,
    loading: Boolean,
    onPlayPause: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** False for a picture of one: the player closes back onto the app's own. */
    home: Boolean = true,
    cover: @Composable () -> Unit
) {
    val t = LocalLiquid.current ?: return
    val haptics = rememberHaptics()
    val backdrop = LocalLiquidBackdrop.current
    val tones = t.tones(dark)
    val ink = tones.onContainer
    // The card's words and buttons are there only while the card is.
    val open by remember { derivedStateOf { minimize.value < 0.35f } }
    val landed by remember { derivedStateOf { minimize.value > 0.97f } }
    val spin = com.glasscast.app.ui.rememberFrameClock(running = isPlaying && landed, fps = 30)
    fun turn() = liquidRoll(minimize.value) + spin.value / 3.2f * (2f * Math.PI.toFloat() / 7f)
    val edge = remember { androidx.compose.ui.graphics.Path() }
    val clip = remember { androidx.compose.ui.graphics.Path() }
    val arc = remember { androidx.compose.ui.graphics.Path() }
    val measure = remember { androidx.compose.ui.graphics.PathMeasure() }
    val titleSp = MaterialTheme.typography.titleSmall.fontSize.value
    if (home) SideEffect {
        MiniArtShape.sea = false
        MiniArtShape.seven = true
        // Glass: the closing player fades into it rather than landing on it,
        // having turned to about the color the page gives it.
        MiniHome.color = lerp(backdrop?.ground ?: tones.surface, tones.container, 0.76f)
        MiniHome.solid = false
        MiniHome.tones = tones
        MiniHome.page = backdrop
        // Over the name in the player, and under it here: it doesn't go along.
        MiniHome.show = null
        MiniHome.ink = tones.onContainer
        MiniHome.accent = tones.primary
        MiniHome.fill = tones.filled()
        MiniHome.glyph = tones.onPrimary
        MiniHome.titleSp = titleSp
    }

    Box(
        modifier
            .fillMaxSize()
            // Where the player closes on (see MiniHome).
            .onGloballyPositioned {
                if (!home) return@onGloballyPositioned
                val b = it.boundsInRoot()
                MiniHome.card = b
                MiniHome.corner = if (minimize.value > 0.5f) minOf(b.width, b.height) / 2f else b.height * LiquidMiniCorner.value / LiquidAccessoryHeight.value
            }
            .meltGlass(backdrop, dark, blur = GlassFinish.miniBlur) { d ->
                val m = minimize.value
                val w = d.size.width / d.density
                val h = d.size.height / d.density
                piece(
                    0f, 0f, w, h, tones.container, GlassFinish.Color, ink,
                    corner = LiquidMiniCorner.value + (h / 2f - LiquidMiniCorner.value) * liquidSlide(m)
                )
                cookie(liquidCookie(m), turn())
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptics.play(Haptic.Expand)
                onOpen()
            }
            // The bubble's ring: the time, along the same edge.
            .drawWithContent {
                drawContent()
                val k = smooth(0.82f, 1f, minimize.value)
                if (k > 0f) {
                    val stroke = LiquidRing.toPx()
                    edge.reset()
                    com.glasscast.app.ui.cookie7Path(edge, size.width / 2f, size.height / 2f, size.minDimension / 2f, inset = 4.2.dp.toPx(), turn = turn())
                    drawPath(edge, ink.copy(alpha = 0.18f * k), style = Stroke(stroke))
                    if (progress > 0.001f) {
                        measure.setPath(edge, true)
                        arc.reset()
                        measure.getSegment(0f, measure.length * progress, arc, true)
                        drawPath(arc, tones.primary.copy(alpha = k), style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                }
            }
    ) {
        // The card's contents, beside where the cover sits. They go first.
        if (open) LiquidMiniWords(
            title = title,
            show = show,
            progress = progress,
            isPlaying = isPlaying,
            waveLine = waveLine,
            loading = loading,
            tones = tones,
            voice = if (home) Speaking else null,
            home = home,
            onPlayPause = {
                haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                onPlayPause()
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = minimize.value.coerceIn(0f, 1f)
                    alpha = (1f - p / 0.28f).coerceIn(0f, 1f)
                    translationX = p * 40.dp.toPx()
                }
        )

        // The cover: at the card's start, then the middle of the bubble, the
        // same size in both. Rounded square to circle to cookie, one outline
        // inside the glass's.
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val side = LiquidArt.roundToPx()
                    val p = measurable.measure(Constraints.fixed(side, side))
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val fromX = LiquidArtInset.toPx()
                    val toX = (w - side) / 2f
                    val a = liquidSlide(minimize.value)
                    layout(w, h) {
                        p.place((fromX + (toX - fromX) * a).roundToInt(), (h - side) / 2)
                    }
                }
                .onGloballyPositioned { if (home) MiniHome.art = it.boundsInRoot() }
                .drawWithContent {
                    val m = minimize.value
                    val k = liquidCookie(m)
                    val round = LiquidArtCorner + (0.5f - LiquidArtCorner) * liquidSlide(m)
                    // The flight back from the player lands on this shape.
                    if (home) {
                        MiniArtShape.roundness = round
                        MiniArtShape.bubble = if (k >= 1f) 1f else 0f
                        MiniArtShape.rotation = turn()
                    }
                    clip.reset()
                    if (k > 0f) {
                        com.glasscast.app.ui.cookie7Path(
                            clip, size.width / 2f, size.height / 2f, size.width / 2f + LiquidArtMargin.toPx(),
                            inset = LiquidArtMargin.toPx(), turn = turn(), k = k
                        )
                    } else {
                        clip.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.width * round)))
                    }
                    clipPath(clip) { this@drawWithContent.drawContent() }
                }
        ) { cover() }
    }
}

/** How loud what's playing is, for the wave to follow. */
private val Speaking: () -> Float = { com.glasscast.app.player.VoiceLevel.current() }

/** The mini player's measures, which are the Original card's: its corner, its cover, and the cover's margin and corner. */
private val LiquidMiniCorner = 30.dp
private val LiquidArt = 48.dp
private val LiquidArtInset = 10.dp
private const val LiquidArtCorner = 12f / 48f

/** In the bubble: how far the cover's edge is inside the glass's, and the time's line between them. */
private val LiquidArtMargin = 7.dp
private val LiquidRing = 3.dp

/**
 * The accent, moved just far enough toward white (on dark glass) or black
 * (on light glass) to read as a label there. A dark red on a dark bar sank;
 * a pale yellow on a light one vanished.
 */
fun legibleAccent(accent: Color, dark: Boolean): Color {
    val target = if (dark) Color.White else Color.Black
    var k = 0f
    var c = accent
    while (k <= 0.8f) {
        c = lerp(accent, target, k)
        val l = c.luminance()
        if ((dark && l >= 0.30f) || (!dark && l <= 0.20f)) return c
        k += 0.05f
    }
    return c
}
