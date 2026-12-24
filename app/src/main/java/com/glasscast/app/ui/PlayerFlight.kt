package com.glasscast.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import com.glasscast.app.ui.liquid.GlassFinish
import com.glasscast.app.ui.liquid.GlassTones
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.meltGlass
import com.glasscast.app.ui.liquid.smooth
import kotlin.math.hypot
import kotlin.math.roundToInt

/*
 * The mini player becoming the player (2.7.5), and back.
 *
 * It's the same four things all the way: the cover, the episode's name, the
 * line and play go from where the mini player has them to where the player
 * does, growing as they go, and everything else comes in around them. (They
 * faded out in one corner and others faded in at the other end of the screen,
 * and for a tenth of a second in between there was a blank card.)
 *
 * What they're on is the mini player's own glass, getting bigger, with the
 * page still seen through it, until the cover's colors run out over it from
 * under the cover. (It turned to a flat slab of the bar's color, and the
 * player's came up through that: a red one through a blue one, by way of mud.)
 * In the other looks it's the card's color, and the same.
 *
 * All of it goes by one number, how far the player is on its way to the mini
 * player, read while placing and drawing: nothing recomposes for it.
 */
@Stable
internal class Flight(
    /** 0 in the player, 1 on the mini player. */
    val release: () -> Float,
    /** Where something is that's at the first of these in the player and at the second on the mini player, going by [release]. In the player's own coordinates. */
    private val between: (Offset, Offset) -> Offset,
    /** Where the mini player says something is, in the player's coordinates; null if it's not there to go to. */
    private val there: (Rect?) -> Rect?,
    /** How much further down than that the words are, the name being at the first of these in the player and at the second there: the cover's on its way across the card, and they stay under it. */
    private val under: (Offset, Offset) -> Float,
    /** How far down the card something is, that would be this far down it and wants so much room below its middle. */
    private val within: (Float, Float) -> Float
) {
    /** What the controls are laid out in, and their places given in. */
    var sheet: LayoutCoordinates? = null

    /** Where the block of words is laid out in the player, and in it how far down the name starts (the show's over it, or not) and how tall it is. Known as soon as they're measured, before anything's placed. */
    var block: Offset = Offset.Zero
    var over: Float = 0f
    var tall: Float = 0f

    /** Where the name's left end and its middle are, in the player. */
    val name: Offset get() = block + Offset(0f, over + tall / 2f)

    /** Whether they go along: not to the bubble, which has only the cover, or to a mini player that hasn't been seen. */
    fun on(): Boolean = there(MiniHome.title) != null && there(MiniHome.line) != null && there(MiniHome.play) != null

    /** How far along they are; 0 where they don't go. */
    fun along(): Float {
        val r = release()
        return if (r > 0f && on()) r.coerceAtMost(1f) else 0f
    }

    fun title(): Rect? = there(MiniHome.title)?.let { t -> there(MiniHome.line)?.let { Rect(t.left, t.top, it.right, t.bottom) } }
    fun show(): Rect? = there(MiniHome.show)?.let { t -> there(MiniHome.line)?.let { Rect(t.left, t.top, it.right, t.bottom) } }
    fun line(): Rect? = there(MiniHome.line)
    fun play(): Rect? = there(MiniHome.play)

    /** Where something is by now that's at [here] in the player and at [to] on the mini player, with [room] below its middle there. */
    fun at(here: Offset, to: Offset, room: Float): Offset = between(here, to).let { it.copy(y = within(it.y, room)) }

    /** The same for the words and the line under them, all of them as far down as the cover puts the name. */
    fun words(here: Offset, to: Offset, room: Float): Offset {
        val name = title()?.centerLeft
        val it = between(here, to)
        return it.copy(y = within(it.y + if (name == null) 0f else under(this.name, name), room))
    }

    fun name(to: Offset): Offset = words(name, to, below(to))
    fun line(here: Offset, to: Offset): Offset = words(here, to, below(to))

    /** How much there is of the mini player under this place on it. */
    private fun below(to: Offset): Float = (MiniHome.card?.let { there(it) }?.bottom ?: to.y) - to.y

    /** How far the line is from its place in the player, which is at [here]: what's round it keeps to it. */
    fun off(here: Offset): Offset = if (along() <= 0f) Offset.Zero else line()?.let { line(here, it.centerLeft) - here } ?: Offset.Zero

    /** Its color on the way, from [here] to the mini player's. */
    fun color(here: Color, to: Color): Color {
        val r = along()
        return if (r <= 0f || to == Color.Unspecified) here else androidx.compose.ui.graphics.lerp(here, to, miniShare(r))
    }

    /**
     * And of what's written on the card itself. The cover's colors that run
     * out behind it are dark, or soon are: light ink is there to meet them,
     * and dark ink waits until the page's own pale color is behind it.
     */
    fun ink(here: Color, to: Color): Color {
        val r = along()
        if (r <= 0f || to == Color.Unspecified) return here
        val k = if (here.luminance() > 0.5f) smooth(0.50f, 0.74f, r) else smooth(0.10f, 0.27f, r)
        return androidx.compose.ui.graphics.lerp(here, to, k)
    }

    /** Everything that isn't on the mini player: gone soon after it starts, and there again last. */
    fun rest(): Float {
        val r = along()
        return if (r <= 0f) 1f else (1f - r / 0.32f).coerceIn(0f, 1f)
    }
}

