package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.min

/*
 * An amount of time that rolls over to the next one: "1h 45m" to "38m".
 *
 * Each figure is a wheel behind a window as tall as the line. The new one
 * comes up from below for more and down from above for less, straight from the
 * one figure to the other, and nothing is ever outside the line. Changed
 * again on its way (a finger along the days), it goes on from where it is.
 * What isn't needed any more, the hours and their "h", closes up.
 *
 * (Every letter was an AnimatedContent of its own before. Changed again half
 * way they piled up, over the line above and the line below.)
 */
private class Wheel(
    /** What's on it: a unit's letter, or null for a figure. */
    val unit: Char?
) {
    /** Which figure is where on it. Each new one goes on at the end it comes from. */
    val figures = HashMap<Int, Int>()
    var to = 0

    /** What's in the window, and how much of the wheel there is. */
    val at = Animatable(0f)
    val there = Animatable(0f)
    var shown = false
}

private class Wheels(private val scope: CoroutineScope) {
    /** Hours, minutes and seconds, each with its letter after it. */
    val all = List(HOURS) { Wheel(null) } + Wheel('h') + List(2) { Wheel(null) } + Wheel('m') + List(2) { Wheel(null) } + Wheel('s')
    private var was = -1L

    fun show(ms: Long) {
        val total = ms.coerceAtLeast(0L) / 1000
        val h = total / 3600
        val m = total % 3600 / 60
        val s = total % 60
        val first = was < 0
        val more = ms >= was
        was = ms
        // As formatCompact has it: hours and minutes, or whichever there is.
        val minutes = m > 0 || total == 0L
        val seconds = !minutes && h == 0L
        fun set(from: Int, places: Int, n: Long, there: Boolean) {
            var left = n
            for (i in from + places - 1 downTo from) {
                val figure = (left % 10).toInt()
                turn(all[i], figure, there && (left > 0 || i == from + places - 1), more, first, i)
                left /= 10
            }
            turn(all[from + places], 0, there, more, first, from + places)
        }
        set(0, HOURS, h, h > 0)
        set(HOURS + 1, 2, m, minutes)
        set(HOURS + 4, 2, s, seconds)
    }

    private fun turn(wheel: Wheel, figure: Int, there: Boolean, more: Boolean, first: Boolean, place: Int) {
        if (there && wheel.figures[wheel.to] != figure) {
            if (!wheel.shown || first) {
                // It wasn't there, and comes with the right one on it.
                wheel.figures.clear()
                wheel.to = 0
                wheel.figures[0] = figure
                scope.launch { wheel.at.snapTo(0f) }
            } else {
                wheel.to += if (more) 1 else -1
                wheel.figures[wheel.to] = figure
                wheel.figures.keys.removeAll { it < wheel.to - 6 || it > wheel.to + 6 }
                // Each a little after the one before it.
                val to = wheel.to.toFloat()
                scope.launch { wheel.at.animateTo(to, spring(dampingRatio = 0.86f, stiffness = 330f - 14f * place.coerceAtMost(9), visibilityThreshold = 0.002f)) }
            }
        }
        if (wheel.shown != there) {
            wheel.shown = there
            val to = if (there) 1f else 0f
            scope.launch { if (first) wheel.there.snapTo(to) else wheel.there.animateTo(to, spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.002f)) }
        }
    }

    companion object {
        /** A year is 8,760 hours. */
        const val HOURS = 4
    }
}

@Composable
internal fun RollingTime(ms: Long, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val scope = rememberCoroutineScope()
    val wheels = remember { Wheels(scope).also { it.show(ms) } }
    LaunchedEffect(ms) { wheels.show(ms) }
    val density = LocalDensity.current
    val letters: Map<Char, TextLayoutResult> = remember(style, density) {
        "0123456789hms ".associateWith { measurer.measure(it.toString(), style, softWrap = false, maxLines = 1) }
    }
    val tall = letters.getValue('0').size.height
    val said = formatCompact(ms).ifBlank { "0m" }
    Spacer(
        modifier
            .fillMaxWidth()
            .height(with(density) { tall.toDp() })
            .clearAndSetSemantics { contentDescription = said }
            // Its own sheet, for the window's soft edges to be cut out of.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val window = Brush.verticalGradient(
                    0.03f to Color.Transparent, 0.17f to Color.Black, 0.86f to Color.Black, 0.99f to Color.Transparent
                )
                onDrawBehind {
                    var x = 0f
                    wheels.all.forEachIndexed { n, wheel ->
                        val there = wheel.there.value
                        if (there < 0.004f) return@forEachIndexed
                        fun put(c: Char, off: Float, left: Float) {
                            val letter = letters.getValue(c)
                            drawText(letter, color = color, topLeft = Offset(left, off * tall), alpha = there * there)
                        }
                        if (wheel.unit != null) {
                            val wide = letters.getValue(wheel.unit).size.width
                            put(wheel.unit, 0f, x)
                            x += wide * there
                            // A space after the hours, while there are minutes to come.
                            if (wheel.unit == 'h') x += letters.getValue(' ').size.width * min(there, wheels.all[n + 3].there.value)
                            return@forEachIndexed
                        }
                        val at = wheel.at.value
                        val low = floor(at).toInt()
                        val over = at - low
                        val a = wheel.figures[low]
                        val b = wheel.figures[low + 1]
                        val wideA = letters.getValue('0' + (a ?: b ?: 0)).size.width
                        val wideB = letters.getValue('0' + (b ?: a ?: 0)).size.width
                        val wide = wideA + (wideB - wideA) * over
                        if (a != null && over < 0.995f) put('0' + a, -over, x + (wide - wideA) / 2f)
                        if (b != null && over > 0.005f) put('0' + b, 1f - over, x + (wide - wideB) / 2f)
                        x += wide * there
                    }
                    drawRect(window, blendMode = BlendMode.DstIn)
                }
            }
    )
}
