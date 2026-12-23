package com.glasscast.app.ui.scenery

import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The drawn backgrounds (Settings > Background; 2.7), a set made for each
 * look, and the drawn skies the weather one uses.
 *
 * Each is three layers, far to near, on a clear ground, in a space 891 high
 * with 40 to spare at each side, for the layers to slide in as the tabs change
 * (Scenery.kt). A page's big title sits on the picture's
 * own ground: nothing is drawn in its corner, however far a layer moves
 * ([Stage.free]).
 *
 * A thing that belongs together (a fruit and its leaves) is on one layer, so
 * it moves as one.
 */

/** A phone's screen, with the 40 to spare at each side. */
internal const val PANEL = 491f
internal const val TALL = 891f

/**
 * The space a scene is drawn in: always [TALL] high, and as wide as the screen
 * makes it. [clear] and [title]: how far down and across the title's corner is
 * kept empty, the status bar with it.
 */
internal class Stage(val w: Float, val clear: Float, val title: Float, val dark: Boolean) {
    val h = TALL
    val panels = max(1, Math.round(w / PANEL))
    val grown = max(1f, w / (PANEL * panels))

    /** A wide screen: what's laid out by hand has another layout there, or lies on its side (Broad.kt). */
    val broad = panels > 1

    fun free(x: Float, y: Float, r: Float, layer: Int): Boolean = y - r > clear || x - r > 40f + title + SLACK[layer]

    /** Where something laid out by hand goes: its place under a bare screen's title, let down as far as the status bar has let the title down, and less toward the foot. */
    fun low(y: Float): Float = if (broad) y else y + (clear - 116f) * max(0f, 1f - max(0f, y) / 640f)

    /** A brick grid with some play in it: even cover, no rows to see. */
    inline fun bricks(r: Rng, jitter: Float, each: (x: Float, y: Float, i: Int, n: Int) -> Unit) {
        // Three across and seven down on a phone, and as many more as a wider or taller screen has room for.
        val cols = max(3, Math.round(w / 164f))
        val rows = max(7, Math.round(h / 127f))
        var n = 0
        for (y in 0 until rows) for (x in 0 until cols + y % 2) {
            val cw = w / cols
            val ch = h / rows
            each((x + if (y % 2 == 1) 0f else 0.5f) * cw + r.of(-jitter, jitter), (y + 0.5f) * ch + r.of(-jitter, jitter), y * 7 + x, n++)
        }
    }

    companion object {
        private val SLACK = floatArrayOf(8f, 18f, 36f)
    }
}

/** One layer of a scene onto a [Pen], 0 the furthest. */
internal typealias Scene = Pen.(layer: Int, s: Stage) -> Unit

// ---- Original ----

private class Leaf(val body: String, val under: String, val rib: String)

private fun Pen.leaf(l: Float, w: Float, g: Leaf) {
    val shape: Path.() -> Unit = {
        moveTo(0f, 0f); cubicTo(l * .22f, -w, l * .7f, -w * .95f, l, 0f); cubicTo(l * .7f, w * .95f, l * .22f, w, 0f, 0f)
    }
    fill(g.body, shape)
    clip(shape) { fill(g.under) { moveTo(0f, 0f); quadTo(l * .5f, w * .1f, l, 0f); lineTo(l, w * 1.2f); lineTo(0f, w * 1.2f); close() } }
    line(g.rib, 1.1f) {
        moveTo(l * .04f, 0f); quadTo(l * .5f, w * .1f, l * .93f, 0f)
        for (i in 1..4) {
            val x = l * (.14f + i * .15f)
            moveTo(x, w * .05f); lineTo(x + l * .10f, -w * .44f); moveTo(x, w * .05f); lineTo(x + l * .10f, w * .50f)
        }
    }
}

/** A kind of fruit: whole, cut, its blossom, a loose leaf, and the leaves it hangs by. */
private class Fruit(
    /** How far one leans either way; null, any way up. */
    val lean: Float? = null,
    val whole: Pen.(Rng, Boolean) -> Unit,
    val cut: Pen.() -> Unit,
    val flower: Pen.(Boolean) -> Unit,
    val leaf: Pen.(Leaf) -> Unit,
    val sprig: Pen.((Int) -> Leaf) -> Unit
)

private val DayLeaves = listOf(Leaf("#4fb072", "#3c9860", "#a5dcb1"), Leaf("#7ccb7b", "#62b766", "#c6ecc0"), Leaf("#2f9d78", "#258565", "#8fd4bb"))
private val NightLeaves = listOf(Leaf("#2c7d50", "#22663f", "#62a878"), Leaf("#3f9a5c", "#2f7f49", "#86c795"), Leaf("#1f6b54", "#175542", "#4d9a80"))

/** Fruit, a cut one now and then, blossom and leaves, scattered the same way for every kind. */
private fun grove(seed: Int, fruit: Fruit): Scene = { layer, s ->
    val g = if (s.dark) NightLeaves else DayLeaves
    s.bricks(Rng(seed), 20f) { x, y, i, n ->
        val r = Rng(seed * 977 + n * 131)
        val a = if (fruit.lean != null) r.of(-fruit.lean, fruit.lean) else r.to(TURN)
        val k = r.of(.94f, 1.16f)
        val cut = i % 5 == 2
        val on = 1 + (n * 5 shr 1) % 2
        val zx = x + 78f; val zy = y + r.of(-30f, 30f); val za = r.to(TURN); val zs = r.of(.7f, 1f)
        val fx = x + 74f + r.of(-8f, 8f); val fy = y + r.of(-26f, 26f); val fa = r.to(TURN); val fs = r.of(.75f, 1.05f)
        if (layer == 0 && s.free(zx, zy, 44f, layer)) {
            alpha = if (s.dark) .55f else .45f
            at(zx, zy, za, zs) { fruit.leaf(this, g[(i + 1) % 3]) }
            alpha = 1f
        }
        if (layer == on && s.free(x, y, if (cut) 40f else 60f, layer)) at(x, y, a, k) {
            if (cut) fruit.cut(this) else {
                fruit.sprig(this) { m -> g[(i + m) % 3] }
                fruit.whole(this, r, s.dark)
            }
        }
        if (layer == 3 - on && s.free(fx, fy, 20f, layer)) at(fx, fy, fa, fs) { fruit.flower(this, s.dark) }
    }
}

