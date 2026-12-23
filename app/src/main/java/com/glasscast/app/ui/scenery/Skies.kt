package com.glasscast.app.ui.scenery

import android.graphics.Path
import com.glasscast.app.R
import com.glasscast.app.data.Sky
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/*
 * The skies the weather background shows (2.7), each of them twice: drawn
 * (Material), three layers like every other scene, and realistic, pictures
 * cut into layers so the clouds, the hills and the moon each move by a
 * different amount when the tab changes.
 */

/** What a sky stands on, from the top down. */
internal fun groundOf(sky: Sky): IntArray = when (sky) {
    Sky.CLEAR -> listOf("#a9d5ff", "#e3f2ff", "#fbfdff")
    Sky.SUNRISE -> listOf("#a9c0ff", "#e9d8f7", "#ffe3cf")
    Sky.SUNSET -> listOf("#ffc39a", "#ffdcc8", "#fff1ea")
    Sky.CLOUDY -> listOf("#cdd8e6", "#e3e9f1", "#f5f7fa")
    Sky.RAIN -> listOf("#17202f", "#1f2b3e", "#26354a")
    Sky.STORM -> listOf("#14162a", "#23264a", "#3a3a68")
    Sky.SNOW -> listOf("#c9dcf2", "#e4eefa", "#ffffff")
    Sky.NIGHT, Sky.SNOWY_NIGHT -> listOf("#0a0c22", "#141536", "#232048")
}.map(::inkOf).toIntArray()

// ---- Drawn ----

/** A cloud. */
internal fun Pen.puff(x: Float, y: Float, k: Float, body: String, foot: String, gloss: String = "#ffffff66") = at(x, y, 0f, k) {
    val shape: Path.() -> Unit = {
        addRoundRect(-74f, -4f, 74f, 34f, 19f, 19f, Path.Direction.CW)
        addCircle(-34f, -8f, 28f, Path.Direction.CW); addCircle(4f, -26f, 38f, Path.Direction.CW); addCircle(42f, -6f, 26f, Path.Direction.CW)
    }
    fill(body, shape)
    clip(shape) { ell(foot, 14f, 40f, 96f, 22f); ell(gloss, -4f, -44f, 26f, 9f, -.3f) }
}

internal fun Pen.bolt(x: Float, y: Float, k: Float, a: Float) = at(x, y, a, k) {
    val shape: Path.() -> Unit = { moveTo(12f, -52f); lineTo(-24f, 8f); lineTo(-3f, 8f); lineTo(-13f, 54f); lineTo(26f, -12f); lineTo(5f, -12f); lineTo(20f, -52f); close() }
    line("#ffd45c22", 34f, shape); line("#ffd45c", 9f, shape); fill("#ffd45c", shape)
    line("#fff0b8", 4f) { moveTo(11f, -46f); lineTo(-14f, 0f) }
}

/** A balloon with somebody in it, striped in two colors. */
internal fun Pen.balloon(x: Float, y: Float, k: Float, one: String, two: String) = at(x, y, 0f, k) {
    val skin: Path.() -> Unit = {
        moveTo(-10f, 44f); cubicTo(-16f, 28f, -42f, 14f, -42f, -14f); cubicTo(-42f, -40f, -23f, -58f, 0f, -58f)
        cubicTo(23f, -58f, 42f, -40f, 42f, -14f); cubicTo(42f, 14f, 16f, 28f, 10f, 44f); close()
    }
    line("#8a6f86", 1.8f) { moveTo(-8f, 43f); lineTo(-6f, 60f); moveTo(8f, 43f); lineTo(6f, 60f) }
    fill("#a9785f") { addRoundRect(-8f, 58f, 8f, 71f, 4f, 4f, Path.Direction.CW) }
    fill(one, skin)
    clip(skin) {
        ell(two, 0f, -10f, 27f, 62f); ell(one, 0f, -10f, 12f, 60f)
        ell("#ffffff55", -20f, -34f, 8f, 15f, .5f)
    }
}