/** The name's own length on the way: as it shrinks to [end] of its size, it gets as long as there's room for there. */
internal fun Modifier.lengthens(flight: Flight, end: Float): Modifier = layout { measurable, constraints ->
    val r = flight.along()
    val goal = if (r > 0f) flight.title() else null
    val wide = if (goal == null || !constraints.hasBoundedWidth) constraints.maxWidth
    else (constraints.maxWidth + (goal.width / end - constraints.maxWidth) * r).roundToInt().coerceAtLeast(1)
    val it = measurable.measure(constraints.copy(minWidth = 0, maxWidth = wide))
    flight.tall = it.height.toFloat()
    layout(if (constraints.hasBoundedWidth) constraints.maxWidth else it.width, it.height) { it.place(0, 0) }
}

/**
 * The line, which goes along: laid out in its place in the player, or
 * somewhere on the way [to] the mini player's, where it's [end] of its size.
 * As it shrinks it gets as long as there's room for there.
 */
@Composable
internal fun Modifier.flies(flight: Flight, end: Float, to: () -> Rect?): Modifier {
    val own = remember { arrayOf(Offset.Zero) }
    return this
        .onPlaced { me -> flight.sheet?.takeIf { it.isAttached }?.let { own[0] = it.localPositionOf(me, Offset.Zero) } }
        .layout { measurable, constraints ->
            val r = flight.along()
            val goal = if (r > 0f) to() else null
            if (goal == null || !constraints.hasBoundedWidth) {
                val it = measurable.measure(constraints)
                return@layout layout(it.width, it.height) { it.place(0, 0) }
            }
            val wide = constraints.maxWidth + (goal.width / end - constraints.maxWidth) * r
            val it = measurable.measure(constraints.copy(minWidth = 0, maxWidth = wide.roundToInt().coerceAtLeast(1)))
            val k = 1f + (end - 1f) * r
            layout(constraints.maxWidth, it.height) {
                it.placeWithLayer(0, 0) {
                    // By its left end and its middle, which is how it stands on a line of type.
                    val now = flight.line(own[0] + Offset(0f, it.height / 2f), goal.centerLeft)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = k
                    scaleY = k
                    translationX = now.x - own[0].x
                    translationY = now.y - own[0].y - it.height / 2f
                }
            }
        }
}

/** Tells how tall this is once it's measured, before anything's placed by it. */
internal fun Modifier.tallAs(tell: (Float) -> Unit): Modifier = layout { measurable, constraints ->
    val it = measurable.measure(constraints)
    tell(it.height.toFloat())
    layout(it.width, it.height) { it.place(0, 0) }
}

/** What this draws, in [ink] instead of its own color. Null, and it's as it is. Read while drawing. */
internal fun Modifier.inked(ink: () -> Color?): Modifier = this
    .graphicsLayer { compositingStrategy = if (ink() != null) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        ink()?.let { drawRect(it, blendMode = BlendMode.SrcIn) }
    }

/** How much of a thing's color is the mini player's, [r] of the way to it: the cover's have reached the far side of the card by the time it's none. */
internal fun miniShare(r: Float): Float = smooth(0.42f, 0.82f, r)

/**
 * The cover's colors running out from under it over the card, [r] of the way
 * to the mini player: all [over] where they haven't got to yet, and nothing
 * where they have.
 */
private fun running(on: Rect, cover: Rect, r: Float, over: Color, gone: Boolean): Brush {
    // From behind the cover, to past the card's far corner.
    val far = hypot(maxOf(on.right - cover.center.x, cover.center.x - on.left), on.bottom - cover.center.y)
    val under = cover.minDimension * 0.42f
    val reach = under + (far * 1.55f - under) * (1f - smooth(0.16f, 0.95f, r))
    fun a(k: Float) = over.copy(alpha = over.alpha * if (gone) k else 1f - k)
    return Brush.radialGradient(
        0f to a(1f), 0.50f to a(1f), 0.68f to a(0.72f), 0.85f to a(0.26f), 1f to a(0f),
        center = cover.center, radius = reach.coerceAtLeast(1f)
    )
}

/** The card's own [face] for the looks that have one, with the cover's colors running out over it. */
internal fun DrawScope.drawRunning(face: Color, on: Rect, cover: Rect, r: Float) {
    if (r > 0.10f) drawRect(running(on, cover, r, face, gone = false))
}

/**
 * Material Glass: the mini player's glass, as big as the card has got, over
 * the player's own picture, which is where the colors come from.
 */
@Composable
internal fun GlassFace(
    page: LiquidBackdrop?,
    tones: GlassTones,
    /** How far it is on its way to the mini player, or 0 where it isn't this that it lands on. */
    release: () -> Float,
    /** The card and the cover in it, in px, and how round it is. */
    card: () -> Rect,
    cover: () -> Rect,
    corner: () -> Float,
    /** Where this is on the screen: the card's carried by a layer, which its glass can't tell. */
    place: () -> Offset
) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                val r = release()
                if (r <= 0.10f) return@drawWithContent
                drawContent()
                drawRect(running(card(), cover(), r, Color.Black, gone = true), blendMode = BlendMode.DstOut)
            }
            .meltGlass(page, tones.dark, blur = GlassFinish.miniBlur, shadow = false, place = place) { d ->
                if (release() <= 0.10f) return@meltGlass
                val on = card()
                val k = 1f / d.density
                piece(on.left * k, on.top * k, on.width * k, on.height * k, tones.container, GlassFinish.Color, tones.onContainer, corner = corner() * k)
            }
    )
}