private val Lemon = Fruit(
    whole = { r, _ ->
        val shape: Path.() -> Unit = {
            moveTo(-40f, 0f); cubicTo(-39f, -25f, 18f, -37f, 36f, -10f); quadTo(41f, -7f, 47f, -1f); quadTo(42f, 8f, 36f, 10f); cubicTo(18f, 37f, -39f, 27f, -40f, 0f)
        }
        fill("#ffd333", shape)
        clip(shape) {
            ell("#f4b21f", 8f, 28f, 52f, 22f, -.05f); ell("#ffde57", -4f, -10f, 36f, 17f, -.10f); ell("#fff0a0", -14f, -16f, 15f, 6f, -.2f)
            repeat(26) { ell("#e9a91a66", r.of(-34f, 34f), r.of(-22f, 24f), .9f, .9f) }
        }
        ell("#fffbe2", -21f, -18f, 4.5f, 2f, -.35f)
    },
    cut = {
        at(0f, 0f, 0f, 1.12f) {
            ell("#ffcf2b", 0f, 0f, 27f, 27f); ell("#fff6cf", 0f, 0f, 24f, 24f)
            for (i in 0 until 9) at(0f, 0f, i / 9f * TURN) {
                fill(if (i % 2 == 1) "#ffdd4d" else "#ffe372") { moveTo(3f, 0f); lineTo(18f, -5.2f); quadTo(23f, 0f, 18f, 5.2f); close() }
            }
            ell("#fffdf0", -9f, -13f, 4f, 1.8f, -.6f)
        }
    },
    flower = { d ->
        for (i in 0 until 5) at(0f, 0f, i / 5f * TURN) { ell(if (d) "#ffe6ee" else "#ffdfe9", 10.5f, 0f, 9.6f, 6.8f); ell(if (d) "#fff8fa" else "#fff3f7", 12f, -1f, 7.4f, 4.8f) }
        ell("#ffb63d", 0f, 0f, 4.4f, 4.4f)
        for (i in 0 until 6) ell("#f08f2e", cos(i * TURN / 6) * 5.6f, sin(i * TURN / 6) * 5.6f, 1.1f, 1.1f)
    },
    leaf = { g -> leaf(46f, 15f, g) },
    sprig = { g -> SprigLemon.forEachIndexed { n, (b, k) -> at(-34f, 0f, b, k) { leaf(54f, 18f, g(n)) } } }
)
private val SprigLemon = listOf(-2.75f to 1.08f, 2.55f to .92f, -2.1f to .7f)

private val PeachShape: Path.() -> Unit = {
    moveTo(-3f, -30f); cubicTo(-13f, -40f, -39f, -32f, -38f, -3f); cubicTo(-37f, 22f, -17f, 36f, 1f, 35f); cubicTo(20f, 36f, 38f, 21f, 38f, -4f); cubicTo(38f, -31f, 13f, -39f, -3f, -30f)
}
private val PeachPits = listOf(floatArrayOf(-5f, -6f, 4f), floatArrayOf(3f, -8f, 4f), floatArrayOf(-1f, 2f, 5f), floatArrayOf(6f, 3f, 3f), floatArrayOf(-6f, 8f, 3f), floatArrayOf(3f, 10f, 3f))
private val SprigPeach = listOf(-2.62f to 1.02f, -.62f to .94f, -2.0f to .72f)

/** A warm cheek, a seam, and long thin leaves. */
private val Peach = Fruit(
    whole = { r, _ ->
        line("#8a5a3c", 4.4f) { moveTo(-2f, -27f); quadTo(-1f, -36f, 4f, -41f) }
        fill("#ffb47c", PeachShape)
        clip(PeachShape) {
            ell("#ff9a72", 22f, 10f, 34f, 38f, .2f); ell("#ff7f6d", 31f, 15f, 27f, 33f, .2f); ell("#ffcf9c", -19f, -9f, 17f, 21f, .25f); ell("#ffe3bd", -23f, -15f, 8f, 11f, .35f)
            for (i in 0 until 34) ell(if (i % 2 == 1) "#ffe9cf77" else "#ef695e55", r.of(-34f, 36f), r.of(-30f, 32f), .9f, .9f)
            fill("#e95f5a") { moveTo(-3f, -31f); cubicTo(12f, -20f, 16f, 6f, 5f, 27f); cubicTo(11f, 4f, 7f, -17f, -3f, -31f) }
        }
        ell("#fff6e6", -24f, -19f, 4.2f, 2.2f, -.9f)
    },
    cut = {
        fill("#ff8f6e", PeachShape)
        at(0f, .5f, 0f, .90f) { fill("#ffe2a4", PeachShape) }
        at(0f, .5f, 0f, .80f) { fill("#ffd68a", PeachShape) }
        for (i in 0 until 22) { val a = i / 22f * TURN; line("#ffebbd", 1.3f) { moveTo(cos(a) * 17f, sin(a) * 19f + 1f); lineTo(cos(a) * 26f, sin(a) * 26f + 1f) } }
        ell("#ff9b63", 0f, 1f, 16.5f, 19f); ell("#a9552f", 0f, 1f, 12f, 15f)
        clip({ addOval(-12f, -14f, 12f, 16f, Path.Direction.CW) }) {
            ell("#c4703f", -4f, -3f, 8f, 11f)
            PeachPits.forEach { (x, y, l) -> line("#7d3a1e", 1.7f) { moveTo(x, y - l * .6f); quadTo(x + 2f, y, x, y + l * .6f) } }
        }
    },
    flower = { d ->
        for (i in 0 until 5) at(0f, 0f, i / 5f * TURN) { ell(if (d) "#ff9dbb" else "#ffb0c8", 11f, 0f, 9.4f, 7.8f); ell(if (d) "#ffc4d6" else "#ffd2df", 12.6f, -.8f, 6.6f, 5.4f) }
        for (i in 0 until 10) { val a = i / 10f * TURN; val l = if (i % 2 == 1) 8.6f else 6.4f; line("#e4577f", .9f) { moveTo(0f, 0f); lineTo(cos(a) * l, sin(a) * l) }; ell("#ffd166", cos(a) * l, sin(a) * l, 1.3f, 1.3f) }
        ell("#d94474", 0f, 0f, 2.6f, 2.6f)
    },
    leaf = { g -> leaf(54f, 11.5f, g) },
    sprig = { g -> SprigPeach.forEachIndexed { n, (b, k) -> at(2f, -27f, b, k) { leaf(62f, 13f, g(n)) } } }
)

