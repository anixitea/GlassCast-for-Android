package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * Something being made: a shape that keeps turning into the next one, as
 * Material's loading indicator does, and fills up like a glass as it goes.
 * Each look has its own: flat color in Original, a tumbling pebble in Sea
 * Glass, a lit piece of glass in Material Glass.
 *
 * [progress] is 0 to 1; null only turns, with nothing to fill.
 */
@Composable
fun ShapeLoader(progress: Float?, size: Dp, accent: Color, modifier: Modifier = Modifier) {
    val clock = rememberFrameClock(running = true, fps = 60)
    val fill = remember { Animatable(0f) }
    val to by rememberUpdatedState(progress ?: 1f)
    LaunchedEffect(to) { fill.animateTo(to, spring(dampingRatio = 0.75f, stiffness = 40f)) }
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    val glass = com.glasscast.app.ui.liquid.LocalLiquid.current
    val pigment = if (sea != null) remember(accent, sea.dark) { com.glasscast.app.ui.seaglass.seaPigment(accent, sea.dark) } else null
    val shape = remember { Path() }
    val water = remember { Path() }
    val track = when {
        pigment != null -> pigment.body
        glass != null -> glass.tones.primary.copy(alpha = if (glass.dark) 0.22f else 0.16f)
        else -> accent.copy(alpha = 0.18f)
    }
    val solid = pigment?.ink ?: accent
    val light = MaterialTheme.colorScheme.surface
    Canvas(modifier.size(size)) {
        val t = clock.value
        val w = this.size.width
        val c = Offset(w / 2f, w / 2f)
        if (pigment != null) {
            // Sea Glass: one worn pebble, turning over and over.
            seaBubbleOutline(shape, w, w, density, e = 1f, cornerDp = 0f, turn = t * 0.55f)
        } else {
            // From one shape to the next: most of the time on the move, a beat
            // held at each, and always turning a little.
            val step = t / 0.72f
            val at = floor(step).toInt()
            val part = step - at
            val k = 1f - (1f - part).pow(3)
            // A hair past the shape it's turning into, and back.
            val over = k + sin(part * PI.toFloat()) * 0.10f * part
            val turn = t * 0.55f + (at + k) * 0.60f
            val from = Shapes[at % Shapes.size]
            val next = Shapes[(at + 1) % Shapes.size]
            shape.reset()
            for (i in 0..150) {
                val a = 2.0 * PI * i / 150
                val r = (from(a) + (next(a) - from(a)) * over).toFloat() * w / 2f
                val x = c.x + r * cos(a + turn).toFloat()
                val y = c.y + r * sin(a + turn).toFloat()
                if (i == 0) shape.moveTo(x, y) else shape.lineTo(x, y)
            }
            shape.close()
        }
        if (progress == null) {
            drawPath(shape, solid)
        } else {
            drawPath(shape, track)
            // What's done, to a level, with a wave across the top of it.
            val level = w * (1.02f - 1.04f * fill.value.coerceIn(0f, 1f))
            val swell = w * 0.028f * (1f - fill.value.coerceIn(0f, 1f) * 0.6f)
            fun wave(phase: Float) {
                water.reset()
                water.moveTo(0f, w)
                var x = 0f
                while (x <= w) {
                    water.lineTo(x, level + swell * sin(x / w * 2.2f * PI.toFloat() + phase))
                    x += 3f
                }
                water.lineTo(w, level + swell * sin(2.2f * PI.toFloat() + phase))
                water.lineTo(w, w)
                water.close()
            }
            clipPath(shape) {
                wave(t * 2.1f + 2f)
                drawPath(water, solid.copy(alpha = 0.40f))
                wave(-t * 2.9f)
                drawPath(water, if (pigment != null) solid.copy(alpha = 0.78f) else solid)
            }
        }
        // Not on a small one: the light would be most of it.
        if ((glass != null || pigment != null) && size >= 40.dp) {
            // Glass catches the light along its edge.
            val rim = (if (glass != null) 1.4.dp else 1.1.dp).toPx()
            drawPath(
                shape,
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.85f), 0.45f to Color.White.copy(alpha = 0.10f), 1f to Color.White.copy(alpha = 0.55f),
                    start = Offset.Zero, end = Offset(w, w)
                ),
                style = Stroke(rim)
            )
            clipPath(shape) {
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0f)), center = Offset(w * 0.32f, w * 0.24f), radius = w * 0.42f),
                    radius = w * 0.42f, center = Offset(w * 0.32f, w * 0.24f)
                )
            }
        }
    }
}

/** Busy, with no telling how long: the turning shape in Material Glass, the plain ring in the other looks. */
@Composable
fun Spinner(size: Dp, color: Color, modifier: Modifier = Modifier) {
    if (com.glasscast.app.ui.liquid.LocalLiquid.current != null) ShapeLoader(progress = null, size = size + 3.dp, accent = color, modifier = modifier)
    else androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp, color = color, modifier = modifier.size(size))
}

/** How far out each shape's edge is, all the way round, as a share of its half-width. */
private val Shapes: List<(Double) -> Double> = listOf(
    { a -> 1.0 - 0.26 * (0.5 - 0.5 * cos(10 * a)).pow(0.85) },
    { a -> 0.98 - 0.055 * (1 - cos(9 * a)) },
    { a -> polygon(a, 5) },
    { a -> oval(a, 0.80) },
    { a -> 1.0 - 0.17 * (0.5 - 0.5 * cos(8 * a)) },
    { a -> 1.0 - 0.20 * (0.5 - 0.5 * cos(4 * a)) },
    { a -> oval(a, 0.68) }
)

private fun polygon(a: Double, sides: Int): Double {
    val part = 2 * PI / sides
    val off = abs(a - part * floor(a / part + 0.5))
    val flat = cos(PI / sides) / cos(PI / sides - off)
    // Corners rounded off.
    return 0.98 - 0.98 * (1 - flat) * 0.92 - 0.05 * (1 - (off / (PI / sides))).pow(3)
}

private fun oval(a: Double, narrow: Double): Double {
    val x = cos(a)
    val y = sin(a) / narrow
    return 0.98 / (abs(x).pow(2.6) + abs(y).pow(2.6)).pow(1 / 2.6)
}
