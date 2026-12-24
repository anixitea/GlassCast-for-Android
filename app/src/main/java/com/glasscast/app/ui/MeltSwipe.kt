package com.glasscast.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.smooth
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.MeltScope
import com.glasscast.app.ui.liquid.boxOff
import com.glasscast.app.ui.liquid.edgeBetween
import com.glasscast.app.ui.liquid.halfAt
import com.glasscast.app.ui.liquid.joined
import com.glasscast.app.ui.liquid.ropeOff
import com.glasscast.app.ui.liquid.meltGlass
import com.glasscast.app.ui.scenery.CLEAR
import com.glasscast.app.ui.scenery.CardBend
import com.glasscast.app.ui.scenery.CardBlur
import com.glasscast.app.ui.scenery.LocalScenery
import com.glasscast.app.ui.scenery.cardInk
import com.glasscast.app.ui.scenery.clearCard
import com.glasscast.app.ui.scenery.clearCards
import com.glasscast.app.ui.scenery.clearOnPicture
import com.glasscast.app.ui.scenery.pathOnPicture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

/*
 * A row swiped aside (2.7.5), in every list that does something for it.
 *
 * There used to be a tile behind the row that grew and faded in as the row
 * went. Now what the swipe does comes out of the row itself, the way the skip
 * buttons come out of play: the card's edge stays where it was and stretches,
 * narrows to a neck, and at the pull that counts the neck parts. What's left
 * is a round drop in the accent with the swipe's symbol in it. That is the
 * whole of the feedback: joined, letting go does nothing; a drop on its own,
 * and it will happen. On its way home the card runs into the drop and takes
 * it back in.
 *
 * While it's pulled the card and the drop are drawn here as one path, so
 * there's no seam between them in any look (a card may be see-through, or
 * have a hairline round it), and the row leaves its own card out ([rowLook]).
 * The outline is a smooth minimum over three boxes, as in the player's glass
 * (Melt.kt), but filled as a path (MeltPath.kt): a list's cards are flat color,
 * and this has to be the same on Android 8 as on 16.
 */

/** What a swipe does: its symbol, what it's called, and the color of the drop it pulls out of the row. */
internal class SwipeAction(
    val icon: ImageVector,
    val label: String,
    val color: Color,
    val haptic: Haptic = Haptic.ToggleOn,
    val run: () -> Unit
)

/** How a row's card is filled: for the row itself, and for [MeltSwipe] while it's being pulled. */
@Immutable
internal data class RowLook(
    val fill: Color,
    val top: Dp,
    val foot: Dp = top,
    /** A second coat over the first, all of it, */
    val coat: Color = Color.Unspecified,
    /** or coming in from the cover's side, and gone by [washTo] of the way across. */
    val wash: Color = Color.Unspecified,
    val washTo: Float = 0f,
    val hairline: Color = Color.Unspecified,
    /** It's glass where there's a picture behind the page. */
    val onPicture: Boolean = false
)

internal val LocalRowPull = staticCompositionLocalOf<RowPull?> { null }

/**
 * A row's card, clipped to its corners. In a [MeltSwipe] it's told what it
 * looks like, and draws it instead for as long as the row is off its place.
 */
@Composable
internal fun Modifier.rowLook(look: RowLook): Modifier {
    val pull = LocalRowPull.current
    if (pull != null) SideEffect { pull.look = look }
    val shape = RoundedCornerShape(topStart = look.top, topEnd = look.top, bottomEnd = look.foot, bottomStart = look.foot)
    val lying = { pull == null || pull.side == 0 }
    if (look.onPicture && clearCards()) return clearOnPicture(
        LocalScenery.current ?: return this, LocalLiquid.current ?: return this, look.fill, look.top, look.foot, shown = lying
    ).clip(shape)
    val cut = clip(shape)
    return if (look.onPicture) cut.pathOnPicture(look.fill, lying, null)
    else cut.drawBehind {
        if (!lying()) return@drawBehind
        drawRect(look.fill)
        if (look.coat.isSpecified) drawRect(look.coat)
        if (look.wash.isSpecified) drawRect(Brush.horizontalGradient(0f to look.wash, look.washTo to look.wash.copy(alpha = 0f)))
        // Half of it is outside the clip.
        if (look.hairline.isSpecified) drawOutline(
            Outline.Rounded(card(Offset.Zero, size, look.top.toPx(), look.foot.toPx())), look.hairline, style = Stroke(1.5.dp.toPx())
        )
    }
}

