package com.glasscast.app.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
 */
object Motion {
    fun <T> fastSpatial(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 1400f)
    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 700f)
    fun <T> slowSpatial(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 300f)

    fun <T> fastEffects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)
    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    fun <T> slowEffects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 800f)

    fun <T> hold(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 2200f)
    fun <T> release(): SpringSpec<T> = spring(dampingRatio = 0.45f, stiffness = 600f)
    fun <T> pop(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 440f)

    /** How far a card or row gives under a finger. */
    const val PRESS_SCALE = 0.97f
}

/**
 * Gives under the finger and springs back: a card or row pressed sinks to
 * [scale] on [Motion.hold] and comes back on [Motion.release]. Pass the same
 * [interaction] as the clickable's, with its indication off, so the give is
 * the feedback instead of a ripple spreading under it.
 */
fun Modifier.pressGive(interaction: InteractionSource, scale: Float = Motion.PRESS_SCALE): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val k by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = if (pressed) Motion.hold() else Motion.release(),
        label = "pressGive"
    )
    graphicsLayer {
        scaleX = k
        scaleY = k
    }
}

/** [pressGive] for a composable that already has its interaction to hand. */
@Composable
internal fun rememberPressScale(interaction: InteractionSource, scale: Float = Motion.PRESS_SCALE): () -> Float {
    val pressed by interaction.collectIsPressedAsState()
    val k by animateFloatAsState(
        targetValue = if (pressed) scale else 1f,
        animationSpec = if (pressed) Motion.hold() else Motion.release(),
        label = "pressScale"
    )
    return { k }
}
