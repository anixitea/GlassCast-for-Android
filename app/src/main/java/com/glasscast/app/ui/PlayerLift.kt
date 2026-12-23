package com.glasscast.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.abs

/**
 * The mini player pulled up into the player: the player pulled down, the
 * other way round. The finger is on the mini player, so it's the page that
 * has hold of it ([liftsPlayer]), and the player goes where this says as soon
 * as it's there.
 */
@Stable
internal class PlayerLift {
    /** Counts the times it's been picked up: a new one starts the player going by the finger. */
    var grabs by mutableIntStateOf(0)
        private set
    /** Picked up, and the player hasn't yet gone on by itself. */
    var opening by mutableStateOf(false)
    /** The finger's still on it. */
    var held by mutableStateOf(false)
        private set
    /** How far up the finger is from where it picked it up, in pixels. */
    var pulled by mutableFloatStateOf(0f)
    /** How fast it was going when it was let go, in pixels a second. Less than nothing is up. */
    var velocity = 0f
        private set

    fun pickUp() {
        pulled = 0f
        velocity = 0f
        held = true
        opening = true
        grabs++
    }

    fun letGo(velocity: Float) {
        this.velocity = velocity
        held = false
    }
}

/** For a player that nothing is pulled up into. */
internal val NoLift = PlayerLift()

/**
 * Picks the mini player or the bubble up when a finger that lands on it goes
 * up. On the page itself, so it still has the finger once the mini player has
 * gone and the player's there instead. It looks before the mini player does,
 * and takes the finger only once it's going up, so taps are still taps.
 */
@Composable
internal fun Modifier.liftsPlayer(
    lift: PlayerLift,
    enabled: Boolean,
    onPickUp: () -> Unit
): Modifier {
    val can by rememberUpdatedState(enabled)
    val pickedUp by rememberUpdatedState(onPickUp)
    val origin = remember { arrayOf(Offset.Zero) }
    return onPlaced { origin[0] = it.positionInRoot() }.pointerInput(lift) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!can || MiniHome.card?.contains(down.position + origin[0]) != true) return@awaitEachGesture
            val speed = VelocityTracker()
            speed.addPointerInputChange(down)
            var from = 0f
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!change.pressed) return@awaitEachGesture
                speed.addPointerInputChange(change)
                val gone = change.position - down.position
                if (gone.getDistance() <= viewConfiguration.touchSlop) continue
                if (gone.y >= 0f || -gone.y < abs(gone.x)) return@awaitEachGesture
                change.consume()
                from = change.position.y
                break
            }
            lift.pickUp()
            pickedUp()
            var up = 0f
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        up = speed.calculateVelocity().y
                        break
                    }
                    speed.addPointerInputChange(change)
                    lift.pulled = (from - change.position.y).coerceAtLeast(0f)
                }
            } finally {
                lift.letGo(up)
            }
        }
    }
}
