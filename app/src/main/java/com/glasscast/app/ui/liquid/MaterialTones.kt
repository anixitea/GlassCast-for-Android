package com.glasscast.app.ui.liquid

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/*
 * Material Glass's colors.
 *
 * Material 3 builds a scheme from one color by keeping its hue and moving it
 * to fixed lightnesses, its tones: 40 for a button on a light page, 90 for a
 * quiet one, 80 and 30 for the same two at night. That is what these do, from
 * the cover's color (or GlassCast's purple, or the one picked), in CIE LCh:
 * its L is Material's tone. A gray cover stays gray instead of being given a
 * color it doesn't have. The picker (Artwork.kt) chooses the colors; only how
 * light and how strong they are is decided here.
 */
@Immutable
data class GlassTones(
    val dark: Boolean,
    /** The filled piece: play, the tab you're on, a chosen speed. */
    val primary: Color,
    val onPrimary: Color,
    /** Every other piece of glass. */
    val container: Color,
    val onContainer: Color,
    /** Every other button that's part of a page: that same tone by day, and a step down from it at night, where the edge is a glow. */
    val button: Color,
    /** The choices in a row of them (Top, Comedy, News): deeper than a button by day, or on a white page they went into it. */
    val chip: Color,
    val surface: Color,
    val surfaceLow: Color,
    val card: Color,
    val cardHigh: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    /** A page at its top, under a cover that melts into it. */
    val wash: Color,
    /** The card that stands out of the rest: the episode playing. */
    val lit: Color
)

fun glassTones(source: Color, dark: Boolean, black: Boolean = false): GlassTones {
    val (own, hue) = lch(source)
    val chroma = accentChroma(own)
    // A cover with a color gives the page a little of it; a gray one, next to none.
    val k = (chroma / FULL).coerceIn(0f, 1f)
    fun t(tone: Float, c: Float = chroma) = tone(hue, c, tone)
    return if (!dark) {
        pieces(hue, chroma, dark = false).copy(
            surface = t(96.5f, 4f * k), surfaceLow = t(93.5f, 6f * k), wash = t(96.5f, 4f * k),
            card = t(88.5f, 11f * k), cardHigh = t(85f, 14f * k), lit = t(80f, 23f * k)
        )
    } else {
        pieces(hue, chroma, dark = true).copy(
            surface = if (black) Color.Black else t(7f, 4.5f * k),
            surfaceLow = if (black) t(7f, 4f * k) else t(11f, 5.5f * k),
            wash = if (black) Color.Black else t(7f, 4.5f * k),
            card = if (black) t(15f, 7.5f * k) else t(19.5f, 9.5f * k),
            cardHigh = if (black) t(22f, 10f * k) else t(25.5f, 12f * k),
            lit = t(32f, 26f * k)
        )
    }
}

/**
 * A cover's own page: a show's, and the player.
 *
 * Two colors where [glassTones] has one. The page is the color the cover ends
 * in ([foot]), so it runs on from the picture above it, and what sits on it,
 * the cards and the buttons, is the cover's accent. A navy cover with red
 * type on it is a red card on a pale navy page, and not one more pink page
 * like the red cover's next to it. Both are held to a fraction of the
 * cover's own strength, and every lightness is fixed, so no cover comes out
 * loud and none comes out white.
 *
 * The cards are eleven tones off the page by day and seventeen at night, and
 * twice its strength. At five and eleven they were there on paper, but on a
 * cover whose accent is also its page's color (most of them) the cards went
 * into the page.
 */
