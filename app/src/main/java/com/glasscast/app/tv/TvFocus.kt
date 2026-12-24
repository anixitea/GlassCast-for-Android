package com.glasscast.app.tv

import kotlinx.coroutines.CoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.drawTonePiece
import com.glasscast.app.ui.scenery.SceneryState
import com.glasscast.app.ui.scenery.frost
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The focus vocabulary: on a TV there is no finger, so the interface has to
 * say "you are here" for every item, continuously. The one the remote is on
 * **grows**, a tile more than a row, and **turns** to a brighter card of the
 * page's color ([tvLift]). Outside Material Glass it has a ring as well.
 *
 * ## Why this is a Modifier.Node
 *
 * The first version animated with `animateFloatAsState` and fed the value to
 * `border(width = …)`. Both reads happened during composition, so every frame
 * of the focus spring — about 300ms — recomposed the entire focused item: its
 * artwork, its text, everything. A D-pad press animates two items (the one
 * losing focus and the one gaining it), so each press meant two full
 * recompositions per frame for the length of the spring. On the Streamer's
 * chip that was the stutter on every move. `border` with an animated width
 * also rebuilt its drawing node every frame.
 *
 * Here the animation lives in a node and is read only in `draw()`. A focus
 * change costs a handful of draw calls per frame and never recomposes or
 * re-lays-out anything. The outline is cached per size and shape.
 */