private val BerryShape: Path.() -> Unit = {
    moveTo(0f, -27f); cubicTo(16f, -36f, 36f, -27f, 34f, -7f); cubicTo(32f, 13f, 13f, 31f, 2f, 38f); quadTo(0f, 39.5f, -2f, 38f); cubicTo(-13f, 31f, -32f, 13f, -34f, -7f); cubicTo(-36f, -27f, -16f, -36f, 0f, -27f)
}

private fun Pen.toothed(l: Float, w: Float, g: Leaf) {
    val shape: Path.() -> Unit = {
        moveTo(0f, 0f)
        for (side in intArrayOf(1, -1)) for (i in 0..7) {
            val t = if (side > 0) i / 7f else 1f - i / 7f
            val h = max(0f, sin(min(1f, t * 1.04f) * PI.toFloat())).pow(.72f) * w * side
            val x = l * t
            if (i > 0) lineTo(x - l * .025f * side, h * 1.10f)
            lineTo(x + l * .012f * side, h * .94f)
        }
        close()
    }
    fill(g.body, shape)
    clip(shape) { fill(g.under) { moveTo(0f, 0f); lineTo(l, 0f); lineTo(l, w * 1.3f); lineTo(0f, w * 1.3f); close() } }
    line(g.rib, 1.1f) {
        moveTo(1f, 0f); lineTo(l * .93f, 0f)
        for (i in 1..5) {
            val x = l * (.06f + i * .13f)
            val h = w * .72f * sin(PI.toFloat() * (x / l + .1f))
            moveTo(x, 0f); lineTo(x + l * .12f, -h); moveTo(x, 0f); lineTo(x + l * .12f, h)
        }
    }
}

private fun Pen.berryCap() {
    line("#3f9f58", 3.6f) { moveTo(0f, -26f); quadTo(1f, -37f, 8f, -43f) }
    for (i in 0 until 7) at(0f, -27f, -.36f + i / 6f * (PI.toFloat() + .72f)) {
        fill(if (i % 2 == 1) "#66bd6b" else "#3f9f58") { moveTo(0f, -4.4f); quadTo(14f, -7.4f, if (i % 2 == 1) 19f else 24f, 1f); quadTo(12f, 5.6f, 0f, 4.4f); close() }
    }
}
private val SprigBerry = listOf(-2.72f to .98f, -.42f to .98f, -1.56f to 1.08f)

/** Seeds in rows that lean the same way, a green cap, and leaves in threes. */
private val Strawberry = Fruit(
    lean = 1.05f,
    whole = { _, _ ->
        fill("#f43d50", BerryShape)
        clip(BerryShape) {
            ell("#d62a46", 25f, 13f, 21f, 44f, .42f); ell("#ff6a6f", -15f, -9f, 14f, 20f, .2f)
            for (j in 0 until 8) for (i in -4..4) {
                val y = -21f + j * 8f
                val x = (i + if (j % 2 == 1) .5f else 0f) * 11.4f * (1f - max(0f, y) * .009f)
                at(x, y, -x * .012f) { ell("#b81e3b77", .4f, 1f, 2f, 2.7f); ell("#ffdc7d", 0f, 0f, 1.45f, 2.2f) }
            }
        }
        ell("#ffd2cf", -21f, -15f, 5f, 2.4f, -1.05f)
        berryCap()
    },
    cut = {
        fill("#f43d50", BerryShape)
        at(0f, .5f, 0f, .87f) { fill("#ff8a88", BerryShape) }
        at(0f, 0f, 0f, .73f) { fill("#ffc3ba", BerryShape) }
        for (i in 0 until 18) { val a = i / 18f * TURN; line("#ffe9e1", 1.5f) { moveTo(cos(a) * 11f, -3f + sin(a) * 13f); lineTo(cos(a) * 21f, -1f + sin(a) * 23f) } }
        at(0f, -3f, 0f, .40f) { fill("#fff4ec", BerryShape) }
        at(0f, -2f, 0f, .20f) { fill("#ff9d96", BerryShape) }
        berryCap()
    },
    flower = { d ->
        for (i in 0 until 5) at(0f, 0f, (i + .5f) / 5f * TURN) { fill(if (d) "#3f8f56" else "#8bcf90") { moveTo(0f, -3f); lineTo(19f, 0f); lineTo(0f, 3f); close() } }
        for (i in 0 until 5) at(0f, 0f, i / 5f * TURN) { ell(if (d) "#e7e2f0" else "#ece8f6", 10.6f, .8f, 8.6f, 8.2f); ell("#ffffff", 11.2f, -.6f, 7.4f, 6.8f) }
        ell("#f6b52c", 0f, 0f, 5.6f, 5.6f)
        for (i in 0 until 12) { val q = if (i % 2 == 1) 3f else 5.6f; ell(if (i % 2 == 1) "#ffe07a" else "#e79a1c", cos(i * TURN / 12) * q, sin(i * TURN / 12) * q, 1.2f, 1.2f) }
    },
    leaf = { g -> toothed(44f, 15f, g) },
    sprig = { g ->
        SprigBerry.forEachIndexed { n, (b, k) ->
            at(0f, -26f, b, k) {
                line(g(n).under, 2.4f) { moveTo(0f, 0f); lineTo(16f, 0f) }
                at(13f, 0f) { toothed(46f, 17.5f, g(n)) }
            }
        }
    }
)

