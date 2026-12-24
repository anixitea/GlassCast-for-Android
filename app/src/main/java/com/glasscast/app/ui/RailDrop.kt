package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.MeltScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/*
 * A row of symbols as a rail (2.7.5): the player's bar, whose five each pull
 * up a page of their own.
 *
 * Put a finger on it and a drop comes up under the finger. Slide along the row
 * and the drop goes with it, drawn out behind as it goes and round again
 * whenever it stops, with a tick at each symbol. Let go, and whichever it's on
 * is the one that opens; or pull up from there, and it's that one that comes
 * up. A tap is still a tap, and opens what was tapped.
 *
 * Once one's open the drop stays, under its symbol: it's the same drop.
 */
@Stable
internal class RailDrop(count: Int, private val scope: CoroutineScope) {
    var count = count
        private set

    /** Where it is along the row: 1.4 is forty percent of the way from the second to the third. And its other end, which comes after. */
    val at = Animatable(0f)
    val tail = Animatable(0f)

    /** How much of it there is, and how far it's lifted: 1 while there's a finger on it. */
    val there = Animatable(0f)
    val lift = Animatable(0f)

    var held by mutableStateOf(false)
        private set
    var over by mutableIntStateOf(-1)
        private set
    private var coming: Job? = null

    /** Where the row is: its own place, for where on it a finger is. */
    internal var row: LayoutCoordinates? = null
    internal var touched: LayoutCoordinates? = null

    /** The row it's on is another one now, [by] times as many places long, and it stays where it was on it. */
    fun recount(to: Int, by: Float) {
        count = to
        if (there.value < 0.01f && !there.isRunning) return
        val a = (at.value * by).coerceIn(0f, to - 1f)
        val b = (tail.value * by).coerceIn(0f, to - 1f)
        scope.launch { at.snapTo(a); tail.snapTo(b) }
    }

    /** How much of it is under the symbol at [i]. */
    fun under(i: Int): Float = there.value.coerceIn(0f, 1f) * (1f - abs(at.value - i)).coerceIn(0f, 1f)

    private fun go(a: Animatable<Float, *>, to: Float, spec: androidx.compose.animation.core.AnimationSpec<Float>) =
        scope.launch { a.animateTo(to, spec) }

    internal fun press(i: Int) {
        over = i
        coming?.cancel()
        coming = scope.launch {
            // A beat first. A quick tap doesn't need one that's gone again.
            delay(50)
            held = true
            if (there.value < 0.05f) {
                at.snapTo(i.toFloat())
                tail.snapTo(i.toFloat())
            } else {
                go(at, i.toFloat(), Follow)
                go(tail, i.toFloat(), Behind)
            }
            go(there, 1f, Motion.fine(Motion.pop()))
            go(lift, 1f, Motion.fine(Motion.hold()))
        }
    }

    internal fun slide(to: Float) {
        coming?.cancel()
        held = true
        scope.launch { at.snapTo(to) }
        go(tail, to, Behind)
        if (there.targetValue < 1f) go(there, 1f, Motion.fine(Motion.pop()))
        if (lift.targetValue < 1f) go(lift, 1f, Motion.fine(Motion.hold()))
        over = to.plus(0.5f).toInt().coerceIn(0, count - 1)
    }

    internal fun release() {
        coming?.cancel()
        if (held) {
            go(at, over.toFloat(), Follow)
            go(tail, over.toFloat(), Behind)
        }
        held = false
        go(lift, 0f, Motion.fine(Motion.release()))
    }

    /** Without a finger: under the one that's open, or, at -1, gone. */
    internal fun rest(on: Int) {
        if (held) return
        if (on < 0) {
            go(there, 0f, tween(170))
            return
        }
        if (there.value < 0.05f && !there.isRunning) {
            scope.launch { at.snapTo(on.toFloat()); tail.snapTo(on.toFloat()) }
        } else if (at.targetValue != on.toFloat()) {
            go(at, on.toFloat(), Follow)
            go(tail, on.toFloat(), Behind)
        }
        if (there.targetValue < 1f || !there.isRunning && there.value < 1f) go(there, 1f, Motion.fine(Motion.pop()))
    }

    private companion object {
        val Follow = spring<Float>(dampingRatio = 0.74f, stiffness = 420f, visibilityThreshold = 0.001f)
        /** Its other end comes after, and a little too far, so it settles with a wobble. */
        val Behind = spring<Float>(dampingRatio = 0.62f, stiffness = 260f, visibilityThreshold = 0.001f)
    }
}

/** [on] is the one that's open, or -1 with none. */
@Composable
internal fun rememberRailDrop(count: Int, on: Int): RailDrop {
    val scope = rememberCoroutineScope()
    val drop = remember(count) { RailDrop(count, scope) }
    LaunchedEffect(drop, on, drop.held) { drop.rest(on) }
    return drop
}

/** This is the row the drop runs along, its [RailDrop.count] symbols evenly along it with [edge] px at each end and [slot] px to each. */
internal fun Modifier.railRow(drop: RailDrop): Modifier = onGloballyPositioned { drop.row = it }

/** The middle of the symbol [at] along a row [width] wide. */
internal fun railSpot(at: Float, count: Int, width: Float, edge: Float, slot: Float): Float =
    edge + slot / 2f + at * (width - edge * 2f - slot) / (count - 1).coerceAtLeast(1)

/**
 * What a finger does on the bar the row is in: along it is the drop's, and up
 * or down it is [onDrag]'s, as it always was.
 */