private fun card(at: Offset, size: Size, top: Float, foot: Float) = RoundRect(
    at.x, at.y, at.x + size.width, at.y + size.height,
    CornerRadius(top), CornerRadius(top), CornerRadius(foot), CornerRadius(foot)
)

/** [look]'s coats, one over another, in [path]; the card in it is [left] along from where it lies. [first]: the fill too. */
private fun DrawScope.coats(look: RowLook, path: Path, left: Float, first: Boolean, whole: Path) {
    if (first) drawPath(path, look.fill)
    if (look.coat.isSpecified) drawPath(path, look.coat)
    if (look.wash.isSpecified) drawPath(
        path,
        Brush.horizontalGradient(0f to look.wash, look.washTo to look.wash.copy(alpha = 0f), startX = left, endX = left + size.width)
    )
    // Inside the edge, as a border is.
    if (look.hairline.isSpecified) clipPath(whole) { drawPath(whole, look.hairline, style = Stroke(1.5.dp.toPx())) }
}

/** A row being pulled: how far, which way, and whether the drop has let go. */
@Stable
internal class RowPull {
    /** How far to the right it is, in px. */
    var at by mutableFloatStateOf(0f)

    /** Which way it was pulled: 1 right, -1 left, and 0 lying in its place. */
    var side by mutableIntStateOf(0)
    var look by mutableStateOf<RowLook?>(null)

    /** The drop has let go of the card. It stays a drop until the card is home. */
    var loose by mutableStateOf(false)

    /** Far enough: let go now, and it happens. */
    var far by mutableStateOf(false)

    /** How far apart the neck's two halves have drawn, 0 to 1, and how the drop is still shaking from it. */
    var apart by mutableFloatStateOf(0f)
    var shake by mutableFloatStateOf(0f)

    /** What it did, while the card's on its way home from doing it: the row may offer the opposite by then. */
    var done by mutableStateOf<SwipeAction?>(null)

    var size = Size.Zero
    private var finger = 0f
    private var home: Job? = null
    private var parting: Job? = null
    private var shaking: Job? = null

    /** The pull that counts: 40% of the row. It was a quarter, and scrolling with a little sideways drift marked episodes played. */
    fun reach(density: Float): Float = min(size.width * 0.40f, 168f * density)

    fun grab() {
        home?.cancel()
        done = null
        finger = at
    }

    fun drag(by: Float, scope: CoroutineScope, density: Float, right: Boolean, left: Boolean, haptics: Haptics?) {
        val reach = reach(density)
        if (reach <= 0f) return
        finger = (finger + by).coerceIn(if (left) -size.width else 0f, if (right) size.width else 0f)
        val now = sign(finger).toInt()
        if (now != 0 && now != side) {
            side = now
            whole()
        }
        val out = abs(finger)
        // Past that it only gives: there's nothing further out to reach.
        val room = 84f * density
        at = side * if (out <= reach) out else reach + room * (1f - 1f / ((out - reach) * 0.55f / room + 1f))
        if (out >= reach && !far) {
            far = true
            haptics?.play(Haptic.Reach)
            if (!loose) {
                loose = true
                parting?.cancel()
                parting = scope.launch { animate(0f, 1f, animationSpec = tween(230, easing = Snap)) { v, _ -> apart = v } }
            }
            shaking?.cancel()
            // It's struck, and rings.
            shaking = scope.launch {
                animate(shake, 0f, 7f * (0.35f + 0.65f * Motion.bounce), spring(0.30f + 0.4f * (1f - Motion.bounce), 620f, 0.001f)) { v, _ -> shake = v }
            }
        } else if (far && out < reach * 0.92f) {
            far = false
            haptics?.play(Haptic.Tick)
        }
    }