private val AppleShape: Path.() -> Unit = {
    moveTo(0f, -23f); cubicTo(9f, -34f, 39f, -32f, 37f, -2f); cubicTo(36f, 19f, 20f, 37f, 8f, 34.5f); quadTo(0f, 31.5f, -8f, 34.5f); cubicTo(-20f, 37f, -36f, 19f, -37f, -2f); cubicTo(-39f, -32f, -9f, -34f, 0f, -23f)
}
private val SprigApple = listOf(-2.66f to .9f, -.52f to 1.0f, -1.98f to .66f)

/** Shoulders, a dimple, and a cut one with its core. */
private val Apple = Fruit(
    lean = 1.5f,
    whole = { r, _ ->
        fill("#a5d84a", AppleShape)
        clip(AppleShape) {
            ell("#84c23a", 27f, 12f, 25f, 41f, .22f); ell("#c4ea74", -17f, -5f, 15f, 22f, .16f); ell("#dcf5a0", -21f, -11f, 7f, 12f, .25f)
            repeat(26) { ell("#eefac6aa", r.of(-33f, 34f), r.of(-28f, 31f), .95f, .95f) }
            ell("#6fab2f", 0f, -27f, 15f, 6.4f); ell("#8cc741", 0f, -29.6f, 14f, 5f)
        }
        line("#7b5232", 3.8f) { moveTo(0f, -24f); quadTo(1f, -36f, 7f, -42f) }
        ell("#fbffe9", -23f, -17f, 4.6f, 2.2f, -1f)
    },
    cut = {
        line("#7b5232", 3.6f) { moveTo(0f, -23f); quadTo(1f, -35f, 6f, -41f) }
        fill("#8fcd42", AppleShape)
        at(0f, .5f, 0f, .91f) { fill("#fdfbe2", AppleShape); clip(AppleShape) { ell("#f3f0c6", 24f, 15f, 17.6f, 37f, .25f) } }
        line("#d9dc97", 1.7f) { moveTo(0f, -18f); cubicTo(-21f, -15f, -20f, 16f, 0f, 22f); cubicTo(20f, 16f, 21f, -15f, 0f, -18f) }
        for (m in intArrayOf(-1, 1)) {
            fill("#ebe6ae") { moveTo(0f, -9f); cubicTo(m * 13f, -8f, m * 13f, 10f, 0f, 13f); cubicTo(m * 3f, 6f, m * 3f, -3f, 0f, -9f) }
            at(m * 5f, 2f, m * .22f) {
                fill("#6d3f23") { moveTo(0f, -7f); cubicTo(4.4f, -1f, 3.6f, 5.6f, 0f, 6f); cubicTo(-3.6f, 5.6f, -4.4f, -1f, 0f, -7f) }
                ell("#a26a42", -1f, .4f, .9f, 2.4f)
            }
        }
    },
    flower = { d ->
        for (i in 0 until 5) at(0f, 0f, i / 5f * TURN) { ell(if (d) "#ffc9d8" else "#ffd0dd", 11.2f, 0f, 9.8f, 7.6f); ell(if (d) "#fff5f8" else "#ffffff", 10.4f, -.4f, 8f, 5.8f) }
        for (i in 0 until 9) { val a = i / 9f * TURN; line("#b7d46a", .9f) { moveTo(0f, 0f); lineTo(cos(a) * 6.4f, sin(a) * 6.4f) }; ell("#ffcf4a", cos(a) * 6.6f, sin(a) * 6.6f, 1.5f, 1.5f) }
        ell("#d8e88a", 0f, 0f, 2.4f, 2.4f)
    },
    leaf = { g -> leaf(44f, 17f, g) },
    sprig = { g -> SprigApple.forEachIndexed { n, (b, k) -> at(1f, -27f, b, k) { leaf(52f, 20f, g(n)) } } }
)

internal val Lemons: Scene = grove(41, Lemon)
internal val Peaches: Scene = grove(58, Peach)
internal val Strawberries: Scene = grove(23, Strawberry)
internal val GreenApples: Scene = grove(86, Apple)

// ---- Wildflowers ----

