package com.glasscast.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A rail (2.5): a ruler of ticks that slides under a fixed marker, for
 * picking a value out of many (the speed, the sleep timer) without a stack of
 * buttons. Drag it, flick it and it coasts to a stop on a tick, or tap a tick
 * to go there. Each step clicks under the finger; the labeled ticks click
 * harder.
 *
 * [count] steps, [index] the chosen one. [onIndexChange] hears only what the
 * listener does, not the rail moving to an [index] set from outside (a preset
 * tapped), so the value isn't changed through everything in between.
 */
@Composable
fun Rail(
    count: Int,
    index: Int,
    onIndexChange: (Int) -> Unit,
    label: (Int) -> String?,
    medium: (Int) -> Boolean,
    ink: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    spacing: Dp = 11.dp,
    description: String = ""
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val latestChange = rememberUpdatedState(onIndexChange)
    val latestLabel = rememberUpdatedState(label)
    var position by remember { mutableFloatStateOf(index.toFloat()) }
    var handled by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf<Job?>(null) }
    val last = (count - 1).coerceAtLeast(0)

    fun glideTo(target: Int, velocity: Float = 0f) {
        settle?.cancel()
        settle = scope.launch {
            animate(position, target.toFloat(), velocity, spring(Spring.DampingRatioNoBouncy, 420f)) { v, _ ->
                position = v
            }
            handled = false
        }
    }

    // Moved from outside (a preset, the value restored): glide there, quietly.
    LaunchedEffect(index) {
        if (!handled && position.roundToInt() != index) glideTo(index)
    }
    // Only what the listener does is reported, a click for each step on the way.
    LaunchedEffect(Unit) {
        snapshotFlow { position.roundToInt().coerceIn(0, last) }
            .distinctUntilChanged()
            .collect { step ->
                if (!handled) return@collect
                haptics.play(if (latestLabel.value(step) != null) Haptic.Select else Haptic.Tick)
                latestChange.value(step)
            }
    }

    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val labels = remember(count, labelStyle) { HashMap<Int, TextLayoutResult>() }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(72.dp)
            .semantics {
                contentDescription = description
                setProgress { target ->
                    handled = true
                    glideTo((target * last).roundToInt().coerceIn(0, last))
                    true
                }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(count) {
                val step = spacing.toPx()
                val tracker = VelocityTracker()
                fun clamp(v: Float) = v.coerceIn(-0.35f, last + 0.35f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    settle?.cancel()
                    handled = true
                    tracker.resetTracking()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var moved = false
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        change.consume()
                        moved = true
                        position = clamp(position - over / step)
                    }
                    if (drag != null) {
                        horizontalDrag(drag.id) { change ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            position = clamp(position - change.positionChange().x / step)
                            change.consume()
                        }
                        val velocity = -tracker.calculateVelocity().x / step
                        // Coasts about a fifth of a second's worth, then rests on a tick.
                        val target = (position + velocity * 0.2f).roundToInt().coerceIn(0, last)
                        glideTo(target, velocity)
                    } else if (!moved) {
                        val tapped = (position + (down.position.x - size.width / 2f) / step).roundToInt().coerceIn(0, last)
                        glideTo(tapped)
                    } else {
                        glideTo(position.roundToInt().coerceIn(0, last))
                    }
                }
            }
    ) {
        val step = spacing.toPx()
        val cx = size.width / 2f
        val base = size.height * 0.42f
        val tick = 2.dp.toPx()
        val first = floor(position - cx / step).toInt().coerceAtLeast(0)
        val end = ceil(position + cx / step).toInt().coerceAtMost(last)
        for (i in first..end) {
            val x = cx + (i - position) * step
            val text = label(i)
            val near = (1f - abs(x - cx) / (size.width * 0.5f)).coerceIn(0f, 1f)
            val (height, alpha) = when {
                text != null -> 24.dp.toPx() to 0.62f
                medium(i) -> 15.dp.toPx() to 0.40f
                else -> 9.dp.toPx() to 0.24f
            }
            drawRoundRect(
                color = ink.copy(alpha = alpha * (0.55f + 0.45f * near)),
                topLeft = Offset(x - tick / 2f, base - height / 2f),
                size = Size(tick, height),
                cornerRadius = CornerRadius(tick / 2f)
            )
            if (text != null) {
                val layout = labels.getOrPut(i) { measurer.measure(text, labelStyle) }
                drawText(
                    layout,
                    color = ink.copy(alpha = 0.5f + 0.4f * near),
                    topLeft = Offset(x - layout.size.width / 2f, base + 18.dp.toPx())
                )
            }
        }
        // The marker: where the value is read.
        val mark = 4.dp.toPx()
        val markHeight = 36.dp.toPx()
        drawRoundRect(
            color = accent,
            topLeft = Offset(cx - mark / 2f, base - markHeight / 2f),
            size = Size(mark, markHeight),
            cornerRadius = CornerRadius(mark / 2f)
        )
        // Both ends fade, so the ruler runs on rather than stopping at an edge.
        drawRect(
            Brush.horizontalGradient(0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn
        )
    }
}