    /** Let go: back it goes, by a spring that gives a little at the end where the look has any bounce. */
    fun release(scope: CoroutineScope) {
        home = scope.launch {
            animate(at, 0f, 0f, spring(1f - 0.25f * Motion.bounce, 270f, 0.4f)) { v, _ -> at = v }
            at = 0f
            side = 0
            whole()
        }
    }

    private fun whole() {
        parting?.cancel()
        shaking?.cancel()
        loose = false
        far = false
        apart = 0f
        shake = 0f
        done = null
    }

    private companion object {
        val Snap = CubicBezierEasing(0.16f, 0.55f, 0.35f, 1f)
    }
}

/**
 * [content], a row, that can be pulled aside: [right] and [left] are what
 * pulling it that way does, and null is not that way. The row always comes
 * back; if it should be gone after that, that's its list's to do.
 */
@Composable
internal fun MeltSwipe(
    right: SwipeAction?,
    left: SwipeAction?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Its pull, where that isn't a finger's: the tour shows itself how it's done. */
    pull: RowPull = remember { RowPull() },
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val density = LocalDensity.current.density
    val toRight by rememberUpdatedState(right)
    val toLeft by rememberUpdatedState(left)
    Box(
        modifier
            .onSizeChanged { pull.size = Size(it.width.toFloat(), it.height.toFloat()) }
            .draggable(
                state = rememberDraggableState { pull.drag(it, scope, density, toRight != null, toLeft != null, haptics) },
                orientation = Orientation.Horizontal,
                enabled = enabled && (right != null || left != null),
                onDragStarted = { pull.grab() },
                onDragStopped = {
                    val action = if (pull.side > 0) toRight else toLeft
                    if (pull.far && action != null) {
                        pull.done = action
                        haptics.play(action.haptic)
                        action.run()
                    }
                    pull.release(scope)
                }
            )
    ) {
        if (pull.side != 0) Drawn(pull, pull.done ?: if (pull.side > 0) right else left)
        CompositionLocalProvider(LocalRowPull provides pull) {
            Box(Modifier.offset { IntOffset(pull.at.roundToInt(), 0) }) { content() }
        }
    }
}

/** The card off its place, and what's coming out of it. */
@Composable
private fun BoxScope.Drawn(pull: RowPull, action: SwipeAction?) {
    val look = pull.look ?: return
    val symbol = action?.let { rememberVectorPainter(MaterialGlyphs.of(it.icon)) }
    val quiet = MaterialTheme.colorScheme.onSurface
    val body = remember { Body() }
    val shape: DrawScope.() -> Path = {
        body.pose(pull, look, density)
        body.trace(pull.side, size.width, density)
        body.whole
    }
    val inPlace = Modifier.matchParentSize()
    val clear = look.onPicture && clearCards()
    val scenery = LocalScenery.current
    val glass = LocalLiquid.current
    if (clear && scenery != null && glass != null) Spacer(
        // Liquid: it's one body of glass, bending the picture all the way round.
        inPlace.meltGlass(scenery.backdrop, glass.dark, blur = CardBlur, bend = CardBend, shadow = false, inPage = true) { d ->
            clearCard()
            body.pose(pull, look, d.density)
            body.glass(this, pull.side, d.size.width / d.density, look.fill, CLEAR, cardInk(glass))
        }
    ) else if (look.onPicture) Spacer(inPlace.pathOnPicture(look.fill, { true }, shape))
    Spacer(
        inPlace.drawBehind {
            val whole = shape()
            val left = pull.at.roundToInt().toFloat()
            if (look.hairline.isSpecified) {
                // A line goes round the two as one, so they have to be one.
                val one = Path.combine(PathOperation.Union, whole, whole)
                coats(look, whole, left, !look.onPicture, one)
            } else coats(look, whole, left, !look.onPicture, whole)
            if (action != null && symbol != null) drop(body, action, symbol, quiet, pull.side)
        }
    )
}

