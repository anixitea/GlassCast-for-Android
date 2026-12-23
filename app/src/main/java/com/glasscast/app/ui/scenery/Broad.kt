package com.glasscast.app.ui.scenery

import android.graphics.Matrix
import android.graphics.Path
import com.glasscast.app.R
import com.glasscast.app.data.Sky
import kotlin.math.cos
import kotlin.math.max

/*
 * The skies on a wide screen, a tablet on its side or a TV.
 *
 * A phone's sky set down again beside itself had as many suns as there were
 * phones to the screen, and its clouds came in pairs. These are laid out for
 * themselves, [BROAD] across, in the same pieces and on as many layers. As
 * on a phone, nothing stands in the corner a page's title is in, and what
 * matters is far enough in to be there on a screen that isn't as wide.
 */

/** A 16:9 screen, with the 40 to spare at each side. */
internal const val BROAD = 1664f

/** For a scene with no up or down to it: a wide screen has it on its side, once, and bigger. (Corner to corner, so the light in it is still from the top left.) */
internal inline fun Pen.scatter(s: Stage, draw: Pen.() -> Unit) {
    if (!s.broad) {
        cover(s) { draw() }
        return
    }
    val k = max(s.w / TALL, s.h / PANEL)
    c.save()
    c.concat(Matrix().apply { setValues(floatArrayOf(0f, k, (s.w - TALL * k) / 2f, k, 0f, (s.h - PANEL * k) / 2f, 0f, 0f, 1f)) })
    draw()
    c.restore()
}

/** Laid out [BROAD] across: in the middle of a screen that's narrower, and drawn up to one that's wider. */
private inline fun Pen.broadly(s: Stage, draw: Pen.() -> Unit) {
    val k = max(1f, s.w / BROAD)
    c.save()
    c.translate((s.w - BROAD * k) / 2f, 0f)
    c.sized(k, k)
    draw()
    c.restore()
}

/** Hills as they are on a phone, drawn out into longer ones. [turned]: the other way round. */
private inline fun Pen.long(turned: Boolean = false, draw: Pen.() -> Unit) {
    c.save()
    if (turned) c.translate(BROAD, 0f)
    c.sized(BROAD / PANEL * (if (turned) -1f else 1f), 1f)
    draw()
    c.restore()
}

// ---- Drawn ----

