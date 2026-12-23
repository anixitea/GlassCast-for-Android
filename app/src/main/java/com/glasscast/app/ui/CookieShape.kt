package com.glasscast.app.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

const val CookieLobes = 9
const val CookieDepth = 0.06f

/**
 * A scalloped circle — Material 3 Expressive's "cookie".
 *
 * Built by one function for both jobs, the clip and the progress ring, so the
 * two can never disagree. The first version drew its progress as a plain circle
 * around a scalloped cover, and the mismatch showed all the way round; now the
 * ring is the same curve as the clip, just larger.
 *
 * The path starts at twelve o'clock and runs clockwise, so a PathMeasure
 * segment from 0 reads as progress from the top. [rotation] turns the lobes
 * only — the start point stays at the top, so the progress arc doesn't wander
 * as the edge spins.
 */
fun cookiePath(
    width: Float,
    height: Float,
    rotation: Float = 0f,
    inset: Float = 0f,
    lobes: Int = CookieLobes,
    depth: Float = CookieDepth,
    /** Points around the edge. 216 suits a large cover; a small bubble needs far fewer. */
    steps: Int = 216
): Path {
    val cx = width / 2f
    val cy = height / 2f
    // Shrunk by the depth so the lobes' crests land on the (inset) bounds.
    val base = (min(cx, cy) - inset) / (1f + depth)
    val path = Path()
    for (i in 0..steps) {
        val t = (-PI / 2 + 2 * PI * i / steps).toFloat()
        val r = base * (1f + depth * cos(lobes * (t + rotation)))
        val x = cx + r * cos(t)
        val y = cy + r * sin(t)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

class CookieShape(
    private val rotation: Float = 0f,
    private val inset: Float = 0f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = cookiePath(size.width, size.height, rotation, inset)
        path.close()
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is CookieShape && other.rotation == rotation && other.inset == inset

    override fun hashCode(): Int = rotation.hashCode() * 31 + inset.hashCode()
}

/**
 * Material's seven-sided cookie, the bubble's shape in Material Glass: how far
 * its edge is from the middle, [a] radians round from a lobe's crest, as a
 * share of the crest's distance. Arcs of one circle bulge out and of another
 * curve in; [inset] moves both, so a line inside the edge runs parallel to it.
 * The same numbers as the shader's sdCookie.
 */
internal fun cookie7Radius(a: Double, inset: Double = 0.0): Double {
    val lobe = 2.0 * PI / 7.0
    val t = kotlin.math.abs(a - lobe * kotlin.math.floor(a / lobe + 0.5))
    val out = 0.39777 - inset
    val into = 0.39777 + inset
    // Where the two arcs meet.
    val mx = 0.60223 + out * 0.70841
    val my = out * 0.70580
    return if (t <= kotlin.math.atan2(my, mx)) {
        val h = 0.60223 * kotlin.math.sin(t)
        0.60223 * cos(t) + kotlin.math.sqrt((out * out - h * h).coerceAtLeast(0.0))
    } else {
        val f = lobe / 2.0 - t
        val h = 1.29396 * kotlin.math.sin(f)
        1.29396 * cos(f) - kotlin.math.sqrt((into * into - h * h).coerceAtLeast(0.0))
    }
}

/**
 * That cookie round ([cx], [cy]), its crests [radius] out less [inset], [k] of
 * the way from a circle. Starts at the top, clockwise. It takes the place of
 * what [path] had in it: one that's drawn anew every frame would otherwise
 * keep every frame's.
 */
internal fun cookie7Path(path: Path, cx: Float, cy: Float, radius: Float, inset: Float = 0f, turn: Float = 0f, k: Float = 1f, steps: Int = 140) {
    path.rewind()
    val share = (inset / radius).toDouble()
    for (i in 0..steps) {
        val round = 2.0 * PI * i / steps
        val circle = 1.0 - share
        val r = radius * (circle + (cookie7Radius(round + turn, share) - circle) * k)
        val x = (cx + r * kotlin.math.sin(round)).toFloat()
        val y = (cy - r * cos(round)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}