fun coverTones(
    accent: Color,
    foot: Color,
    dark: Boolean,
    /** The player's page has no cards on it, and keeps more of the cover: at a list's lightness it was a white screen. */
    player: Boolean = false
): GlassTones {
    val (own, hue) = lch(accent)
    val chroma = accentChroma(own)
    val (footOwn, footHue) = if (foot == Color.Unspecified) 0f to hue else lch(foot)
    // A cover that ends in black, white or gray has no color of its own down
    // there: the page takes the accent's, barely.
    val page = if (footOwn < 4f) hue else footHue
    fun p(tone: Float, c: Float, most: Float) = tone(page, c.coerceIn(minOf(4f, most), most), tone)
    fun t(tone: Float, most: Float) = tone(hue, minOf(chroma, most), tone)
    return if (!dark) {
        pieces(hue, chroma, dark = false).copy(
            surface = if (player) p(92f, footOwn, 9.5f) else p(95.5f, footOwn, 7.5f),
            wash = if (player) p(84f, footOwn * 1.3f, 15.5f) else p(86f, footOwn * 1.3f, 15f),
            surfaceLow = p(92.5f, footOwn, 9.5f),
            card = t(84.5f, 19f), cardHigh = t(80.5f, 22f), lit = t(77f, 29f)
        )
    } else {
        pieces(hue, chroma, dark = true).copy(
            surface = if (player) p(8.5f, footOwn, 9.5f) else p(7.5f, footOwn, 8.5f),
            wash = p(16f, footOwn * 1.2f, 15f), surfaceLow = p(11.5f, footOwn, 10f),
            card = t(24.5f, 16.5f), cardHigh = t(30f, 20f), lit = t(36.5f, 29f)
        )
    }
}

/**
 * These, on a pane of their own container glass: a card there is a tint of
 * the pane, in its ink, so what's behind the pane still comes through it. (A
 * page's own card on a pane was a solid block of nearly the same color.)
 */
fun GlassTones.onPane(): GlassTones {
    fun ink(day: Float, night: Float) = onContainer.copy(alpha = if (dark) night else day)
    return copy(
        surface = container, surfaceLow = ink(0.04f, 0.05f), card = ink(0.06f, 0.08f), cardHigh = ink(0.085f, 0.12f),
        container = ink(0.10f, 0.15f), button = ink(0.10f, 0.15f), chip = ink(0.10f, 0.15f), onSurface = onContainer, onSurfaceVariant = onContainer.copy(alpha = 0.74f),
        outline = ink(0.18f, 0.22f)
    )
}

/**
 * This look's card in another show's color, for a list that runs across shows
 * (Latest, Continue Listening, Downloads): the same lightness as the rest, so
 * the list is still one list, and enough of the hue to tell whose each is.
 */
fun GlassTones.cardOf(source: Color): Color {
    val (own, hue) = lch(source)
    return tone(hue, minOf(accentChroma(own), if (dark) 16f else 17f), if (dark) 22f else 87f)
}

/** A show's color at its own strength, or near it, for what's a picture more than a surface: History's tubes. */
fun GlassTones.fillOf(source: Color): Color {
    val (own, hue) = lch(source)
    return tone(hue, (own * 1.5f).coerceIn(minOf(own * 1.5f, 10f), 38f), if (dark) 66f else 64f)
}

/** What Original's round menu buttons are drawn in ([roundTones]). */
@Immutable
class RoundTones(
    val button: Color,
    val ink: Color,
    /** The one the finger's on, and the × in the middle. */
    val lit: Color,
    val litInk: Color,
    val danger: Color
)

/**
 * Original's Simple Menu (2.7). Its buttons stand on the very card they're
 * about, so they can't be that show's pale tone as a tray's buttons are: on a
 * teal card they were teal circles a hair lighter than it. They're the cover's
 * hue with more of its color and well off the card's lightness, deeper than it
 * by day and lighter at night. A gray cover has no hue to give more of, so
 * there it's the page's [accent].
 */
fun roundTones(cover: Color, accent: Color, dark: Boolean): RoundTones {
    val (own, hue) = lch(cover).let { if (it.first < 7f) lch(accent) else it }
    val c = own * 1.6f
    fun t(tone: Float, most: Float) = tone(hue, minOf(c, most), tone)
    return if (!dark) RoundTones(
        button = t(74f, 34f), ink = t(12f, 18f), lit = t(38f, 46f), litInk = Color.White, danger = Color(0xFF8C0B0B)
    ) else RoundTones(
        button = t(43f, 32f), ink = t(96f, 6f), lit = t(82f, 34f), litInk = t(14f, 18f), danger = Color(0xFFFFB4AB)
    )
}

/**
 * A color's strength at a button's: enough to read as color, but never much
 * more than the cover has. A gray cover with a little green in it is a gray
 * page with a green cast, not a green one.
 */
private const val FULL = 36f
private fun accentChroma(own: Float) = (own * 1.6f).coerceAtMost(FULL)