internal fun Pen.broadSky(sky: Sky, layer: Int, s: Stage) = broadly(s) {
    val y0 = s::low
    fun puffs(body: String, foot: String, vararg at: Float, gloss: String = "#ffffff66") {
        for (i in at.indices step 3) puff(at[i], y0(at[i + 1]), at[i + 2], body, foot, gloss)
    }
    when (sky) {
        Sky.CLEAR -> when (layer) {
            0 -> {
                at(1338f, y0(132f), .2f) {
                    ell("#fff3c455", 0f, 0f, 176f, 176f)
                    fill("#ffe08a") { round(108f, 200) { a -> 1f - .13f * (.5f - .5f * cos(12 * a)) } }
                    ell("#ffcb45", 0f, 0f, 68f, 68f); ell("#ffde80", -16f, -21f, 33f, 24f, -.6f)
                }
                puffs("#ffffffcc", "#e6f1fbcc", 742f, 214f, .62f, 1130f, 392f, .7f, 396f, 470f, .66f)
            }
            1 -> puffs("#ffffff", "#e2effb", 960f, 166f, .96f, 262f, 352f, 1.12f, 1452f, 470f, 1.06f, 806f, 566f, 1.0f)
            else -> puffs("#ffffff", "#dcebfa", 570f, 300f, .78f, 1236f, 646f, 1.34f, 150f, 676f, 1.4f, 690f, 806f, 1.62f, 1540f, 800f, 1.2f)
        }
        Sky.SUNRISE -> when (layer) {
            0 -> {
                at(1148f, 652f) {
                    ell("#fff3cf3d", 0f, 0f, 226f, 226f); ell("#fff0c25c", 0f, 0f, 160f, 160f); ell("#ffeab080", 0f, 0f, 107f, 107f)
                    ell("#ffdf92", 0f, 0f, 64f, 64f); ell("#ffeab5", -13f, -20f, 33f, 22f, -.5f)
                }
                puffs("#f4efff", "#dcd9fb", 720f, 176f, .56f, 1380f, 118f, .5f)
                puffs("#fff3f2", "#f3d9ec", 420f, 330f, .62f, 1470f, 372f, .7f)
                long { hill("#c9c9f6", 668f) { cubicTo(110f, 612f, 210f, 660f, 300f, 676f); cubicTo(380f, 690f, 430f, 636f, 491f, 648f) } }
            }
            1 -> {
                balloon(1000f, y0(226f), .96f, "#ff9d90", "#fff1dc"); balloon(1272f, y0(330f), .58f, "#8f9ff0", "#fdeef4"); balloon(560f, y0(420f), .44f, "#f0b46f", "#fff4dd")
                puffs("#fff6f4", "#f6d9e8", 236f, 276f, .92f, 806f, 500f, .84f, 1546f, 520f, .9f)
                fill("#f1eafcb8") { for ((x, y, w) in listOf(floatArrayOf(-80f, 694f, 560f), floatArrayOf(640f, 720f, 760f), floatArrayOf(1300f, 690f, 460f))) addRoundRect(x, y, x + w, y + 34f, 17f, 17f, Path.Direction.CW) }
                long(turned = true) { hill("#adb4f0", 752f) { cubicTo(90f, 690f, 190f, 720f, 280f, 762f); cubicTo(360f, 796f, 420f, 716f, 491f, 726f) } }
            }
            else -> {
                fill("#f4eefdb0") { for ((x, y, w) in listOf(floatArrayOf(300f, 786f, 520f), floatArrayOf(1060f, 774f, 640f))) addRoundRect(x, y, x + w, y + 30f, 15f, 15f, Path.Direction.CW) }
                long { hill("#929de2", 826f) { cubicTo(120f, 812f, 190f, 762f, 280f, 784f); cubicTo(370f, 808f, 430f, 826f, 491f, 804f) } }
            }
        }
        Sky.SUNSET -> when (layer) {
            0 -> at(900f, 430f - 330f) {
                fill(glowOf(250f, 330f, 380f, 0f to "#fff0d0cc", .45f to "#ffe1bd77", 1f to "#ffd2b000")) { addRect(-200f, -60f, 700f, 720f, Path.Direction.CW) }
                clip({
                    var y = 226f
                    for ((i, h) in floatArrayOf(124f, 16f, 14f, 12f, 10f, 8f).withIndex()) { addRect(130f, y, 370f, y + h, Path.Direction.CW); y += h + 5f + i * 1.8f }
                }) { ell("#ff9d6b", 250f, 330f, 100f, 100f); ell("#ffb98a", 221f, 299f, 52f, 40f, -.5f); ell("#ff8259", 271f, 404f, 84f, 41f) }
            }
            1 -> {
                puffs("#ffdccaaa", "#ffc4aeaa", 706f, 236f, .56f, 1500f, 330f, .66f, gloss = "#ffffff33")
                puffs("#ffe9dc", "#ffc7b4", 330f, 330f, 1.0f, 980f, 166f, .8f, 1430f, 150f, .94f, 640f, 474f, .74f)
                long { hill("#f7b8a4", 640f) { cubicTo(130f, 560f, 220f, 690f, 340f, 610f); quadTo(430f, 560f, 491f, 620f) } }
                long(turned = true) { hill("#f0a69e", 706f) { cubicTo(90f, 660f, 190f, 742f, 300f, 676f); quadTo(400f, 624f, 491f, 684f) } }
            }
            else -> {
                long { hill("#e894a0", 770f) { cubicTo(120f, 710f, 260f, 800f, 360f, 730f); quadTo(440f, 690f, 491f, 740f) } }
                long(turned = true) { hill("#d47d93", 828f) { cubicTo(140f, 778f, 250f, 852f, 380f, 792f); quadTo(450f, 766f, 491f, 796f) } }
                for ((x, y, k) in listOf(floatArrayOf(1236f, 268f, 1.1f), floatArrayOf(1278f, 242f, .78f), floatArrayOf(1200f, 292f, .66f), floatArrayOf(560f, 380f, .6f))) at(x, y0(y), 0f, k) {
                    line("#a8566a", 2.6f) { moveTo(-13f, -5f); quadTo(-6f, -11f, 0f, 0f); quadTo(6f, -11f, 13f, -5f) }
                }
            }
        }
        Sky.CLOUDY -> when (layer) {
            0 -> puffs("#e9eef5", "#d7e0eb", 700f, 96f, 1.2f, 1080f, 66f, 1.5f, 1500f, 110f, 1.3f, 340f, 300f, 1.2f, 860f, 330f, 1.05f, 1320f, 360f, 1.25f, 120f, 540f, 1.2f, 640f, 560f, 1.1f, 1120f, 590f, 1.2f, 1560f, 600f, 1.1f)
            1 -> puffs("#f4f7fa", "#dde5ee", 900f, 172f, 1.36f, 170f, 368f, 1.3f, 1470f, 256f, 1.4f, 560f, 412f, 1.16f, 1060f, 470f, 1.3f, 380f, 690f, 1.4f, 1330f, 700f, 1.36f)
            else -> puffs("#ffffff", "#dbe4ee", 1190f, 250f, 1.1f, 700f, 640f, 1.44f, 110f, 806f, 1.6f, 1000f, 830f, 1.5f, 1560f, 822f, 1.66f)
        }
        Sky.RAIN -> when (layer) {
            0 -> puffs("#33425a", "#2a384e", 60f, 64f, 1.7f, 396f, 44f, 1.9f, 760f, 66f, 1.6f, 1090f, 42f, 1.95f, 1420f, 62f, 1.7f, 1680f, 48f, 1.8f, gloss = "#ffffff12")
            1 -> puffs("#465873", "#384963", 236f, 96f, 1.35f, 930f, 98f, 1.6f, 1540f, 90f, 1.4f, gloss = "#ffffff12")
            else -> {
                val r = Rng(92)
                repeat(26) {
                    val x = r.to(BROAD); val y = r.of(690f, 880f); val w = r.of(16f, 40f)
                    line("#8fc0f055", 1.6f) { addOval(x - w, y - w * .3f, x + w, y + w * .3f, Path.Direction.CW) }
                    line("#8fc0f088", 1.4f) { addOval(x - w * .5f, y - w * .15f, x + w * .5f, y + w * .15f, Path.Direction.CW) }
                }
            }
        }
        Sky.STORM -> when (layer) {
            0 -> puffs("#2e315c", "#272a50", 90f, 56f, 2.0f, 470f, 40f, 2.2f, 860f, 60f, 1.9f, 1220f, 38f, 2.2f, 1600f, 56f, 2.0f, gloss = "#ffffff10")
            1 -> {
                bolt(1206f, y0(262f), 1.5f, .10f); bolt(716f, y0(300f), .9f, -.14f)
                puffs("#454982", "#383c6e", 300f, 74f, 1.6f, 1080f, 84f, 1.8f, gloss = "#ffffff12")
                puffs("#383c6e", "#303460", 1500f, 520f, 1.2f, 250f, 560f, 1.0f, gloss = "#ffffff10")
            }
            else -> {
                bolt(1420f, 610f, 1.1f, .16f)
                puffs("#5d61a4", "#4b4f8c", 780f, 110f, 1.36f, 1400f, 128f, 1.24f, gloss = "#ffffff18")
                puffs("#4b4f8c", "#3f4378", 560f, 736f, 1.34f, 1180f, 800f, 1.5f, 60f, 812f, 1.2f, gloss = "#ffffff12")
            }
        }
        Sky.SNOW -> when (layer) {
            0 -> {
                long { hill("#dbe8f6", 690f) { cubicTo(140f, 610f, 300f, 740f, 491f, 640f) } }
                for ((x, y, k) in listOf(
                    floatArrayOf(150f, 684f, 1.2f), floatArrayOf(206f, 690f, .84f), floatArrayOf(96f, 694f, .8f), floatArrayOf(640f, 712f, .7f), floatArrayOf(690f, 714f, .94f),
                    floatArrayOf(1228f, 698f, 1.0f), floatArrayOf(1290f, 694f, 1.36f), floatArrayOf(1350f, 690f, .92f), floatArrayOf(1530f, 678f, .8f)
                )) at(x, y, 0f, k) {
                    for (i in 0 until 3) {
                        val up = -92f + i * 22f
                        fill("#9dbfd9") { moveTo(0f, up); lineTo(-17f - i * 7f, -52f + i * 24f); lineTo(17f + i * 7f, -52f + i * 24f); close() }
                        fill("#f5faff") { moveTo(0f, up); lineTo(-10f, up + 22f); lineTo(-3f, up + 18f); lineTo(3f, up + 23f); lineTo(10f, up + 20f); close() }
                    }
                }
            }
            1 -> long(turned = true) { hill("#eef5fd", 762f) { cubicTo(130f, 800f, 300f, 690f, 491f, 736f) } }
            else -> long { hill("#ffffff", 800f) { cubicTo(160f, 740f, 330f, 850f, 491f, 760f) } }
        }
        Sky.NIGHT, Sky.SNOWY_NIGHT -> {
            val r = Rng(55 + layer)
            if (layer < 2) repeat(if (layer == 0) 380 else 86) {
                val q = if (layer == 0) r.of(.6f, 1.4f) else r.of(1.4f, 2.4f)
                ell(if (layer == 0) "#ffffff99" else "#ffffffee", r.to(BROAD), r.to(891f * .86f), q, q)
            }
            when (layer) {
                0 -> at(1326f, y0(142f)) {
                    ell("#fff3c91c", 0f, 0f, 128f, 128f)
                    val held = c.saveLayer(-70f, -70f, 70f, 70f, null)
                    ell("#ffeab0", 0f, 0f, 64f, 64f)
                    mode = Pen.Mode.CUT; ell("#000000", 30f, -20f, 57f, 57f); mode = null
                    c.restoreToCount(held)
                }
                1 -> for ((x, y, q) in listOf(floatArrayOf(300f, 236f, 9f), floatArrayOf(700f, 170f, 7f), floatArrayOf(980f, 330f, 9f), floatArrayOf(1500f, 420f, 8f), floatArrayOf(520f, 520f, 6f), floatArrayOf(1180f, 560f, 7f), floatArrayOf(140f, 470f, 7f))) at(x, y0(y)) {
                    fill("#fff3c9") { moveTo(0f, -q); quadTo(0f, 0f, q, 0f); quadTo(0f, 0f, 0f, q); quadTo(0f, 0f, -q, 0f); quadTo(0f, 0f, 0f, -q) }
                }
                else -> {
                    puffs("#33305e", "#2a2750", 200f, 650f, 1.4f, 1180f, 690f, 1.24f, gloss = "#ffffff12")
                    puffs("#3b3669", "#2f2b58", 620f, 782f, 1.66f, 1500f, 796f, 1.5f, 930f, 246f, .7f, 1450f, 356f, .6f, gloss = "#ffffff12")
                }
            }
        }
    }
}