/** A hill's outline: [shape] draws its top, left to right, and it's closed along the foot. */
internal fun Pen.hill(col: String, from: Float, shape: Path.() -> Unit) = fill(col) { moveTo(0f, 900f); lineTo(0f, from); shape(); lineTo(491f, 900f); close() }

internal fun drawnSky(sky: Sky): Scene = { layer, s ->
    if (s.broad) broadSky(sky, layer, s) else cover(s) {
        val y0 = s::low
        when (sky) {
            Sky.CLEAR -> when (layer) {
                0 -> {
                    at(392f, y0(116f), .2f) {
                        ell("#fff3c455", 0f, 0f, 150f, 150f)
                        fill("#ffe08a") { round(92f, 200) { a -> 1f - .13f * (.5f - .5f * cos(12 * a)) } }
                        ell("#ffcb45", 0f, 0f, 58f, 58f); ell("#ffde80", -14f, -18f, 28f, 20f, -.6f)
                    }
                    puff(90f, y0(420f), .7f, "#ffffffcc", "#e6f1fbcc")
                }
                1 -> { puff(110f, y0(196f), 1.05f, "#ffffff", "#dfeefb"); puff(420f, y0(560f), .95f, "#ffffff", "#e4f0fb") }
                else -> { puff(322f, y0(300f), .74f, "#ffffff", "#dcebfa"); puff(60f, 742f, 1.35f, "#ffffff", "#e2effb") }
            }
            // A pale sun coming up over hills that are still in the mist, and two balloons already out.
            Sky.SUNRISE -> when (layer) {
                0 -> {
                    at(318f, 652f) {
                        ell("#fff3cf3d", 0f, 0f, 206f, 206f); ell("#fff0c25c", 0f, 0f, 146f, 146f); ell("#ffeab080", 0f, 0f, 98f, 98f)
                        ell("#ffdf92", 0f, 0f, 58f, 58f); ell("#ffeab5", -12f, -18f, 30f, 20f, -.5f)
                    }
                    puff(96f, y0(150f), .5f, "#f4efff", "#dcd9fb"); puff(410f, y0(330f), .62f, "#fff3f2", "#f3d9ec")
                    hill("#c9c9f6", 668f) { cubicTo(110f, 612f, 210f, 660f, 300f, 676f); cubicTo(380f, 690f, 430f, 636f, 491f, 648f) }
                }
                1 -> {
                    balloon(352f, y0(212f), .84f, "#ff9d90", "#fff1dc"); balloon(74f, y0(352f), .54f, "#8f9ff0", "#fdeef4")
                    puff(28f, y0(262f), .86f, "#fff6f4", "#f6d9e8"); puff(466f, y0(486f), .8f, "#fff6f0", "#fbd9d8")
                    // Mist, lying in the valley.
                    fill("#f1eafcb8") { addRoundRect(-120f, 694f, 250f, 730f, 18f, 18f, Path.Direction.CW); addRoundRect(190f, 716f, 620f, 748f, 16f, 16f, Path.Direction.CW) }
                    hill("#adb4f0", 752f) { cubicTo(90f, 690f, 190f, 720f, 280f, 762f); cubicTo(360f, 796f, 420f, 716f, 491f, 726f) }
                }
                else -> {
                    fill("#f4eefdb0") { addRoundRect(-90f, 782f, 190f, 812f, 15f, 15f, Path.Direction.CW); addRoundRect(300f, 770f, 600f, 798f, 14f, 14f, Path.Direction.CW) }
                    hill("#929de2", 826f) { cubicTo(120f, 812f, 190f, 762f, 280f, 784f); cubicTo(370f, 808f, 430f, 826f, 491f, 804f) }
                }
            }
            // A sun going down in bands behind two ridges, a warm haze round it.
            Sky.SUNSET -> when (layer) {
                0 -> at(0f, y0(330f) - 330f) {
                    fill(glowOf(250f, 330f, 300f, 0f to "#fff0d0cc", .45f to "#ffe1bd77", 1f to "#ffd2b000")) { addRect(-60f, 20f, 560f, 640f, Path.Direction.CW) }
                    clip({
                        var y = 240f
                        for ((i, h) in floatArrayOf(104f, 14f, 12f, 10f, 8f, 6f).withIndex()) { addRect(150f, y, 350f, y + h, Path.Direction.CW); y += h + 4f + i * 1.6f }
                    }) { ell("#ff9d6b", 250f, 330f, 84f, 84f); ell("#ffb98a", 226f, 304f, 44f, 34f, -.5f); ell("#ff8259", 268f, 392f, 70f, 34f) }
                    puff(66f, 300f, .5f, "#ffdccaaa", "#ffc4aeaa", "#ffffff33"); puff(430f, 392f, .62f, "#ffdccaaa", "#ffc4aeaa", "#ffffff33")
                }
                1 -> {
                    puff(90f, y0(196f), .9f, "#ffe9dc", "#ffc7b4"); puff(430f, y0(230f), .74f, "#ffe9dc", "#ffc7b4"); puff(420f, y0(90f), .5f, "#ffe9dc", "#ffc7b4")
                    hill("#f7b8a4", 640f) { cubicTo(130f, 560f, 220f, 690f, 340f, 610f); quadTo(430f, 560f, 491f, 620f) }
                    hill("#f0a69e", 706f) { cubicTo(90f, 660f, 190f, 742f, 300f, 676f); quadTo(400f, 624f, 491f, 684f) }
                }
                else -> {
                    hill("#e894a0", 760f) { cubicTo(120f, 700f, 260f, 790f, 360f, 720f); quadTo(440f, 680f, 491f, 730f) }
                    hill("#d47d93", 822f) { cubicTo(140f, 772f, 250f, 846f, 380f, 786f); quadTo(450f, 760f, 491f, 790f) }
                    // Over the sun and to its right: a page's headings are on the left.
                    for ((x, y, k) in listOf(floatArrayOf(352f, 236f, 1f), floatArrayOf(388f, 214f, .7f), floatArrayOf(322f, 256f, .6f))) at(x, y0(y), 0f, k) {
                        line("#a8566a", 2.6f) { moveTo(-13f, -5f); quadTo(-6f, -11f, 0f, 0f); quadTo(6f, -11f, 13f, -5f) }
                    }
                }
            }
            Sky.CLOUDY -> when (layer) {
                0 -> for ((x, y, k) in listOf(floatArrayOf(80f, 110f, 1.3f), floatArrayOf(380f, 70f, 1.5f), floatArrayOf(250f, 300f, 1.2f), floatArrayOf(70f, 520f, 1.1f))) puff(x, y0(y), k, "#e9eef5", "#d7e0eb")
                1 -> for ((x, y, k) in listOf(floatArrayOf(260f, 170f, 1.4f), floatArrayOf(440f, 350f, 1.2f), floatArrayOf(180f, 660f, 1.35f))) puff(x, y0(y), k, "#f4f7fa", "#dde5ee")
                else -> for ((x, y, k) in listOf(floatArrayOf(60f, 270f, 1.2f), floatArrayOf(420f, 560f, 1.4f), floatArrayOf(90f, 820f, 1.6f))) puff(x, y0(y), k, "#ffffff", "#dbe4ee")
            }
            Sky.RAIN -> when (layer) {
                0 -> { puff(90f, 70f, 1.6f, "#33425a", "#2a384e", "#ffffff12"); puff(400f, 50f, 1.8f, "#2f3e55", "#273449", "#ffffff12") }
                1 -> puff(268f, 96f, 1.5f, "#465873", "#384963", "#ffffff12")
                else -> {
                    val r = Rng(92)
                    repeat(9) {
                        val x = r.to(491f); val y = r.of(690f, 880f); val w = r.of(16f, 40f)
                        line("#8fc0f055", 1.6f) { addOval(x - w, y - w * .3f, x + w, y + w * .3f, Path.Direction.CW) }
                        line("#8fc0f088", 1.4f) { addOval(x - w * .5f, y - w * .15f, x + w * .5f, y + w * .15f, Path.Direction.CW) }
                    }
                }
            }
            Sky.STORM -> when (layer) {
                0 -> { puff(84f, 60f, 1.9f, "#2e315c", "#272a50", "#ffffff10"); puff(420f, 44f, 2.1f, "#2a2d56", "#24274b", "#ffffff10") }
                1 -> {
                    bolt(388f, y0(214f), 1.28f, .10f); bolt(96f, y0(346f), .80f, -.14f)
                    puff(268f, 70f, 1.7f, "#454982", "#383c6e", "#ffffff12"); puff(452f, 560f, 1.05f, "#383c6e", "#303460", "#ffffff10")
                }
                else -> { bolt(334f, 588f, 1.04f, .16f); puff(398f, 126f, 1.2f, "#5d61a4", "#4b4f8c", "#ffffff18"); puff(64f, 700f, 1.3f, "#4b4f8c", "#3f4378", "#ffffff12") }
            }
            Sky.SNOW -> when (layer) {
                0 -> {
                    hill("#dbe8f6", 690f) { cubicTo(140f, 610f, 300f, 740f, 491f, 640f) }
                    for ((x, y, k) in listOf(floatArrayOf(70f, 690f, 1f), floatArrayOf(118f, 700f, .74f), floatArrayOf(408f, 684f, 1.1f), floatArrayOf(452f, 676f, .8f))) at(x, y, 0f, k) {
                        for (i in 0 until 3) {
                            val up = -92f + i * 22f
                            fill("#9dbfd9") { moveTo(0f, up); lineTo(-17f - i * 7f, -52f + i * 24f); lineTo(17f + i * 7f, -52f + i * 24f); close() }
                            fill("#f5faff") { moveTo(0f, up); lineTo(-10f, up + 22f); lineTo(-3f, up + 18f); lineTo(3f, up + 23f); lineTo(10f, up + 20f); close() }
                        }
                    }
                }
                1 -> hill("#eef5fd", 762f) { cubicTo(130f, 800f, 300f, 690f, 491f, 736f) }
                else -> hill("#ffffff", 800f) { cubicTo(160f, 740f, 330f, 850f, 491f, 760f) }
            }
            Sky.NIGHT, Sky.SNOWY_NIGHT -> {
                val r = Rng(55 + layer)
                if (layer < 2) repeat(if (layer == 0) 120 else 30) {
                    val q = if (layer == 0) r.of(.6f, 1.4f) else r.of(1.4f, 2.4f)
                    val x = r.to(491f); val y = r.to(891f * .86f)
                    if (s.free(x, y, 6f, layer)) ell(if (layer == 0) "#ffffff99" else "#ffffffee", x, y, q, q)
                }
                when (layer) {
                    0 -> at(386f, y0(128f)) {
                        ell("#fff3c91c", 0f, 0f, 110f, 110f)
                        // The moon, less the circle that makes a crescent of it.
                        val held = c.saveLayer(-60f, -60f, 60f, 60f, null)
                        ell("#ffeab0", 0f, 0f, 56f, 56f)
                        mode = Pen.Mode.CUT; ell("#000000", 26f, -18f, 50f, 50f); mode = null
                        c.restoreToCount(held)
                    }
                    1 -> for ((x, y, q) in listOf(floatArrayOf(96f, 186f, 9f), floatArrayOf(300f, 330f, 7f), floatArrayOf(430f, 420f, 8f), floatArrayOf(60f, 480f, 6f), floatArrayOf(330f, 236f, 6f))) at(x, y0(y)) {
                        fill("#fff3c9") { moveTo(0f, -q); quadTo(0f, 0f, q, 0f); quadTo(0f, 0f, 0f, q); quadTo(0f, 0f, -q, 0f); quadTo(0f, 0f, 0f, -q) }
                    }
                    else -> { puff(60f, 640f, 1.3f, "#33305e", "#2a2750", "#ffffff12"); puff(440f, 760f, 1.5f, "#3b3669", "#2f2b58", "#ffffff12"); puff(330f, y0(250f), .6f, "#3b3669", "#2f2b58", "#ffffff12") }
                }
            }
        }
    }
}