private val Flowers: List<Pen.(Boolean) -> Unit> = listOf(
    // A daisy.
    { d ->
        for (i in 0 until 14) at(0f, 0f, i / 14f * TURN) { ell(if (i % 2 == 1) (if (d) "#e9e6f6" else "#e9e4fb") else (if (d) "#fbf9ff" else "#f7f4ff"), 21f, 0f, 14f, 5.2f) }
        ell("#ffc22e", 0f, 0f, 9.5f, 9.5f); ell("#f59d1c", 1.6f, 2f, 6.6f, 6.2f); ell("#ffdc75", -3f, -3.4f, 3f, 2.4f)
    },
    // A poppy.
    {
        for ((k, a) in listOf("#e2402f" to 0f, "#f0503a" to 2.2f, "#ff6a4d" to 4.1f)) at(0f, 0f, a) {
            fill(k) { moveTo(0f, 4f); cubicTo(-34f, 4f, -34f, -36f, -6f, -34f); cubicTo(2f, -40f, 38f, -34f, 28f, -4f); cubicTo(24f, 8f, 8f, 6f, 0f, 4f) }
        }
        ell("#3a1730", 0f, 0f, 8f, 8f)
        for (i in 0 until 10) ell("#ffd97a", cos(i * TURN / 10) * 11f, sin(i * TURN / 10) * 11f, 1.5f, 1.5f)
        ell("#6b3b52", -2f, -2f, 3f, 3f)
    },
    // A cornflower.
    {
        for (i in 0 until 11) at(0f, 0f, i / 11f * TURN) {
            fill(if (i % 2 == 1) "#4a6ef0" else "#6d8dff") { moveTo(2f, 0f); lineTo(20f, -8f); lineTo(23f, -3f); lineTo(28f, 0f); lineTo(23f, 3f); lineTo(20f, 8f); close() }
        }
        ell("#3a3fb4", 0f, 0f, 7.5f, 7.5f)
        for (i in 0 until 7) ell("#c9b4ff", cos(i * TURN / 7) * 5f, sin(i * TURN / 7) * 5f, 1.4f, 1.4f)
    },
    // A tulip.
    {
        fill("#f0609a") { moveTo(-17f, -24f); cubicTo(-26f, 14f, -10f, 20f, 0f, 20f); cubicTo(10f, 20f, 26f, 14f, 17f, -24f); quadTo(8f, -14f, 0f, -26f); quadTo(-8f, -14f, -17f, -24f) }
        fill("#ff86b4") { moveTo(0f, -30f); cubicTo(-15f, -8f, -11f, 18f, 0f, 20f); cubicTo(11f, 18f, 15f, -8f, 0f, -30f) }
        fill("#ffb3d1") { moveTo(-2f, -22f); cubicTo(-9f, -6f, -7f, 8f, -4f, 12f); quadTo(-3f, -6f, -2f, -22f) }
    },
    // Lavender.
    { for (i in 0 until 15) { val w = 3f + i * .34f; ell(if (i % 2 == 1) "#9a7bea" else "#b79cfa", (i % 3 - 1) * w, -34f + i * 4.4f, 4.6f, 3.6f, (i % 3 - 1) * .6f) } },
    // A buttercup.
    {
        for (i in 0 until 5) at(0f, 0f, i / 5f * TURN) { ell("#ffd23c", 9f, 0f, 9.4f, 7.8f); ell("#ffe37e", 10f, -1.6f, 5.4f, 3.6f) }
        ell("#ef9f1f", 0f, 0f, 4.6f, 4.6f)
    }
)

private fun Pen.stem(x: Float, top: Float, base: Float, lean: Float, col: String, w: Float, leaves: Boolean) {
    val mid = (top + base) / 2f
    line(col, w) { moveTo(x + lean, base); quadTo(x + lean * .2f, mid, x, top) }
    if (leaves) for ((t, s) in listOf(.46f to 1, .66f to -1)) at(x + lean * t * t, top + (base - top) * t, if (s > 0) -.95f else -2.2f, w / 3.2f) { leaf(62f, 11f, Leaf(col, col, "#ffffff22")) }
}

/** Grown up from the foot of the screen, tallest at its sides, with three butterflies. */
internal val Wildflowers: Scene = { layer, s ->
    val r = Rng(77 + layer * 9)
    val green = (if (s.dark) listOf("#1d4a34", "#27704a", "#3a915c") else listOf("#cdebcf", "#8dd19a", "#4fb073"))[layer]
    val wide = s.w / 491f
    val n = Math.round(intArrayOf(17, 11, 9)[layer] * wide)
    repeat(Math.round((if (layer == 0) 70 else 60) * wide)) {
        val x = r.of(-10f, s.w + 10f)
        val h = r.of(50f, floatArrayOf(260f, 200f, 130f)[layer]) * (.6f + abs(x - s.w / 2f) / s.w)
        line(green, r.of(2f, 4.5f)) { moveTo(x, s.h + 10f); quadTo(x + r.of(-10f, 10f), s.h - h * .6f, x + r.of(-34f, 34f), s.h - h) }
    }
    for (i in 0 until n) {
        val x = (i + r.of(.15f, .85f)) / n * s.w
        val side = abs(x - s.w / 2f) / (s.w / 2f)
        val top = s.h - floatArrayOf(330f, 250f, 170f)[layer] - side * floatArrayOf(330f, 260f, 180f)[layer] * r.of(.7f, 1.12f) - r.of(0f, 60f)
        val k = floatArrayOf(.62f, .92f, 1.25f)[layer] * r.of(.86f, 1.12f)
        alpha = if (layer == 0) (if (s.dark) .55f else .5f) else 1f
        stem(x, top, s.h + 20f, r.of(-46f, 46f), green, floatArrayOf(2.4f, 3.2f, 4f)[layer], layer > 0)
        at(x, top, r.of(-.3f, .3f), k) { Flowers[(i * 5 + layer * 2) % 6](this, s.dark) }
        alpha = 1f
    }
    if (layer == 2) for (b in Butterflies) at(b.x * wide, max(b.y, s.clear + 40f), b.a) {
        for (m in intArrayOf(1, -1)) at(0f, 0f, 0f, m.toFloat(), 1f) { ell(b.wing, 11f, -8f, 11f, 9f, -.5f); ell(b.wing, 8f, 7f, 7.5f, 6.5f, .5f); ell(b.spot, 11f, -8f, 5.5f, 4.4f, -.5f); ell(b.spot, 8f, 7f, 3.4f, 3f, .5f) }
        ell("#3b2b3f", 0f, 0f, 1.7f, 9f)
        line("#3b2b3f", 1.1f) { moveTo(0f, -8f); quadTo(-3f, -15f, -7f, -16f); moveTo(0f, -8f); quadTo(3f, -15f, 7f, -16f) }
    }
}
private class Butterfly(val x: Float, val y: Float, val a: Float, val wing: String, val spot: String)
private val Butterflies = listOf(Butterfly(92f, 210f, -.4f, "#ff9f5a", "#ffc58f"), Butterfly(388f, 118f, .5f, "#8f7bff", "#c1b5ff"), Butterfly(300f, 356f, -.1f, "#ff86b4", "#ffc0d8"))