/** The color coming into the drop, and its symbol. The card is over both. */
private fun DrawScope.drop(body: Body, action: SwipeAction, symbol: Painter, quiet: Color, side: Int) {
    if (body.o <= 0f) return
    val edge = body.o * density
    fun x(dp: Float) = if (side > 0) dp * density else size.width - dp * density
    val from = if (side > 0) -40f * density else size.width - edge
    val to = if (side > 0) edge else size.width + 40f * density
    clipRect(left = from, right = to) {
        if (body.dyed > body.end - 12f) {
            // It comes in from the far end like dye, and at the card there's none.
            // (Laid over the whole drop, thin at first and then thicker, a green
            // one coming out of a pink card was gray most of the way.)
            val stops = Array(9) { i ->
                val t = i / 8f
                t to action.color.copy(alpha = action.color.alpha * body.color * (1f - smooth(0f, 1f, t)))
            }
            drawPath(body.tail, Brush.horizontalGradient(*stops, startX = x(body.dyed), endX = x(body.dyed + body.soft)))
        }
        if (body.symbol > 0f) {
            val s = 24f * density * body.scale
            val ink = lerp(quiet, inkOn(action.color), body.dark)
            translate(x(body.middle) - s / 2f, size.height / 2f - s / 2f) {
                with(symbol) { draw(Size(s, s), alpha = body.symbol, colorFilter = ColorFilter.tint(ink)) }
            }
        }
    }
}

/** What's written on a [fill]. */
private fun inkOn(fill: Color): Color = if (fill.luminance() > 0.5f) Color(0xFF16141A) else Color.White

/**
 * The outline. All of it in dp, measured from the edge the card is pulled
 * away from: 0 is where that edge lies, [o] where it is now.
 */
private class Body {
    /** The card and everything that's come out of it, and the drop by itself with as much of the neck as is its. */
    val whole = Path()
    val tail = Path()

    var o = 0f
    /** Its symbol: how much it's there, how big, where, and how far from the page's ink to what's written on the color. */
    var symbol = 0f
    var scale = 1f
    var middle = 0f
    var dark = 0f

    /** How strong its color is, how far in from the far end that has come, and how far on it takes to run out. */
    var color = 0f
    var dyed = 0f
    var soft = 1f

    private var high = 0f
    private var top = 0f
    private var foot = 0f

    // The drop: its far end, half its width and height, and its corners.
    var end = 0f
        private set
    private var hx = 0f
    private var hy = 0f
    private var round = 0f

    // The neck: half as thick as it is, and how far it has parted. And how far off each pulls on the next.
    private var neck = 0f
    private var apart = 0f
    private var pullCard = 0f
    private var pullDrop = 0f