@Composable
internal fun Modifier.railTouch(
    drop: RailDrop,
    edge: Float,
    slot: Float,
    /** What's open now, or -1. */
    open: Int,
    /** Pulled up from this one: it's what should be coming up. */
    onPick: (Int) -> Unit,
    /** Slid to this one and let go. */
    onChoose: (Int) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit
): Modifier {
    val haptics = rememberHaptics()
    val isOpen by rememberUpdatedState(open)
    val pick by rememberUpdatedState(onPick)
    val choose by rememberUpdatedState(onChoose)
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    return this
        .onGloballyPositioned { drop.touched = it }
        .pointerInput(drop) {
            /** Where on the row [p] is, or null for off either end of it. */
            fun along(p: Offset, loose: Boolean): Float? {
                val row = drop.row?.takeIf { it.isAttached } ?: return null
                val here = drop.touched?.takeIf { it.isAttached } ?: return null
                val x = row.localPositionOf(here, p).x
                val w = row.size.width.toFloat()
                if (!loose && (x < 0f || x > w)) return null
                val step = (w - edge * 2f - slot) / (drop.count - 1)
                val i = (x - edge - slot / 2f) / step
                val last = (drop.count - 1).toFloat()
                // Past an end it pulls against the finger, and never gets far.
                fun give(by: Float) = 0.30f * by / (by + 0.6f)
                return if (i < 0f) -give(-i) else if (i > last) last + give(i - last) else i
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val slop = viewConfiguration.touchSlop
                val from = along(down.position, loose = false)
                if (from != null) drop.press((from + 0.5f).toInt().coerceIn(0, drop.count - 1))
                var sliding = false
                var pulling = false
                var lifted = false
                // How far it's been pulled, by the finger alone: the bar comes
                // along with it, so on the bar itself the finger hardly moves.
                val speed = VelocityTracker()
                var way = 0f
                fun pull(change: PointerInputChange) {
                    // Asked before it's consumed. After that it says it hasn't moved.
                    val by = change.positionChange().y
                    change.consume()
                    way += by
                    speed.addPosition(change.uptimeMillis, Offset(0f, way))
                    drag(by)
                }
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            lifted = true
                            if (sliding) {
                                change.consume()
                                haptics.play(Haptic.Select)
                                if (drop.over != isOpen) choose(drop.over)
                            }
                            break
                        }
                        val gone = change.position - down.position
                        if (!sliding && !pulling) {
                            if (from != null && abs(gone.x) > slop && abs(gone.x) > abs(gone.y)) sliding = true
                            else if (abs(gone.y) > slop) {
                                pulling = true
                                if (isOpen < 0 && from != null) pick(drop.over)
                            }
                        }
                        if (sliding && isOpen < 0 && gone.y < -28.dp.toPx()) {
                            // Up, off the row: the one it was on comes with it.
                            sliding = false
                            pulling = true
                            pick(drop.over)
                        }
                        if (sliding) {
                            change.consume()
                            val was = drop.over
                            along(change.position, loose = true)?.let(drop::slide)
                            if (drop.over != was) haptics.play(Haptic.Tick)
                        } else if (pulling) pull(change)
                    }
                } finally {
                    drop.release()
                    if (pulling) dragEnd(if (lifted) speed.calculateVelocity().y else 0f)
                }
            }
        }
}

/**
 * The drop's shape, in dp along the row and off its middle. It's one drop,
 * however fast it goes: moving, it's drawn out behind and a little thinner,
 * and it's round again once it stops. (There was a small one following on
 * behind. Slide fast, and it was a dot by itself, running after the drop
 * across the symbols.)
 */
internal class RailShape {
    /** Where it is, and half of how wide and how high. */
    var x = 0f
    var hx = 0f
    var hy = 0f

    /** Its two ends: as far apart as it's wide, and further while it moves. */
    private var from = 0f
    private var to = 0f

    /** [spot] is where along the row a place on it is, in dp. [wide] and [high] are the drop's at rest, and [grown] how much bigger it is lifted. */
    fun pose(drop: RailDrop, wide: Float, high: Float, grown: Float, spot: (Float) -> Float) {
        val k = drop.there.value.coerceAtLeast(0f)
        val l = drop.lift.value
        val size = (0.45f + 0.55f * k) * min(k * 3f, 1f)
        x = spot(drop.at.value)
        hx = (wide / 2f + grown * l) * size
        hy = (high / 2f + grown * l) * size
        firm()
        if (hy < 0.5f) return
        val behind = spot(drop.tail.value) - x
        // Easily at first, and then less and less: 1 is as far as it goes.
        val far = 1f - exp(-abs(behind) / hy)
        if (behind < 0f) from -= STRETCH * hy * far else to += STRETCH * hy * far
        hy *= 1f - THIN * far
    }

    /** As it is at rest: a piece that doesn't stretch. */
    fun firm() {
        from = x - hx
        to = x + hx
    }

    /** Its outline, into [path], round [middle] px down. */
    fun trace(path: Path, middle: Float, density: Float) {
        path.rewind()
        if (hy < 0.5f) return
        val round = CornerRadius(min(hy, (to - from) / 2f) * density)
        path.addRoundRect(RoundRect(from * density, middle - hy * density, to * density, middle + hy * density, round))
    }

    /** The same in glass, with [left] and [middle] where the row is in it, in dp. */
    fun glass(on: MeltScope, left: Float, middle: Float, color: Color, strength: Float, ink: Color) {
        if (hy >= 1f) on.piece(left + from, middle - hy, to - from, hy * 2f, color, strength, ink)
    }

    private companion object {
        /** How much longer it gets at the most, as a share of half its height, and how much thinner. */
        const val STRETCH = 1.15f
        const val THIN = 0.15f
    }
}