// ---- On Air ----

private class Paints(val a: String, val a2: String, val b: String, val b2: String, val c: String, val c2: String, val d: String, val hi: String, val ink: String)

private val Kit: List<Pen.(Paints) -> Unit> = listOf(
    // A microphone.
    { p ->
        line(p.ink, 4.5f) { arc(0f, -4f, 22f, .12f, PI.toFloat() - .12f); moveTo(0f, 18f); lineTo(0f, 32f); moveTo(-13f, 33f); lineTo(13f, 33f) }
        box(p.a, -14f, -40f, 28f, 50f, 14f)
        clip({ addRoundRect(-14f, -40f, 14f, 10f, 14f, 14f, Path.Direction.CW) }) {
            box(p.a2, 2f, -42f, 14f, 56f, 0f); box(p.hi, -14f, -16f, 28f, 5f, 0f)
            var y = -36f
            while (y < -18f) { line(p.hi, 1.8f) { moveTo(-10f, y); lineTo(10f, y) }; y += 6f }
        }
    },
    // Headphones.
    { p ->
        line(p.b, 8f) { arc(0f, 4f, 29f, PI.toFloat(), TURN) }
        line(p.b2, 3f) { arc(0f, 4f, 26f, PI.toFloat() * 1.1f, TURN - .35f) }
        for (m in intArrayOf(-1, 1)) { box(p.b2, m * 29f - 9f, 0f, 18f, 30f, 8f); box(p.c, m * 23f - 7f, 2f, 14f, 26f, 7f) }
    },
    // A tape.
    { p ->
        box(p.c, -36f, -23f, 72f, 46f, 8f); box(p.hi, -29f, -17f, 58f, 26f, 4f); box(p.a, -29f, -17f, 58f, 6f, 3f)
        for (x in floatArrayOf(-13f, 13f)) { ell(p.ink, x, 0f, 6.6f, 6.6f); ell(p.hi, x, 0f, 2.6f, 2.6f) }
        fill(p.c2) { moveTo(-20f, 23f); lineTo(-16f, 13f); lineTo(16f, 13f); lineTo(20f, 23f); close() }
    },
    // Someone talking.
    { p ->
        box(p.d, -34f, -26f, 68f, 46f, 18f); fill(p.d) { moveTo(-20f, 14f); lineTo(-24f, 33f); lineTo(-2f, 19f); close() }
        floatArrayOf(9f, 20f, 30f, 16f, 24f, 10f).forEachIndexed { i, h -> line(p.hi, 5f) { moveTo(-21f + i * 8.4f, -3f - h / 2f); lineTo(-21f + i * 8.4f, -3f + h / 2f) } }
    },
    // A radio.
    { p ->
        line(p.ink, 3f) { moveTo(16f, -20f); lineTo(34f, -46f) }; ell(p.a, 34f, -46f, 3.4f, 3.4f)
        box(p.b, -38f, -21f, 76f, 46f, 11f); box(p.b2, -38f, 13f, 76f, 12f, 6f)
        ell(p.hi, -17f, 2f, 14f, 14f); ell(p.b2, -17f, 2f, 9f, 9f)
        for (i in 0 until 3) box(p.hi, 6f, -12f + i * 8f, 24f, 3.6f, 2f)
        ell(p.c, 25f, 16f, 4f, 4f)
    },
    // Play.
    { p ->
        fill(p.a) { round(27f) { a -> 1f - .07f * (1f - cos(8 * a)) } }
        fill(p.hi) { moveTo(-7f, -12f); quadTo(-7f, -15f, -4f, -13.5f); lineTo(14f, -2f); quadTo(17f, 0f, 14f, 2f); lineTo(-4f, 13.5f); quadTo(-7f, 15f, -7f, 12f); close() }
    }
)
private val KitOrder = intArrayOf(0, 3, 1, 4, 2, 5, 3, 1, 5, 0, 4, 2, 1, 0, 5, 2, 3, 4, 0, 1, 2, 5, 3, 4)

/** What podcasts are made with, in the app's own purple, with stars, squiggles and signals between. */
internal val OnAir: Scene = { layer, s ->
    val p = if (s.dark) Paints("#a77bff", "#8a5bee", "#ff7fb0", "#e45f95", "#ffc94a", "#e6a92c", "#5ab4ff", "#fdf8ff", "#6f6390")
    else Paints("#9a6bff", "#7f4fee", "#ff86b6", "#ee6499", "#ffcc4d", "#f0b32f", "#62b6ff", "#ffffff", "#4b3a72")
    val cols = listOf(p.a, p.b, p.c, p.d)
    val r = Rng(19)
    // (The brick's own play and what's drawn at it come from the one run of numbers, so it's laid out whole each time.)
    val spots = ArrayList<FloatArray>()
    s.bricks(r, 14f) { x, y, i, _ -> spots.add(floatArrayOf(x, y, i.toFloat())) }
    spots.forEachIndexed { q, (x, y, at) ->
        val i = at.toInt()
        val a = r.of(-.42f, .42f)
        if (layer == 0) for (j in 0 until 4) {
            val u = x + r.of(-80f, 80f); val v = y + r.of(-60f, 60f); val size = r.of(2.5f, 5f)
            if (s.free(u, v, size + 6f, layer)) ell(cols[(i + j) % 4] + if (s.dark) "66" else "55", u, v, size, size)
        }
        val ux = x + 80f + r.of(-8f, 8f); val uy = y + r.of(-22f, 22f); val ua = r.to(TURN)
        if (layer == 1 && s.free(ux, uy, 24f, layer)) at(ux, uy, ua) {
            val col = cols[(i + 2) % 4]
            when (i % 3) {
                0 -> fill(col) { for (j in 0 until 8) { val size = if (j % 2 == 1) 4f else 14f; val b = j / 8f * TURN; if (j == 0) moveTo(cos(b) * size, sin(b) * size) else lineTo(cos(b) * size, sin(b) * size) }; close() }
                1 -> line(col, 5f) { moveTo(-18f, 0f); for (j in 0 until 3) quadTo(-12f + j * 12f, if (j % 2 == 1) 11f else -11f, -6f + j * 12f, 0f) }
                else -> line(col, 4.5f) { for (size in floatArrayOf(7f, 14f, 21f)) arc(0f, 0f, size, -.6f, .6f) }
            }
        }
        if (layer == 2 && s.free(x, y, 40f, layer)) at(x, y, a, r.of(.92f, 1.08f)) { Kit[KitOrder[q % 24]](this, p) }
    }
}