    fun pose(pull: RowPull, look: RowLook, density: Float) {
        high = pull.size.height / density
        o = pull.at * pull.side / density
        val reach = pull.reach(density) / density
        val t = o / reach
        val r = min(27f, high * 0.37f)
        val shake = pull.shake
        // In the middle of what's open, or at the far edge of it while the card runs over it.
        val rest = max(o - 2f * r, 0f) / 2f
        val corners = smooth(0.12f, 0.42f, t)
        top = max(look.top.value, mix(look.top.value, 22f, corners))
        foot = max(look.foot.value, mix(look.foot.value, 22f, corners))
        apart = pull.apart
        if (pull.loose) {
            // Struck, it goes long and flat and back again, with a little more of it each time.
            hx = r * (1f + shake)
            hy = r * (1f - 0.55f * shake)
            end = rest - r * shake
            round = min(hx, hy)
            neck = 3.2f
            pullCard = 26f * smooth(0f, 24f, o)
            pullDrop = 24f * smooth(0f, 24f, o)
            color = if (pull.far || pull.done != null) 1f else 0.88f
            // To the end of it; and near enough to run into the card, it runs out before that.
            val near = max(1f - apart, smooth(26f, 14f, o - (end + 2f * hx)))
            soft = mix(8f, if (apart < 1f) 34f else 26f, near)
            dyed = mix(end + 2f * hx + 14f, o - soft - 2f, near)
            symbol = smooth(r, 1.9f * r, o)
            dark = 1f
            scale = 1f + 0.9f * abs(shake) + 0.06f * apart
            middle = end + hx
        } else {
            end = mix(0f, rest, smooth(0.30f, 1f, t))
            hy = mix(high / 2f, r, smooth(0.09f, 0.72f, t))
            hx = mix(max((o - end) / 2f + 14f, r), r, smooth(0.45f, 0.90f, t))
            round = mix(min(look.top.value, look.foot.value), hy, smooth(0f, 0.50f, t))
            neck = mix(hy * 0.98f, 3.2f, smooth(0.26f, 0.98f, t).pow(0.75f))
            // Never so much that they swell where they still lie edge to edge.
            pullCard = min(26f, min(high - 2f * neck, 0.9f * o))
            pullDrop = min(24f, min(high - 2f * hy, 0.9f * o))
            color = 1f
            soft = mix(26f, 34f, smooth(0.4f, 1f, t))
            dyed = min(mix(end - soft - 4f, end + 2f * r - 4f, smooth(0.20f, 0.80f, t)), o - soft - 2f)
            symbol = smooth(0.34f, 0.62f, t)
            scale = mix(0.62f, 0.96f, smooth(0.30f, 0.95f, t))
            middle = mix((end + o) / 2f, end + hx, smooth(0.35f, 0.80f, t))
            // Once the color has got as far as it.
            dark = smooth(-0.62f, -0.30f, (dyed - middle) / soft)
        }
    }

    /** How far outside it all [x], [y] is; [y] from the middle of the row, [corner] the card's. */
    private fun field(x: Float, y: Float, corner: Float): Float {
        val wide = 200f
        var card = boxOff(x, y, o + wide, wide, high / 2f, corner)
        var drop = boxOff(x, y, end + hx, hx, hy, round)
        val inside = o + corner + 30f
        if (apart <= 0f) {
            card = joined(card, ropeOff(x, y, end + max(hx, neck + 1f), inside, neck), pullCard)
        } else if (apart < 1f) {
            // Parted, each half runs home into its own.
            val a = end + 2f * hx
            val cut = a + (o - a) * 0.55f
            drop = joined(drop, ropeOff(x, y, end + hx, mix(cut - neck, a - neck - 5f, apart), neck), pullDrop)
            card = joined(card, ropeOff(x, y, mix(cut + neck, o + neck + 5f, apart), inside, neck), pullCard)
            // They're two by now, unless the card has come right up to it.
            return joined(card, drop, pullDrop * smooth(20f, 6f, o - a))
        }
        return joined(card, drop, pullDrop)
    }

    /** Half as high as it is at [x], above or below the middle. */
    private fun half(x: Float, corner: Float): Float = halfAt(x, high / 2f) { a, b -> field(a, b, corner) }

    private fun cross(outside: Float, inside: Float): Float = edgeBetween(outside, inside) { a, b -> field(a, b, top) }

