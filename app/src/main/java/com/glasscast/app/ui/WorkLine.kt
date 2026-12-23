package com.glasscast.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Something on its way, and how far along it is (a download, an import, an
 * update). What's done waves along to its end, as the player's own line does
 * while it plays, and what's left is a still line; a null [progress] is a
 * length of wave going round, for when there's no telling.
 */
@Composable
internal fun WorkLine(
    progress: (() -> Float)?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    /** False for one that's waiting its turn: the line lies still. */
    moving: Boolean = true
) {
    var t by remember { mutableFloatStateOf(0f) }
    if (moving) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9f }
    }
    // It arrives in steps, so it's carried from one to the next.
    val done by animateFloatAsState(progress?.invoke()?.coerceIn(0f, 1f) ?: 0f, tween(420), label = "workLine")
    val path = remember { Path() }
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        val thick = 3.5.dp.toPx()
        val cy = size.height / 2f
        val left = thick / 2f
        val right = size.width - thick / 2f
        val span = right - left
        val rise = 2.4.dp.toPx()
        val k = (2 * PI / 20.dp.toPx()).toFloat()
        val ease = 16.dp.toPx()
        val gap = 7.dp.toPx()
        val still = color.copy(alpha = 0.22f)

        /** A wave from [a] to [b], lying flat at both of its ends. */
        fun wave(a: Float, b: Float) {
            if (b - a < 1f) return
            path.rewind()
            var x = a
            fun y(x: Float): Float {
                val end = minOf(1f, (x - a) / ease, (b - x) / ease).coerceAtLeast(0f)
                return cy + rise * end * end * (3f - 2f * end) * sin(k * x - t * 5.2f)
            }
            path.moveTo(a, y(a))
            while (x < b) {
                x = (x + 2f).coerceAtMost(b)
                path.lineTo(x, y(x))
            }
            drawPath(path, color, style = Stroke(width = thick, cap = StrokeCap.Round))
        }

        if (progress == null) {
            drawLine(still, Offset(left, cy), Offset(right, cy), thick, StrokeCap.Round)
            // Its two ends take turns hurrying.
            val at = (t / 1.5f) % 1f
            fun smooth(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            wave(left + span * smooth(at * 1.45f - 0.45f), left + span * smooth(at * 1.45f))
        } else {
            val head = left + span * done
            if (head + gap < right) drawLine(still, Offset(maxOf(left, if (done > 0f) head + gap else left), cy), Offset(right, cy), thick, StrokeCap.Round)
            if (done > 0f) wave(left, head)
        }
    }
}