// ---- Material Glass ----

private val Cookie: (Float) -> Float = { 1f - .075f * (1f - cos(7 * it)) }
private val Nine: (Float) -> Float = { 1f - .055f * (1f - cos(9 * it)) }
private val Clover: (Float) -> Float = { .80f + .20f * abs(cos(2 * it)).pow(.8f) }
private val Sunny: (Float) -> Float = { 1f - .11f * (.5f - .5f * cos(8 * it)).pow(.8f) * 1.6f }
private val Burst: (Float) -> Float = { 1f - .17f * (.5f - .5f * cos(12 * it)) }
private val Oval: (Float) -> Float = { .72f / sqrt((cos(it) * .72f).pow(2) + sin(it).pow(2)) }
private val Soft: (Float) -> Float = { 1f / (abs(cos(it)).pow(3.4f) + abs(sin(it)).pow(3.4f)).pow(1f / 3.4f) * .88f }

/** A piece of clear, colored glass. */
private fun Pen.glassy(r: Float, f: (Float) -> Float, col: String, d: Boolean) {
    val shape: Path.() -> Unit = { round(r, 160, f) }
    fill(
        rampOf(-r, -r, r, r, 0f to col + (if (d) "a0" else "b8"), 1f to col + (if (d) "55" else "70")),
        shadow = if (d) "#00000088" else col + "77", spread = r * .22f, drop = r * .10f, shape = shape
    )
    clip(shape) {
        fill(glowOf(-r * .3f, -r * .5f, r * 1.3f, 0f to "#ffffff" + (if (d) "3a" else "85"), 1f to "#ffffff00")) { addRect(-r * 1.2f, -r * 1.2f, r * 1.2f, r * 1.2f, Path.Direction.CW) }
        line("#ffffff" + (if (d) "30" else "80"), r * .13f) { round(r * .93f, 160, f) }
    }
    line(rampOf(-r, -r, r, r, 0f to "#ffffff", .42f to "#ffffff22", .62f to "#ffffff11", 1f to "#ffffffb0"), 1.7f, shape)
}

private class Cut(val x: Float, val y: Float, val r: Float, val shape: (Float) -> Float, val color: Int, val a: Float)
private class Lens(val x: Float, val y: Float, val r: Float, val shape: (Float) -> Float, val color: String, val a: Float)

private val CookiesFar = listOf(Cut(44f, 262f, 122f, Cookie, 0, .2f), Cut(452f, 330f, 132f, Clover, 1, .5f), Cut(46f, 584f, 126f, Sunny, 2, .1f), Cut(420f, 790f, 150f, Nine, 0, .4f))
private val CookiesMid = listOf(
    Cut(398f, 88f, 62f, Burst, 5, .1f), Cut(214f, 364f, 50f, Oval, 4, -.6f), Cut(262f, 640f, 74f, Clover, 3, .3f), Cut(122f, 806f, 58f, Soft, 6, .4f),
    Cut(132f, 170f, 28f, Nine, 5, .4f), Cut(330f, 482f, 30f, Sunny, 6, 0f), Cut(318f, 28f, 16f, Soft, 4, .7f)
)
private val CookiesNear = listOf(
    Lens(322f, 204f, 58f, Cookie, "#b69df8", .3f), Lens(92f, 432f, 66f, Nine, "#ff9ebf", .1f), Lens(402f, 566f, 60f, Cookie, "#9f86ff", .6f),
    Lens(196f, 742f, 46f, Sunny, "#ffcf6b", 0f), Lens(196f, 236f, 26f, Clover, "#7fd8b8", .4f), Lens(264f, 512f, 22f, Cookie, "#ff9ebf", .2f)
)

/** The seven-sided bubble and its relatives, some flat color, some glass. */
internal val Cookies: Scene = { layer, s ->
    val p = if (s.dark) listOf("#4f378b", "#633b48", "#4a4458", "#6750a4", "#8f3d5e", "#80621c", "#23594a") else listOf("#eaddff", "#ffd8e4", "#e8def8", "#d0bcff", "#ffb3cb", "#ffe39a", "#bdeedb")
    scatter(s) {
        if (layer < 2) for (c in if (layer == 0) CookiesFar else CookiesMid) {
            at(c.x, s.low(c.y), c.a) { fill(p[c.color]) { round(c.r, 200, c.shape) } }
        } else for (c in CookiesNear) at(c.x, s.low(c.y), c.a) { glassy(c.r, c.shape, c.color, s.dark) }
    }
}

/**
 * A scene that's laid out by hand is as wide as a phone: drawn up to a screen
 * that's a little wider, and without a little of its sides on a narrower one.
 */
internal inline fun Pen.cover(s: Stage, draw: Pen.() -> Unit) {
    val k = max(1f, s.w / PANEL)
    c.save()
    c.translate((s.w - PANEL * k) / 2f, 0f)
    c.sized(k, k)
    draw()
    c.restore()
}