    /** The same out of pieces of glass (Melt.kt), which join by the same rule. */
    fun glass(to: MeltScope, side: Int, width: Float, fill: Color, strength: Float, ink: Color) {
        val mid = high / 2f
        fun box(x: Float, w: Float, h: Float, color: Color, much: Float, pull: Float, up: Float, down: Float, plain: Boolean) = to.piece(
            if (side > 0) x else width - x - w, mid - h / 2f, w, h, color, much, ink, plain = plain, pull = pull,
            topStart = up, topEnd = up, bottomEnd = down, bottomStart = down
        )
        fun rope(from: Float, until: Float, pull: Float) {
            if (until > from) to.thread(if (side > 0) from else width - from, mid, if (side > 0) until else width - until, mid, neck, pull)
        }
        val inside = o + max(top, foot) + 30f
        // The card first, and what's joined to it; the drop, which has its color on top of the glass's own (drop).
        box(o, width, high, fill, strength, 0f, top, foot, false)
        if (o <= 0.25f) return
        if (apart <= 0f) {
            rope(end + max(hx, neck + 1f), inside, pullCard)
            box(end, hx * 2f, hy * 2f, fill, strength, pullDrop, round, round, true)
            return
        }
        val a = end + 2f * hx
        val cut = a + (o - a) * 0.55f
        if (apart < 1f) rope(mix(cut + neck, o + neck + 5f, apart), inside, pullCard)
        box(end, hx * 2f, hy * 2f, fill, strength, if (apart < 1f) pullDrop * smooth(20f, 6f, o - a) else pullDrop, round, round, true)
        if (apart < 1f) rope(end + hx, mix(cut - neck, a - neck - 5f, apart), pullDrop)
    }

    /** Both paths, from the pose, as they are on the screen. */
    fun trace(side: Int, width: Float, density: Float) {
        whole.rewind()
        tail.rewind()
        val left = (o * side * density).roundToInt().toFloat()
        val card = card(Offset(left, 0f), Size(width, high * density), top * density, foot * density)
        // The same way round as the rest, or where they overlap there'd be a hole.
        whole.addRoundRect(card, if (side > 0) Path.Direction.Clockwise else Path.Direction.CounterClockwise)
        if (o <= 0.25f) return
        val to = o + max(top, foot) + 1f
        val from = end - 10f
        var was = from
        var open = Float.NaN
        var pieces = 0
        val steps = 44
        for (i in 1..steps) {
            val x = from + (to - from) * i / steps
            val filled = field(x, 0f, top) <= 0f
            if (filled && open.isNaN()) open = cross(was, x)
            else if (!filled && !open.isNaN()) {
                piece(open, cross(x, was), true, side, width, density, pieces++ == 0)
                open = Float.NaN
            }
            was = x
        }
        // Parted, what's left of the neck on the card's side is the card's.
        if (!open.isNaN()) piece(open, to, false, side, width, density, pieces == 0)
    }

    /** A piece of it from [a] to [b], round at its far end and, if it's [closed], at the other. */
    private fun piece(a: Float, b: Float, closed: Boolean, side: Int, width: Float, density: Float, drop: Boolean) {
        val n = 46
        fun at(i: Int): Float {
            val u = i / n.toFloat()
            return a + (b - a) * if (closed) 0.5f - 0.5f * cos(PI.toFloat() * u) else 1f - cos(PI.toFloat() / 2f * u)
        }
        fun px(x: Float) = if (side > 0) x * density else width - x * density
        val mid = high / 2f
        val piece = Path()
        piece.moveTo(px(a), mid * density)
        for (i in 1 until n) piece.lineTo(px(at(i)), (mid - half(at(i), top)) * density)
        piece.lineTo(px(b), (mid - if (closed) 0f else half(b, top)) * density)
        if (!closed) piece.lineTo(px(b), (mid + half(b, foot)) * density)
        for (i in n - 1 downTo 1) piece.lineTo(px(at(i)), (mid + half(at(i), foot)) * density)
        piece.close()
        whole.addPath(piece)
        if (drop) tail.addPath(piece)
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
}
