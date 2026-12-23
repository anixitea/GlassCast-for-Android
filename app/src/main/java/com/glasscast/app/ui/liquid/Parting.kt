package com.glasscast.app.ui.liquid

import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/*
 * Drops letting go of each other (2.7): Simple Menu's buttons, as they come
 * out of the finger or the ⋯.
 *
 * Raising and lowering the group's melt joins them well and parts them badly.
 * A smooth minimum keeps a neck 20dp wide right up to the pull that can just
 * hold it, and has none a hair under that. So with the melt falling as they
 * settled, all four necks went from thick to gone inside two frames, at the
 * same moment, and a smooth 90 frames a second looked like it had skipped.
 *
 * So each pair parts on a clock of its own, and what it's given is how wide
 * its neck is. A thread between the two has whatever width that takes, let
 * into both of them: it thins at an even pace, comes apart in the middle, and
 * draws back into each, and the two are round again a moment later. One pair
 * after another, from the first that arrived.
 */
internal object Parting {
    /** How far off two drops join while they're one body, in dp. */
    const val PULL = 26f

    /** And the most of it that's left once only the thread is between them. */
    private const val HOLD = 18f

    /** The three parts of it, in ms: the neck thinning, the thread drawing back, both of them rounding off. */
    private const val THIN = 150f
    private const val BACK = 45f
    private const val ROUND = 130f

    /** All of it, and how long after a drop sets off its neck begins to thin. */
    const val LONG = (THIN + BACK + ROUND).toInt()
    const val AFTER = 115L

    /** The same for the last one out, letting go of the finger's own bead: it's on its way by then, and the thread is a long one. */
    private const val BEAD_THIN = 95f
    private const val BEAD_BACK = 70f
    private const val BEAD_HOLD = 22f
    private const val BEAD_NECK = 17f
    const val BEAD_LONG = (BEAD_THIN + BEAD_BACK).toInt()
    const val BEAD_AFTER = 70L

    private val thinning = CubicBezierEasing(0.30f, 0.10f, 0.75f, 0.92f)
    private val leaving = CubicBezierEasing(0.20f, 0.20f, 0.60f, 0.95f)

    /** How far off a drop still joins the one before it, [ms] into letting go, with [gap] between their edges. */
    fun pull(ms: Float, gap: Float): Float {
        if (ms <= 0f) return PULL
        // Never so much that the two hold on by that alone.
        val hold = (1.75f * gap).coerceIn(6f, HOLD)
        val x = ms / THIN
        return if (x < 1f) PULL + (hold - PULL) * smooth(0f, 0.6f, x)
        else hold * (1f - smooth(THIN + BACK, THIN + BACK + ROUND, ms))
    }

    /**
     * Half the width of the thread between two drops [apart] and about
     * [radius] round, [ms] into letting go, or NaN when it takes none.
     */
    fun thread(ms: Float, apart: Float, radius: Float, pull: Float): Float {
        if (ms <= 0f || ms >= THIN + BACK) return Float.NaN
        val far = apart / 2f - radius - pull / 4f
        if (ms >= THIN) return half(-far * easeOut((ms - THIN) / BACK), apart, radius, pull, pull)
        // As wide as it was when it began, for how near they are now.
        val whole = sqrt(max(0f, (radius + PULL / 4f) * (radius + PULL / 4f) - apart * apart / 4f))
        return half(whole * (1f - thinning.transform(ms / THIN)), apart, radius, pull, pull)
    }

    /** The same between the finger's bead and the last drop out of it. */
    fun beadThread(ms: Float, apart: Float, radius: Float, pull: Float): Float {
        if (ms <= 0f || ms >= BEAD_THIN + BEAD_BACK) return Float.NaN
        val far = (apart / 2f - radius - pull / 4f).coerceAtMost(BEAD_HOLD * 0.98f)
        if (ms >= BEAD_THIN) return half(-far * easeOut((ms - BEAD_THIN) / BEAD_BACK), apart, radius, pull, BEAD_HOLD)
        return half(BEAD_NECK * (1f - leaving.transform(ms / BEAD_THIN)), apart, radius, pull, BEAD_HOLD)
    }

    /** How far the bead's thread is let into the bead and the drop. */
    const val BEAD_PULL = BEAD_HOLD

    /**
     * The thread that leaves a neck [neck] dp wide each side of the line
     * between the two, once it has been let into them by [into]; under 0, how
     * far the two halves of it have drawn back. The smooth minimum's own sum,
     * turned round to answer for the thread.
     */
    private fun half(neck: Float, apart: Float, radius: Float, pull: Float, into: Float): Float {
        // How far the neck's edge is from what the two drops make by themselves.
        val off = if (neck > 0f) hypot(apart / 2f, neck) - radius - pull / 4f else apart / 2f - radius - pull / 4f + neck
        if (off <= 0f || off >= into) return Float.NaN
        return neck - (into + off - 2f * sqrt(into * off))
    }

    private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t)
}