@Composable
internal fun Modifier.tvFocusable(
    shape: Shape = RoundedCornerShape(TvTileCorner),
    accent: Color,
    scale: Float = 1.05f,
    enabled: Boolean = true,
    /** Its color at rest ([tvCard]), or nothing until the remote is on it. */
    rest: Color = Color.Transparent,
    /** What it does with the remote on it: the page's own, unless it's in a show's color. */
    lift: TvLift = tvLift(accent),
    /** Holding select opens this instead of clicking. See [holdSelect]. */
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = picksUp(shape, scale, 2.5.dp, enabled, rest, lift, onLongClick, onClick)

/** A focusable row: it hardly grows, there being another right above and below it. */
@Composable
internal fun Modifier.tvFocusableRow(
    accent: Color,
    shape: Shape = RoundedCornerShape(20.dp),
    enabled: Boolean = true,
    /** Its color at rest (see [tvFocusable]). */
    rest: Color = Color.Transparent,
    lift: TvLift = tvLift(accent),
    /** Holding select opens this, while still held — as on Discover. See [holdSelect]. */
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = picksUp(shape, 1.012f, 2.dp, enabled, rest, lift, onLongClick, onClick)

@Composable
private fun Modifier.picksUp(
    shape: Shape, scale: Float, ringWidth: Dp, enabled: Boolean, rest: Color, lift: TvLift, onLongClick: (() -> Unit)?, onClick: () -> Unit
): Modifier {
    // Material Glass's cards let a picture behind the page through, blurred.
    val scenery = if (tvLiquid()) com.glasscast.app.ui.scenery.LocalScenery.current else null
    val drawn = FocusIndicationElement(shape, scale, ringWidth, lift, rest, scenery)
    // A little TV in Settings: it's there to be looked at.
    if (LocalTvShown.current) return this.then(drawn).clip(shape)
    val interaction = remember { MutableInteractionSource() }
    return this
        .then(if (onLongClick != null && enabled) Modifier.holdSelect(onClick, onLongClick) else Modifier)
        .tvKeepsFocus()
        .then(drawn)
        .clip(shape)
        // No ripple: a touch idiom, and on a focused-but-unclicked item it
        // reads as a second, competing highlight.
        .tvPress(interaction, enabled, onClick)
}

/** What's being pressed. */
private class Pressed { var by: PressInteraction.Press? = null }

/**
 * A stop for the remote, that OK presses.
 *
 * It isn't a clickable inside a focusable, which is what these all were. A
 * clickable is a stop of its own: OK took the remote into it and only then
 * pressed it, and the first Back after that just brought it out again. This is
 * the one stop. A press is OK going down here and coming up here, so letting
 * go of the button that opened a menu isn't one.
 */
@Composable
internal fun Modifier.tvPress(interaction: MutableInteractionSource, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val click by rememberUpdatedState(onClick)
    val pressed = remember { Pressed() }
    fun over(clicked: Boolean) {
        val by = pressed.by ?: return
        pressed.by = null
        interaction.tryEmit(if (clicked) PressInteraction.Release(by) else PressInteraction.Cancel(by))
        if (clicked) click()
    }
    return this
        .onFocusChanged { if (!it.hasFocus) over(clicked = false) }
        .focusable(enabled = enabled, interactionSource = interaction)
        .onKeyEvent { e ->
            if (!enabled || !e.isSelectKey()) return@onKeyEvent false
            if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                over(clicked = false)
                PressInteraction.Press(Offset.Zero).let {
                    pressed.by = it
                    interaction.tryEmit(it)
                }
            } else if (e.type == KeyEventType.KeyUp) over(clicked = true)
            true
        }
        // For a mouse, or a phone that has the screen.
        .pointerInput(enabled) { if (enabled) detectTapGestures { click() } }
        .semantics(mergeDescendants = true) {
            onClick { click(); true }
            if (!enabled) disabled()
        }
}

/**
 * A card with controls of its own on it, a row of choices: the remote is on
 * one of those and never on the card. It turns brighter all the same, so the
 * row it's on is found as fast as any other.
 */
@Composable
internal fun Modifier.tvCardAround(shape: Shape, accent: Color, rest: Color): Modifier {
    val scenery = if (tvLiquid()) com.glasscast.app.ui.scenery.LocalScenery.current else null
    return this.then(FocusIndicationElement(shape, 1f, 0.dp, tvLift(accent).copy(ring = Color.Transparent), rest, scenery))
}

/** Inside one of Settings' little TVs, which are the app's own pages but nothing the remote can be on. */
internal val LocalTvShown = staticCompositionLocalOf { false }

private data class FocusIndicationElement(
    val shape: Shape,
    val scale: Float,
    val ringWidth: Dp,
    val lift: TvLift,
    val rest: Color,
    val scenery: SceneryState?
) : ModifierNodeElement<FocusIndicationNode>() {
    override fun create() = FocusIndicationNode(this)
    override fun update(node: FocusIndicationNode) = node.become(this)
}

private class FocusIndicationNode(private var look: FocusIndicationElement) :
    Modifier.Node(), FocusEventModifierNode, DrawModifierNode, GlobalPositionAwareModifierNode {

    private val level = Animatable(0f)
    private var focused = false

    private var outline: Outline? = null
    private var outlineSize = Size.Unspecified
    private var outlineDirection: LayoutDirection? = null
    private val cut = Path()

    /** Where it is on the picture behind the page, if there's one it lets through. */
    private var at = Offset.Zero

    fun become(look: FocusIndicationElement) {
        if (look.shape != this.look.shape) outline = null
        this.look = look
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val frame = look.scenery?.frame?.takeIf { it.isAttached } ?: return
        val now = frame.localPositionOf(coordinates, Offset.Zero)
        if (now != at) {
            at = now
            invalidateDraw()
        }
    }

    override fun onFocusEvent(focusState: FocusState) {
        val now = focusState.hasFocus
        if (now == focused) return
        focused = now
        coroutineScope.launch {
            // Quick, with no bounce. The bouncy spring took about half a
            // second to settle on every press, so with the D-pad held the
            // whole screen looked like it was moving in slow motion.
            level.animateTo(
                targetValue = if (now) 1f else 0f,
                animationSpec = tween(if (now) 140 else 110, easing = FastOutSlowInEasing)
            )
        }
    }

    override fun ContentDrawScope.draw() {
        // Read here, and only here: this is what keeps a focus change out of
        // composition and layout entirely.
        val p = level.value
        val rest = look.rest
        if (p <= 0.001f && rest.alpha == 0f) {
            drawContent()
            return
        }
        if (outline == null || outlineSize != size || outlineDirection != layoutDirection) {
            outline = look.shape.createOutline(size, layoutDirection, this)
            outlineSize = size
            outlineDirection = layoutDirection
        }
        val shown = outline!!
        val round = when (shown) {
            is Outline.Rounded -> shown.roundRect
            is Outline.Rectangle -> RoundRect(shown.rect)
            is Outline.Generic -> RoundRect(0f, 0f, size.width, size.height)
        }
        cut.reset()
        cut.addRoundRect(round)
        scale(1f + (look.scale - 1f) * p) {
            // Its color at rest, turning to a brighter one that rises under it.
            if (rest.alpha > 0f && p < 0.999f) {
                val behind = look.scenery
                if (behind != null) clipPath(cut) {
                    frost(behind, at)
                    drawRect(rest, alpha = THROUGH)
                } else drawPath(cut, rest)
            }
            if (p > 0.001f) {
                if (look.lift.glass) drawTonePiece(round, look.lift.fill, soft = true, strength = p)
                else drawPath(cut, look.lift.fill, alpha = p)
            }
            this@draw.drawContent()
            if (look.lift.ring.alpha > 0f && p > 0.001f) drawOutline(shown, look.lift.ring, alpha = p, style = Stroke(width = look.ringWidth.toPx() * p))
        }
    }
}

/** How much of a card is its color, where the rest is the picture behind it. */
private const val THROUGH = 0.62f

// ------------------------------------------------------------ scrolling

/**
 * How every TV list scrolls to the item that takes focus. Critically damped,
 * so a new focus while a scroll is still moving carries its speed on; the
 * default restarted from a standstill on every press, and holding the D-pad
 * crawled.
 */
internal val TvScrollSpring: AnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 650f)

