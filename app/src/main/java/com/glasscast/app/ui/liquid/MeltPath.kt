package com.glasscast.app.ui.liquid

import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/*
 * Melting without glass (2.7.5).
 *
 * Melt.kt joins pieces of glass in a shader, over a page it bends. What's a
 * flat color, in a list or in a look that has no glass, melts by the same rule
 * worked out here and filled as a path: how far outside each shape a point is,
 * and a smooth minimum of those. Every shape made this way is the same above
 * a line as below it, so the outline is one height for each place along that
 * line ([outline]). Up and down is the same turned on its side.
 */

/** How far [x], [y] is outside a box round [cx] on the line, [hx] by [hy] each way, with [r] corners. */
internal fun boxOff(x: Float, y: Float, cx: Float, hx: Float, hy: Float, r: Float): Float {
    val c = min(r, min(hx, hy))
    val qx = abs(x - cx) - hx + c
    val qy = abs(y) - hy + c
    return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - c
}

/** The same for a rope along the line, [r] thick each way. */
internal fun ropeOff(x: Float, y: Float, from: Float, to: Float, r: Float) = hypot(x - x.coerceIn(from, max(from, to)), y) - r

/** The nearer of the two, and nearer still where both are: [pull] is how far off they feel each other. */
internal fun joined(a: Float, b: Float, pull: Float): Float {
    if (pull < 0.01f) return min(a, b)
    val h = max(pull - abs(a - b), 0f) / pull
    return min(a, b) - h * h * pull * 0.25f
}

/** How far from the line the edge is at [x], up to [most], for a shape that's inside where [off] is under 0. */
internal inline fun halfAt(x: Float, most: Float, off: (Float, Float) -> Float): Float {
    var inside = 0f
    var outside = most
    if (off(x, outside) <= 0f) return outside
    repeat(13) {
        val m = (inside + outside) / 2f
        if (off(x, m) <= 0f) inside = m else outside = m
    }
    return inside
}

/** Where along the line the edge is, between a place [outside] and one [inside]. */
internal inline fun edgeBetween(outside: Float, inside: Float, off: (Float, Float) -> Float): Float {
    var a = outside
    var b = inside
    repeat(12) {
        val m = (a + b) / 2f
        if (off(m, 0f) <= 0f) b = m else a = m
    }
    return b
}

/**
 * Adds to [path] everything of a shape between [from] and [to], in pieces if
 * it has come apart. [off] is in dp; [put] turns a place along the line and a
 * distance from it into the path's own, so a shape can lie any way up.
 */
internal inline fun outline(
    path: Path, from: Float, to: Float, most: Float,
    steps: Int = 40, fine: Int = 40,
    off: (Float, Float) -> Float,
    put: (Float, Float, (Float, Float) -> Unit) -> Unit
) {
    var was = from
    var open = Float.NaN
    for (i in 1..steps + 1) {
        val x = from + (to - from) * i / steps
        val filled = i <= steps && off(x, 0f) <= 0f
        if (filled && open.isNaN()) open = edgeBetween(was, x, off)
        else if (!filled && !open.isNaN()) {
            val end = edgeBetween(x, was, off)
            put(open, 0f) { a, b -> path.moveTo(a, b) }
            // Closer together toward the round ends.
            for (n in 1 until fine) {
                val at = open + (end - open) * (0.5f - 0.5f * cos(PI.toFloat() * n / fine))
                val h = halfAt(at, most, off)
                put(at, -h) { a, b -> path.lineTo(a, b) }
            }
            put(end, 0f) { a, b -> path.lineTo(a, b) }
            for (n in fine - 1 downTo 1) {
                val at = open + (end - open) * (0.5f - 0.5f * cos(PI.toFloat() * n / fine))
                val h = halfAt(at, most, off)
                put(at, h) { a, b -> path.lineTo(a, b) }
            }
            path.close()
            open = Float.NaN
        }
        was = x
    }
}