// ---- Realistic ----

private fun broad(slide: Float, drift: Float, vararg p: Piece) = RealLayer(slide, drift, p.toList(), across = BROAD)

/** A sky's ground, which is nothing but color from side to side, drawn out over all of it. */
private fun ground(res: Int, tall: Float = 893f, y: Float = 0f) = Piece(res, -20f, y, 1704f, tall / 1704f)

internal fun broadRealSky(sky: Sky): List<RealLayer> = when (sky) {
    Sky.CLEAR -> listOf(
        // As it is, not drawn out: there's a sun in it.
        broad(8f, 0f, Piece(R.drawable.wx_sky_clear, -20f, -176f, 1704f, 1.8145f)),
        broad(24f, 5f, Piece(R.drawable.wx_sun3, 690f, 236f, 330f, .2062f, .85f), Piece(R.drawable.wx_sun2, 420f, 392f, 330f, .3173f, .9f), Piece(R.drawable.wx_sun2, 1236f, 520f, 300f, .3173f, .9f, flip = true)),
        broad(48f, 8f, Piece(R.drawable.wx_sun1, 820f, 372f, 390f, .525f), Piece(R.drawable.wx_sun2, 40f, 560f, 430f, .3173f)),
        broad(80f, 12f, Piece(R.drawable.wx_sun0, -120f, 236f, 470f, .5721f), Piece(R.drawable.wx_sun0, 1080f, 620f, 590f, .5721f, flip = true), Piece(R.drawable.wx_sun1, 470f, 706f, 480f, .525f, flip = true))
    )
    Sky.SUNRISE -> listOf(
        broad(6f, 0f, ground(R.drawable.wx_sky_dawn)),
        broad(14f, 0f, Piece(R.drawable.wx_dawnsun, 936f, 340f, 420f, 1f)),
        broad(24f, 5f, Piece(R.drawable.wx_dawn3, 690f, 116f, 520f, .2197f, .9f), Piece(R.drawable.wx_dawn3, 120f, 300f, 430f, .2197f, .85f, flip = true), Piece(R.drawable.wx_dawn2, 700f, 430f, 190f, .5152f, .95f)),
        broad(28f, 0f, Piece(R.drawable.wx_ridge0, -60f, 648f, 1790f, .115f)),
        broad(38f, 9f, Piece(R.drawable.wx_dawn4, -120f, 676f, 1060f, .13f, .8f), Piece(R.drawable.wx_dawn4, 780f, 690f, 1060f, .13f, .8f, flip = true)),
        broad(46f, 8f, Piece(R.drawable.wx_dawn1, 1180f, 214f, 400f, .4938f), Piece(R.drawable.wx_dawn2, 130f, 470f, 260f, .5152f, flip = true)),
        broad(50f, 0f, Piece(R.drawable.wx_ridge1, -60f, 716f, 1790f, .11f, flip = true)),
        broad(66f, 11f, Piece(R.drawable.wx_dawn0, -110f, 196f, 520f, .4909f)),
        broad(78f, 0f, Piece(R.drawable.wx_ridge2, -70f, 778f, 1810f, .115f))
    )
    Sky.SUNSET -> listOf(
        broad(6f, 0f, ground(R.drawable.wx_sky_gold, tall = 1290f)),
        broad(16f, 0f, Piece(R.drawable.wx_goldsun, 1000f, 356f, 330f, .9722f)),
        broad(26f, 5f, Piece(R.drawable.wx_gold0, 60f, 250f, 700f, .0955f), Piece(R.drawable.wx_gold3, 900f, 196f, 600f, .0896f), Piece(R.drawable.wx_gold3, 1180f, 520f, 420f, .0896f, flip = true)),
        broad(30f, 0f, Piece(R.drawable.wx_hill0, -40f, 636f, 1744f, .16f)),
        broad(46f, 9f, Piece(R.drawable.wx_gold1, 1210f, 268f, 430f, .263f), Piece(R.drawable.wx_gold2, 360f, 420f, 470f, .1565f), Piece(R.drawable.wx_gold1, -70f, 470f, 330f, .263f, flip = true)),
        broad(52f, 0f, Piece(R.drawable.wx_hill1, -50f, 634f, 1764f, .155f)),
        broad(64f, 0f, Piece(R.drawable.wx_bird0, 936f, 330f, 36f, .6167f), Piece(R.drawable.wx_bird1, 896f, 356f, 28f, .6167f), Piece(R.drawable.wx_bird2, 866f, 340f, 23f, .6167f)),
        broad(80f, 0f, Piece(R.drawable.wx_hill2, -60f, 730f, 1784f, .16f, flip = true))
    )
    Sky.CLOUDY -> listOf(
        broad(8f, 0f, Piece(R.drawable.wx_sky_cloud, -20f, -520f, 1704f, 1.8145f)),
        broad(26f, 5f, Piece(R.drawable.wx_cloud4, 860f, 420f, 620f, .1788f, .9f)),
        broad(50f, 8f, Piece(R.drawable.wx_cloud1, 1200f, 470f, 430f, .5458f, .95f), Piece(R.drawable.wx_cloud2, 150f, 560f, 440f, .3979f, .95f)),
        broad(82f, 12f, Piece(R.drawable.wx_cloud3, 700f, 690f, 560f, .3667f), Piece(R.drawable.wx_cloud0, -150f, 690f, 520f, .5106f))
    )
    Sky.RAIN -> listOf(
        broad(6f, 0f, ground(R.drawable.wx_sky_rain, tall = 1100f, y = -40f)),
        broad(22f, 6f, Piece(R.drawable.wx_rainfar, -80f, -400f, 1824f, .3768f)),
        broad(52f, 10f, Piece(R.drawable.wx_rain0, -130f, -470f, 1924f, .377f))
    )
    Sky.STORM -> listOf(
        broad(6f, 0f, ground(R.drawable.wx_sky_storm)),
        broad(22f, 6f, Piece(R.drawable.wx_stormfar, -80f, -420f, 1824f, .4f)),
        RealLayer(34f, 0f, emptyList(), bolts = true, across = BROAD),
        RealLayer(
            52f, 10f, listOf(Piece(R.drawable.wx_storm0, -130f, -500f, 1924f, .4007f)),
            lit = Piece(R.drawable.wx_storm1, -130f, -500f, 1924f, .4007f), across = BROAD
        )
    )
    Sky.SNOW -> listOf(
        broad(6f, 0f, ground(R.drawable.wx_sky_snow)),
        broad(28f, 0f, Piece(R.drawable.wx_snowfar, 330f, 566f, 1010f, .4817f)),
        broad(76f, 0f, Piece(R.drawable.wx_snow0, -80f, 424f, 1824f, .4819f))
    )
    Sky.NIGHT, Sky.SNOWY_NIGHT -> listOf(
        // Its stars are as small as a phone's: three of it, every other one turned over.
        broad(6f, 0f, Piece(R.drawable.wx_sky_night, -20f, 0f, 568f, 1.8145f), Piece(R.drawable.wx_sky_night, 548f, 0f, 568f, 1.8145f, flip = true), Piece(R.drawable.wx_sky_night, 1116f, 0f, 568f, 1.8145f)),
        broad(16f, 0f, Piece(R.drawable.wx_moon, 1220f, 66f, 170f, 1.0571f)),
        broad(28f, 5f, Piece(R.drawable.wx_night0, 640f, 206f, 560f, .1313f, .95f), Piece(R.drawable.wx_night2, 1160f, 420f, 460f, .1083f)),
        broad(50f, 8f, Piece(R.drawable.wx_night1, 90f, 330f, 400f, .2795f), Piece(R.drawable.wx_night2, 700f, 566f, 500f, .1083f, flip = true)),
        broad(80f, 12f, Piece(R.drawable.wx_night0, 1000f, 716f, 700f, .1313f), Piece(R.drawable.wx_night0, -60f, 690f, 620f, .1313f, flip = true))
    )
}

// ---- The sea bed ----

/** What grows on it: tall at the two sides, as on a phone, and what's further off low between them. */
internal fun broadGarden(far: Int, mid: Int, near: Int): List<RealLayer> {
    fun grown(res: Int, x: Float, k: Float, flip: Boolean = false, half: Int = 0): Piece {
        val w = PANEL * k * (if (half == 0) 1f else 0.5f)
        // They all stand on the bottom, whatever their size.
        return Piece(res, x, TALL * (1f - k), w, TALL * k / w, flip = flip, half = half)
    }
    return listOf(
        broad(16f, 0f, grown(far, 30f, 1.05f), grown(far, 520f, 1.32f, flip = true), grown(far, 1110f, 1.1f)),
        broad(36f, 0f, grown(mid, 190f, 1.0f), grown(mid, 1010f, 1.12f, flip = true)),
        broad(72f, 0f, grown(near, 0f, 1.16f, half = -1), grown(near, BROAD - PANEL * 0.58f, 1.16f, half = 1))
    )
}