// ---- Realistic ----

/** One picture on a layer: where, how wide, how strong. [tall] is its height over its width. [half]: only the left of it (-1), or the right (1). */
internal class Piece(
    val res: Int, val x: Float, val y: Float, val w: Float, val tall: Float,
    val alpha: Float = 1f, val flip: Boolean = false, val half: Int = 0
)

/** A layer of pictures: how far it slides across all the tabs, and how far it drifts by itself. */
internal class RealLayer(
    val slide: Float,
    val drift: Float,
    val pieces: List<Piece>,
    /** Lightning comes down here. */
    val bolts: Boolean = false,
    /** What these clouds look like lit from inside, for as long as it does. */
    val lit: Piece? = null,
    /** How wide its pieces are laid out: as a phone is, or as a wide screen is ([BROAD]). */
    val across: Float = PANEL,
    /** A phone's, set down beside itself: how far along the first is, in widths, so that two layers don't turn over in the same place. */
    val from: Float = 0f,
    /** On its side on a wide screen ([scatter]). */
    val scattered: Boolean = false
)

internal fun whole(res: Int, tall: Float = 1.815f) = Piece(res, 0f, 0f, 491f, tall)
private fun layer(slide: Float, drift: Float, vararg p: Piece) = RealLayer(slide, drift, p.toList())

