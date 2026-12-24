package com.glasscast.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.glasscast.app.ui.liquid.MeltScope
import com.glasscast.app.ui.liquid.boxOff
import com.glasscast.app.ui.liquid.joined
import com.glasscast.app.ui.liquid.outline
import com.glasscast.app.ui.liquid.ropeOff
import com.glasscast.app.ui.liquid.smooth
import kotlin.math.min
import kotlin.math.pow

/*
 * What comes out of the top of the screen (2.7.5): the drop a page is pulled
 * down for to refresh it, and the little messages.
 *
 * It's the rows' motion (MeltSwipe) hung from the ceiling. A drop gathers at
 * the screen's edge, under the camera, hangs from a neck, and lets go. Pulled
 * by hand, it lets go at the pull that counts, and then the page refreshes.
 * Finished with, it goes back up and the edge takes it in.
 */
internal class TopDrop {
    /** Where the edge is, in dp from the top of what draws it: 0, or higher up. */
    var edge = 0f

    /** The drop: the middle of it, half as high and half as wide as it is, and its corners. */
    var y = 0f
    var high = 0f
    var wide = 0f

    // The neck: half as thick as it is, and how far it has parted.
    private var neck = 0f
    private var parted = 1f
    private var pullEdge = 0f
    private var pullDrop = 0f

    /** The bottom of it. */
    val foot: Float get() = y + high

    /** Still hanging: [t] of the way to letting go, on its way to [rest] below the edge and [r] round. */
    fun hang(t: Float, rest: Float, r: Float) {
        val k = t.coerceIn(0f, 1f)
        val end = (rest + r) * (1f - (1f - k).pow(1.6f))
        high = r * (0.42f + 0.58f * smooth(0f, 0.7f, k))
        wide = high * (1f + 0.55f * (1f - smooth(0f, 0.55f, k)))
        y = edge + end - high
        neck = mix(wide * 0.94f, 2.6f, smooth(0.22f, 0.98f, k).pow(0.8f))
        parted = 0f
        pullEdge = min(26f, 1.4f * end)
        pullDrop = min(22f, 1.2f * end)
    }

    /** On its own, [apart] of the way to being rid of the neck, its middle [down] below the edge, and still [shake]ing from it. */
    fun loose(down: Float, halfHigh: Float, halfWide: Float, apart: Float, shake: Float) {
        high = halfHigh * (1f + shake)
        wide = halfWide * (1f - 0.5f * shake * min(1f, halfHigh / halfWide))
        y = edge + down
        neck = 2.6f
        parted = apart
        pullEdge = 26f
        pullDrop = 22f
    }

    private fun off(a: Float, b: Float): Float {
        var top = a - edge
        var drop = boxOff(a, b, y, high, wide, 99f)
        val from = edge + 0f
        val until = y - high
        if (parted <= 0f) top = joined(top, ropeOff(a, b, edge - 20f, y, neck), pullEdge)
        else if (parted < 1f && until > from) {
            val cut = from + (until - from) * 0.45f
            top = joined(top, ropeOff(a, b, edge - 20f, mix(cut - neck, from - neck - 5f, parted), neck), pullEdge)
            drop = joined(drop, ropeOff(a, b, mix(cut + neck, until + neck + 5f, parted), y, neck), pullDrop)
            return joined(top, drop, pullDrop * smooth(20f, 6f, until - from))
        }
        return joined(top, drop, pullDrop)
    }

    /** Into [path], with its middle [x] px across. */
    fun trace(path: Path, x: Float, density: Float) {
        path.rewind()
        outline(path, edge - 1f, foot + 7f, maxOf(wide, 40f) + 34f, off = ::off) { a, b, put -> put(x + b * density, a * density) }
    }

    /** As pieces of glass, its middle at [x], in dp. */
    fun glass(to: MeltScope, x: Float, color: Color, strength: Float, ink: Color, corner: Float = 99f) {
        val from = edge
        val until = y - high
        // The edge itself, out of sight but for what hangs from it.
        to.piece(x - 150f, edge - 60f, 300f, 60f, color, strength, ink, corner = 0f)
        if (parted <= 0f) to.thread(x, edge - 20f, x, y, neck, pullEdge)
        else if (parted < 1f && until > from) {
            val cut = from + (until - from) * 0.45f
            val end = mix(cut - neck, from - neck - 5f, parted)
            if (end > edge - 20f) to.thread(x, edge - 20f, x, end, neck, pullEdge)
        }
        to.piece(
            x - wide, y - high, wide * 2f, high * 2f, color, strength, ink, corner = corner,
            pull = if (parted in 0.001f..0.999f) pullDrop * smooth(20f, 6f, until - from) else pullDrop
        )
        if (parted > 0f && parted < 1f && until > from) {
            val cut = from + (until - from) * 0.45f
            val start = mix(cut + neck, until + neck + 5f, parted)
            if (start < y) to.thread(x, start, x, y, neck, pullDrop)
        }
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
}