private val DewLights = listOf(
    Lens(70f, 120f, 250f, Oval, "#b79cff", 0f), Lens(450f, 260f, 230f, Oval, "#ff9fc4", 0f), Lens(120f, 560f, 260f, Oval, "#8fc7ff", 0f),
    Lens(430f, 760f, 270f, Oval, "#ffc58a", 0f), Lens(250f, 380f, 190f, Oval, "#c9a8ff", 0f), Lens(40f, 860f, 200f, Oval, "#ff9fd6", 0f)
)

/** Drops of water on soft color. */
internal val Dewdrops: Scene = { layer, s ->
    val d = s.dark
    if (layer == 0) scatter(s) {
        alpha = if (d) .60f else .85f
        for (l in DewLights) fill(glowOf(l.x, l.y, l.r, 0f to l.color + (if (d) "88" else "99"), .55f to l.color + (if (d) "3a" else "44"), 1f to l.color + "00")) { addRect(-200f, -200f, 700f, 1100f, Path.Direction.CW) }
        alpha = 1f
    } else {
        val r = Rng(63 + layer)
        val put = ArrayList<FloatArray>()
        val most = Math.round((if (layer == 1) 74 else 17) * s.w * s.h / (491f * 891f))
        var tries = 0
        while (put.size < most && tries++ < 3000) {
            val x = r.of(8f, s.w - 8f); val y = r.of(8f, s.h - 8f)
            if (r.to() > .45f + .55f * abs(x - s.w / 2f) / (s.w / 2f)) continue
            val size = if (layer == 1) r.of(2.5f, 9f) else r.of(15f, 40f)
            if (!s.free(x, y, size + 4f, layer) || put.any { (u, v, q) -> hypot(u - x, v - y) < q + size + 5f }) continue
            put.add(floatArrayOf(x, y, size))
        }
        for ((x, y, q) in put) {
            val a1 = r.to(TURN)
            val shape: Path.() -> Unit = { round(q, 60) { a -> 1f + .035f * cos(2 * a + a1) + .025f * cos(3 * a) + .05f * max(0f, sin(a)).pow(3) } }
            at(x, y) {
                fill(if (d) "#2a243cd0" else "#ffffffd0", if (d) "#000000aa" else "#5b3f9a55", q * .34f, q * .20f, shape)
                clip(shape) {
                    fill(rampOf(-q * .4f, -q, q * .5f, q, 0f to (if (d) "#6d55b8cc" else "#8f74e0aa"), .45f to (if (d) "#a06fd066" else "#e2b6f277"), 1f to (if (d) "#ffd9f0d8" else "#fffafdf5"))) { addRect(-q * 1.2f, -q * 1.2f, q * 1.2f, q * 1.2f, Path.Direction.CW) }
                    fill(glowOf(q * .22f, q * .42f, q * .8f, 0f to (if (d) "#ffe9f8cc" else "#ffffffee"), 1f to "#ffffff00")) { addRect(-q, -q, q, q, Path.Direction.CW) }
                }
                line(if (d) "#ffffff55" else "#7c5fd055", max(.7f, q * .035f), shape)
                if (q > 5f) { ell("#ffffffee", -q * .36f, -q * .42f, q * .20f, q * .11f, -.7f); ell("#ffffffcc", -q * .12f, -q * .60f, q * .06f, q * .045f, -.4f) }
            }
        }
    }
}

private class Bloom(val x: Float, val y: Float, val r: Float, val n: Int, val a: Float, val tip: String, val heart: String)
private val Blooms = listOf(
    listOf(Bloom(34f, 304f, 176f, 9, .1f, "#ffb27a", "#ff7fae"), Bloom(440f, 742f, 214f, 10, .3f, "#c3a2ff", "#7f8cff")),
    listOf(Bloom(452f, 196f, 150f, 8, .2f, "#ff9ecb", "#b48bff"), Bloom(58f, 690f, 164f, 9, 0f, "#ffd27a", "#ff8f86")),
    listOf(Bloom(232f, 446f, 58f, 7, .2f, "#9fd4ff", "#8f9bff"), Bloom(296f, 838f, 80f, 8, .1f, "#ffb0c8", "#ff7fae"), Bloom(222f, 176f, 40f, 7, .4f, "#ffd68a", "#ffa07a"))
)

/** Big see-through petals that darken where they cross, like stained glass. */
internal val GlassPetals: Scene = { layer, s ->
    val d = s.dark
    scatter(s) {
        for (b in Blooms[layer]) at(b.x, s.low(b.y), b.a) {
            for (ring in floatArrayOf(1f, .66f)) for (i in 0 until b.n) at(0f, 0f, (i + if (ring < 1f) .5f else 0f) / b.n * TURN) {
                val l = b.r * ring
                val w = l * PI.toFloat() / b.n * 1.28f
                val petal: Path.() -> Unit = {
                    moveTo(l * .08f, 0f); cubicTo(l * .30f, -w, l * .96f, -w * 1.06f, l, -w * .10f); quadTo(l * .95f, 0f, l, w * .10f); cubicTo(l * .96f, w * 1.06f, l * .30f, w, l * .08f, 0f)
                }
                mode = if (d) Pen.Mode.SCREEN else Pen.Mode.MULTIPLY
                fill(rampOf(0f, 0f, l, 0f, 0f to (if (d) blend(b.heart, "#12061f", .35f) + "88" else b.heart + "99"), 1f to (if (d) blend(b.tip, "#7a1f6a", .30f) + "55" else b.tip + "55")), shape = petal)
                mode = null
                line(rampOf(0f, -w, 0f, w, 0f to (if (d) b.tip + "d0" else "#fffffff5"), .5f to "#ffffff22", 1f to "#ffffff" + (if (d) "30" else "90")), 1.5f, petal)
                line("#ffffff" + (if (d) "26" else "66"), 1f) { moveTo(l * .2f, 0f); quadTo(l * .6f, -w * .1f, l * .86f, 0f) }
            }
            glassy(b.r * .15f, Cookie, "#ffcf6b", d)
        }
    }
}
