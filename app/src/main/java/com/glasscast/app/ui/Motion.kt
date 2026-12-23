package com.glasscast.app.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * How things move (2.3), in one place so the app moves as one.
 *
 * Two kinds of spring, as Material 3 has them. Spatial ones move things
 * (position, size, scale) and settle a hair past where they're going.
 * Effects ones change how things look (color, opacity) and never overshoot,
 * because a fade that goes past 1 and comes back is a flicker. Each comes
 * fast, default and slow, by how far the thing travels.
 *
 * On top of those, three for touch: [hold] takes a press in quickly and
 * flatly (a press that bounces
 * reads as lag), [release] lets go with a real bounce, and [pop] is
 * something appearing out of what you touched (a menu out of its button).
 *
 * How much [bounce] is in them goes with the look (GlassCastTheme), read as
 * each spring is made. Material Glass is made to be played with, so it has all
 * of it, and a deeper give under the finger. Original has some: it's Material's
 * expressive motion. Sea Glass has none, and moves as things do in water.
 */
object Motion {
    /** 0 to 1. */
    var bounce by mutableFloatStateOf(0f)

    /** All of it: Material Glass. */
    val lively: Boolean get() = bounce > 0.95f

    private fun by(still: Float, full: Float) = still + (full - still) * bounce

    fun <T> fastSpatial(): SpringSpec<T> = spring(dampingRatio = by(0.9f, 0.62f), stiffness = by(1400f, 900f))
    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = by(0.9f, 0.62f), stiffness = by(700f, 420f))
    fun <T> slowSpatial(): SpringSpec<T> = spring(dampingRatio = by(0.9f, 0.66f), stiffness = by(300f, 210f))

    fun <T> fastEffects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)
    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    fun <T> slowEffects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 800f)

    fun <T> hold(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 2200f)
    fun <T> release(): SpringSpec<T> = spring(dampingRatio = by(0.45f, 0.34f), stiffness = by(600f, 480f))
    fun <T> pop(): SpringSpec<T> = spring(dampingRatio = by(0.72f, 0.52f), stiffness = by(440f, 360f))

    /**
     * How near its end a spring from 0 to 1 has to be before it counts as
     * there. Compose's own answer is a hundredth, and a hundredth of a move
     * the height of the screen is 8dp: the pull-up slowed to its stop, stood
     * there, and then jumped the last bit, up and down alike. Anything that
     * goes further than a button's width on one 0 to 1 passes this.
     * (animateFloatAsState takes it as its own visibilityThreshold, and
     * ignores the spring's.)
     */
    const val FINE = 0.0005f

    /** [spec], run right to its end ([FINE]). */
    fun fine(spec: SpringSpec<Float>): SpringSpec<Float> = spring(spec.dampingRatio, spec.stiffness, FINE)

    /** How far a card or row gives under a finger. */
    const val PRESS_SCALE = 0.97f
    val pressScale: Float get() = by(PRESS_SCALE, 0.945f)
}

/**
 * Gives under the finger and springs back: a card or row pressed sinks to
 * [scale] on [Motion.hold] and comes back on [Motion.release]. Pass the same
 * [interaction] as the clickable's, with its indication off, so the give is
 * the feedback instead of a ripple spreading under it.
 */
fun Modifier.pressGive(interaction: InteractionSource, scale: Float = Motion.pressScale): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    // Felt as well as seen, as the ripple it stands in for is.
    FeltTaps(interaction)
    val k by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = if (pressed) Motion.hold() else Motion.release(),
        visibilityThreshold = Motion.FINE,
        label = "pressGive"
    )
    graphicsLayer {
        scaleX = k
        scaleY = k
    }
}

/** [pressGive] for a composable that already has its interaction to hand. */
@Composable
internal fun rememberPressScale(interaction: InteractionSource, scale: Float = Motion.pressScale): () -> Float {
    val pressed by interaction.collectIsPressedAsState()
    FeltTaps(interaction)
    val k by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = if (pressed) Motion.hold() else Motion.release(),
        visibilityThreshold = Motion.FINE,
        label = "pressScale"
    )
    return { k }
}