/** The glass and the type, which are the accent's on any page. The surfaces are the caller's. */
private fun pieces(hue: Float, chroma: Float, dark: Boolean): GlassTones {
    fun t(tone: Float, most: Float = FULL) = tone(hue, minOf(chroma, most), tone)
    val none = Color.Unspecified
    return if (!dark) {
        GlassTones(
            dark = false,
            primary = t(40f), onPrimary = Color.White,
            container = t(85f, 20f), onContainer = t(16f, 22f), button = t(85f, 20f), chip = t(77f, 29f),
            surface = none, surfaceLow = none, card = none, cardHigh = none, wash = none, lit = none,
            onSurface = t(10f, 4f), onSurfaceVariant = t(30f, 8f), outline = t(74f, 13f)
        )
    } else {
        GlassTones(
            dark = true,
            primary = t(80f), onPrimary = t(16f, 22f),
            container = t(31f, 28f), onContainer = t(95f, 8f), button = t(27f, 22f), chip = t(27f, 22f),
            surface = none, surfaceLow = none, card = none, cardHigh = none, wash = none, lit = none,
            onSurface = t(92f, 4f), onSurfaceVariant = t(80f, 8f), outline = t(36f, 11f)
        )
    }
}

/** A color's chroma and hue (radians) in CIE LCh, D65. */
private fun lch(c: Color): Pair<Float, Float> {
    fun lin(v: Float) = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    val r = lin(c.red); val g = lin(c.green); val b = lin(c.blue)
    val x = (0.4124f * r + 0.3576f * g + 0.1805f * b) / 0.95047f
    val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
    val z = (0.0193f * r + 0.1192f * g + 0.9505f * b) / 1.08883f
    fun f(t: Float) = if (t > 0.008856f) cbrt(t) else 7.787f * t + 16f / 116f
    val aStar = 500f * (f(x) - f(y))
    val bStar = 200f * (f(y) - f(z))
    return hypot(aStar, bStar) to atan2(bStar, aStar)
}

/** The color of that hue at [tone] (0 black, 100 white), giving up chroma only where sRGB can't hold it. */
private fun tone(hue: Float, chroma: Float, tone: Float): Color {
    var c = chroma
    while (true) {
        val fy = (tone + 16f) / 116f
        val fx = fy + c * cos(hue) / 500f
        val fz = fy - c * sin(hue) / 200f
        fun inv(t: Float) = if (t > 0.206893f) t * t * t else (t - 16f / 116f) / 7.787f
        val x = 0.95047f * inv(fx); val y = inv(fy); val z = 1.08883f * inv(fz)
        val r = 3.2406f * x - 1.5372f * y - 0.4986f * z
        val g = -0.9689f * x + 1.8758f * y + 0.0415f * z
        val b = 0.0557f * x - 0.2040f * y + 1.0570f * z
        val fits = minOf(r, g, b) > -0.002f && maxOf(r, g, b) < 1.002f
        if (fits || c <= 0f) {
            fun enc(v: Float): Float {
                val k = v.coerceIn(0f, 1f)
                return if (k <= 0.0031308f) 12.92f * k else 1.055f * k.pow(1f / 2.4f) - 0.055f
            }
            return Color(enc(r), enc(g), enc(b))
        }
        c = (c - 1.5f).coerceAtLeast(0f)
    }
}

/** [a] on its way to [b]: a piece of glass turning from one side of the theme to the other. */
fun mixTones(a: GlassTones, b: GlassTones, k: Float): GlassTones {
    if (k <= 0f) return a
    if (k >= 1f) return b
    fun m(x: Color, y: Color) = androidx.compose.ui.graphics.lerp(x, y, k)
    return GlassTones(
        dark = if (k < 0.5f) a.dark else b.dark,
        primary = m(a.primary, b.primary), onPrimary = m(a.onPrimary, b.onPrimary),
        container = m(a.container, b.container), onContainer = m(a.onContainer, b.onContainer), button = m(a.button, b.button), chip = m(a.chip, b.chip),
        surface = m(a.surface, b.surface), surfaceLow = m(a.surfaceLow, b.surfaceLow),
        card = m(a.card, b.card), cardHigh = m(a.cardHigh, b.cardHigh),
        onSurface = m(a.onSurface, b.onSurface), onSurfaceVariant = m(a.onSurfaceVariant, b.onSurfaceVariant),
        outline = m(a.outline, b.outline), wash = m(a.wash, b.wash), lit = m(a.lit, b.lit)
    )
}