internal val Bolts = listOf(R.drawable.wx_bolt0 to 1.9921f, R.drawable.wx_bolt1 to 2.2263f, R.drawable.wx_bolt2 to 2.13f)

internal fun realSky(sky: Sky, broad: Boolean): List<RealLayer> = if (broad) broadRealSky(sky) else when (sky) {
    Sky.CLEAR -> listOf(
        layer(8f, 0f, whole(R.drawable.wx_sky_clear)),
        layer(24f, 5f, Piece(R.drawable.wx_sun3, 214f, 262f, 150f, .2062f, .85f), Piece(R.drawable.wx_sun2, 318f, 486f, 190f, .3173f, .92f)),
        layer(48f, 8f, Piece(R.drawable.wx_sun1, 306f, 300f, 214f, .525f), Piece(R.drawable.wx_sun2, -64f, 560f, 250f, .3173f)),
        layer(80f, 12f, Piece(R.drawable.wx_sun0, -96f, 190f, 290f, .5721f), Piece(R.drawable.wx_sun0, 214f, 660f, 340f, .5721f, 1f, flip = true))
    )
    Sky.SUNRISE -> listOf(
        layer(6f, 0f, whole(R.drawable.wx_sky_dawn)),
        layer(14f, 0f, Piece(R.drawable.wx_dawnsun, 224f, 370f, 322f, 1f)),
        layer(24f, 5f, Piece(R.drawable.wx_dawn3, 176f, 176f, 330f, .2197f, .9f), Piece(R.drawable.wx_dawn2, 40f, 360f, 118f, .5152f, .95f)),
        layer(28f, 0f, Piece(R.drawable.wx_ridge0, -44f, 652f, 580f, .216f)),
        layer(38f, 9f, Piece(R.drawable.wx_dawn4, -90f, 668f, 670f, .149f, .8f)),
        layer(46f, 8f, Piece(R.drawable.wx_dawn1, 296f, 288f, 236f, .4938f), Piece(R.drawable.wx_dawn2, -40f, 548f, 150f, .5152f, 1f, flip = true)),
        layer(50f, 0f, Piece(R.drawable.wx_ridge1, -48f, 714f, 588f, .2136f)),
        layer(66f, 11f, Piece(R.drawable.wx_dawn0, -140f, 176f, 318f, .4909f)),
        layer(78f, 0f, Piece(R.drawable.wx_ridge2, -56f, 776f, 604f, .2356f))
    )
    Sky.SUNSET -> listOf(
        layer(6f, 0f, whole(R.drawable.wx_sky_gold)),
        layer(16f, 0f, Piece(R.drawable.wx_goldsun, 262f, 26f, 208f, .9722f)),
        layer(26f, 5f, Piece(R.drawable.wx_gold0, -96f, 188f, 470f, .0955f), Piece(R.drawable.wx_gold3, 268f, 306f, 270f, .0896f)),
        layer(30f, 0f, Piece(R.drawable.wx_hill0, -40f, 634f, 571f, .3039f)),
        layer(46f, 9f, Piece(R.drawable.wx_gold1, 276f, 378f, 276f, .263f), Piece(R.drawable.wx_gold2, -60f, 470f, 300f, .1565f)),
        layer(52f, 0f, Piece(R.drawable.wx_hill1, -48f, 602f, 587f, .3039f)),
        layer(64f, 0f, Piece(R.drawable.wx_bird0, 330f, 232f, 30f, .6167f), Piece(R.drawable.wx_bird1, 296f, 256f, 24f, .6167f), Piece(R.drawable.wx_bird2, 268f, 244f, 20f, .6167f)),
        layer(80f, 0f, Piece(R.drawable.wx_hill2, -56f, 676f, 603f, .4052f))
    )
    Sky.CLOUDY -> listOf(
        layer(8f, 0f, whole(R.drawable.wx_sky_cloud)),
        layer(26f, 5f, Piece(R.drawable.wx_cloud4, 150f, 186f, 330f, .1788f, .95f)),
        layer(50f, 8f, Piece(R.drawable.wx_cloud1, 326f, 300f, 220f, .5458f), Piece(R.drawable.wx_cloud2, -76f, 470f, 230f, .3979f)),
        layer(82f, 12f, Piece(R.drawable.wx_cloud0, -128f, 180f, 260f, .5106f), Piece(R.drawable.wx_cloud3, 268f, 690f, 300f, .3667f), Piece(R.drawable.wx_cloud0, -110f, 720f, 300f, .5106f))
    )
    Sky.RAIN -> listOf(
        layer(6f, 0f, whole(R.drawable.wx_sky_rain)),
        layer(22f, 6f, Piece(R.drawable.wx_rainfar, -34f, -34f, 560f, .3768f)),
        layer(52f, 10f, Piece(R.drawable.wx_rain0, -140f, -150f, 760f, .377f))
    )
    Sky.STORM -> listOf(
        layer(6f, 0f, whole(R.drawable.wx_sky_storm)),
        layer(22f, 6f, Piece(R.drawable.wx_stormfar, -34f, -20f, 560f, .4f)),
        RealLayer(34f, 0f, emptyList(), bolts = true),
        RealLayer(52f, 10f, listOf(Piece(R.drawable.wx_storm0, -140f, -168f, 760f, .4007f)), lit = Piece(R.drawable.wx_storm1, -140f, -168f, 760f, .4007f))
    )
    Sky.SNOW -> listOf(
        layer(6f, 0f, whole(R.drawable.wx_sky_snow)),
        layer(28f, 0f, Piece(R.drawable.wx_snowfar, -14f, 588f, 520f, .4817f)),
        layer(76f, 0f, Piece(R.drawable.wx_snow0, -114f, 588f, 720f, .4819f))
    )
    Sky.NIGHT, Sky.SNOWY_NIGHT -> listOf(
        layer(6f, 0f, whole(R.drawable.wx_sky_night)),
        layer(16f, 0f, Piece(R.drawable.wx_moon, 315f, 40f, 118f, 1.0571f)),
        layer(28f, 5f, Piece(R.drawable.wx_night0, 96f, 236f, 330f, .1313f, .95f)),
        layer(50f, 8f, Piece(R.drawable.wx_night1, -34f, 420f, 214f, .2795f), Piece(R.drawable.wx_night2, 246f, 584f, 280f, .1083f)),
        layer(80f, 12f, Piece(R.drawable.wx_night0, -40f, 748f, 460f, .1313f))
    )
}