/**
 * Scrolls only as far as it must, so the focused item (grown, with its ring)
 * sits at least [marginPx] inside the list's edges.
 *
 * Without this, Compose on a device with Android TV's leanback feature pins
 * every focused item 30% of the way in. Rows jumped as focus moved, and the
 * first cards of a shelf were sliced at its edge.
 */
@OptIn(ExperimentalFoundationApi::class)
class TvBringIntoView(private val marginPx: Float) : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> = TvScrollSpring

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // A list too small for both margins keeps what it can.
        val margin = marginPx.coerceAtMost(((containerSize - size) / 2f).coerceAtLeast(0f))
        val start = margin
        val end = containerSize - margin
        return when {
            offset < start -> offset - start
            offset + size > end -> offset + size - end
            else -> 0f
        }
    }
}

/** [TvBringIntoView] for this screen's density. Provided once, at the TV root. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberTvBringIntoView(margin: Dp = 48.dp): BringIntoViewSpec {
    val px = with(LocalDensity.current) { margin.toPx() }
    return remember(px) { TvBringIntoView(px) }
}

/**
 * A page that goes all the way back up (2.7.5). Its name stands over the first
 * thing the remote stops at, and a list scrolls no further than what the
 * remote's on needs: coming back up, it stopped with the name cut in half, and
 * there was nothing above to press for the rest of it. With the remote on the
 * page's first line ([first]) the page goes to its top.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
internal class TvTop(private val scope: CoroutineScope, private val usual: BringIntoViewSpec, private val toTop: suspend () -> Unit) {
    private val on = HashSet<Any>()

    /** For everything on the page's first line, each with a [name] of its own. */
    fun first(name: Any): Modifier = Modifier.onFocusChanged {
        if (it.hasFocus) {
            if (on.add(name)) scope.launch { toTop() }
        } else on.remove(name)
    }

    /** For the page's list: it leaves the first line to that. What's in a line and scrolls sideways has [usual]. */
    val spec: BringIntoViewSpec = object : BringIntoViewSpec {
        override val scrollAnimationSpec: AnimationSpec<Float> = usual.scrollAnimationSpec
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
            if (on.isNotEmpty()) 0f else usual.calculateScrollDistance(offset, size, containerSize)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberTvTop(toTop: suspend () -> Unit): TvTop {
    val scope = rememberCoroutineScope()
    val usual = LocalBringIntoViewSpec.current
    return remember(usual) { TvTop(scope, usual, toTop) }
}

/** The same for a page that's all there at once ([scroll]): if only its name, which is [name] tall, would be left over the top, it goes too. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberTvTopOf(scroll: androidx.compose.foundation.ScrollState, name: Dp): BringIntoViewSpec {
    val usual = LocalBringIntoViewSpec.current
    val px = with(LocalDensity.current) { name.toPx() }
    return remember(usual, scroll, px) {
        object : BringIntoViewSpec {
            override val scrollAnimationSpec: AnimationSpec<Float> = usual.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val by = usual.calculateScrollDistance(offset, size, containerSize)
                return if (by < 0f && scroll.value + by < px) -scroll.value.toFloat() else by
            }
        }
    }
}

/** [content] scrolling as every list does, inside a page that goes by [TvTop]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvUsualScroll(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberTvBringIntoView(), content = content)

// ------------------------------------------------------------ hold select

/** Select, OK or Enter — the keys a remote or keyboard "clicks" with. */
internal fun KeyEvent.isSelectKey(): Boolean =
    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

private class HoldState {
    var job: Job? = null
    var fired = false
}

/**
 * Hold select to open [onLongClick]; a short press is [onClick].
 *
 * Built by hand because Compose 1.7's `combinedClickable` has no long press
 * for keys at all — only for touch. The key events are taken in preview, ahead
 * of the clickable, and consumed: a clickable in 1.7 clicks on *any* key-up,
 * so if the release reached it after a hold, the show would open underneath
 * its own menu. A press that starts here and ends here is the click.
 *
 * The timer starts on the first key-down only; while the button is held the
 * remote sends repeats, which are swallowed. If focus leaves mid-press the
 * timer is dropped, so a menu never opens over something else.
 */
@Composable
internal fun Modifier.holdSelect(onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val timeout = LocalViewConfiguration.current.longPressTimeoutMillis
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLongClick)
    val state = remember { HoldState() }
    return this
        .onFocusChanged {
            if (!it.hasFocus) {
                state.job?.cancel()
                state.job = null
            }
        }
        .onPreviewKeyEvent { e ->
            if (!e.isSelectKey()) return@onPreviewKeyEvent false
            when (e.type) {
                KeyEventType.KeyDown -> {
                    if (e.nativeKeyEvent.repeatCount == 0) {
                        state.job?.cancel()
                        state.fired = false
                        state.job = scope.launch {
                            delay(timeout)
                            state.fired = true
                            long()
                        }
                    }
                    true
                }
                KeyEventType.KeyUp -> {
                    val job = state.job
                    state.job = null
                    if (job != null && !state.fired) {
                        job.cancel()
                        click()
                    }
                    state.fired = false
                    true
                }
                else -> false
            }
        }
}

private class HeldGate {
    var fresh = false
}

/**
 * For anything that opens while select is still held (a hold menu): ignore
 * that press until a new one begins.
 *
 * Focus moves into the menu while the remote's button is still down, so the
 * key's repeats and its release arrive at the menu's first item — and a 1.7
 * clickable clicks on any release. Without this, letting go of the button
 * that opened the menu would choose its first option.
 */
@Composable
fun Modifier.ignoreHeldSelect(): Modifier {
    val gate = remember { HeldGate() }
    return onPreviewKeyEvent { e ->
        when {
            !e.isSelectKey() || gate.fresh -> false
            e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0 -> {
                gate.fresh = true
                false
            }
            else -> true
        }
    }
}
