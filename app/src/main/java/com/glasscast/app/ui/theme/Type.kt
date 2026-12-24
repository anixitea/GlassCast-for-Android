package com.glasscast.app.ui.theme

import android.content.Context
import android.content.res.Resources
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.glasscast.app.R

/**
 * Google Sans Flex, bundled (2.5).
 *
 * Google Sans is what the Original look always reached for, and for a long
 * time it couldn't ship: proprietary to Google and not licensed for other
 * apps, so Figtree stood in. In late 2025 Google released Google Sans Flex
 * under the SIL Open Font License (see GOOGLE-SANS-FLEX-OFL.txt), and that is
 * the real thing. The plain Google Sans files that float around still say
 * they aren't open source, so this is the one to use.
 *
 * Static files, one per weight, cut from the variable font at width 100 and
 * subset to Latin (about 115 KB each): variation settings came out
 * Regular on some phones. Two optical sizes, as
 * Google's own apps use it: opsz 18 for text, and a tighter opsz 36 cut for
 * titles and headlines.
 *
 * Bundled rather than fetched through downloadable fonts, which would mean a
 * Play Services dependency, a certificate array, and a frame of fallback text
 * on cold start.
 *
 * Sizes stay iOS-leaning rather than Material's defaults. Letter-spacing is
 * expressed relative to size so it scales with the user's font setting.
 */
private val Sans = FontFamily(
    Font(R.font.google_sans_400, FontWeight.Normal),
    Font(R.font.google_sans_500, FontWeight.Medium),
    Font(R.font.google_sans_600, FontWeight.SemiBold),
    Font(R.font.google_sans_700, FontWeight.Bold)
)

/** The display cut for the heavier weights, a tenth lighter than they say: at a title's size bold was a shout. Lighter ones use the text cut. */
private val SansDisplay = FontFamily(
    Font(R.font.google_sans_400, FontWeight.Normal),
    Font(R.font.google_sans_500, FontWeight.Medium),
    Font(R.font.google_sans_display_540, FontWeight.SemiBold),
    Font(R.font.google_sans_display_630, FontWeight.Bold)
)

/** Figtree (OFL; see FIGTREE-OFL.txt): Sea Glass's text face, under its Newsreader titles. */
private val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold)
)

private val TunedType = Typography(
    displaySmall = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Bold,
        fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.4 / 34).em
    ),
    headlineMedium = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = (-0.2 / 24).em
    ),
    titleMedium = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.1 / 17).em
    ),
    titleSmall = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.1 / 15).em
    ),
    bodyMedium = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = Sans, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = (0.6 / 12).em
    )
)

/**
 * The app's type: every Material style in Google Sans Flex, the display and
 * headline styles in its display cut.
 *
 * Only the styles above are tuned; the rest keep Material's sizes. They used
 * to keep Material's font too — the system sans — so anything set in, say,
 * titleLarge or bodyLarge (the show info sheet) came out in the wrong face.
 */
val GlassType: Typography = TunedType.inFamily(Sans, SansDisplay).untracked()

/**
 * No tracking on names and titles. Any at all, and Android sets a word without
 * its ligatures, and Google Sans has one that everybody knows it by: the
 * joined tt of "Settings".
 */
private fun Typography.untracked(): Typography = copy(
    displayLarge = displayLarge.copy(letterSpacing = 0.sp),
    displayMedium = displayMedium.copy(letterSpacing = 0.sp),
    displaySmall = displaySmall.copy(letterSpacing = 0.sp),
    headlineLarge = headlineLarge.copy(letterSpacing = 0.sp),
    headlineMedium = headlineMedium.copy(letterSpacing = 0.sp),
    headlineSmall = headlineSmall.copy(letterSpacing = 0.sp),
    titleLarge = titleLarge.copy(letterSpacing = 0.sp),
    titleMedium = titleMedium.copy(letterSpacing = 0.sp),
    titleSmall = titleSmall.copy(letterSpacing = 0.sp),
    bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
    bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
    bodySmall = bodySmall.copy(letterSpacing = 0.sp),
    labelLarge = labelLarge.copy(letterSpacing = 0.sp)
)

/** This typography with [text] on all fifteen styles, [display] on the display and headline ones. */
private fun Typography.inFamily(text: FontFamily, display: FontFamily = text): Typography = Typography(
    displayLarge = displayLarge.copy(fontFamily = display),
    displayMedium = displayMedium.copy(fontFamily = display),
    displaySmall = displaySmall.copy(fontFamily = display),
    headlineLarge = headlineLarge.copy(fontFamily = display),
    headlineMedium = headlineMedium.copy(fontFamily = display),
    headlineSmall = headlineSmall.copy(fontFamily = display),
    titleLarge = titleLarge.copy(fontFamily = text),
    titleMedium = titleMedium.copy(fontFamily = text),
    titleSmall = titleSmall.copy(fontFamily = text),
    bodyLarge = bodyLarge.copy(fontFamily = text),
    bodyMedium = bodyMedium.copy(fontFamily = text),
    bodySmall = bodySmall.copy(fontFamily = text),
    labelLarge = labelLarge.copy(fontFamily = text),
    labelMedium = labelMedium.copy(fontFamily = text),
    labelSmall = labelSmall.copy(fontFamily = text)
)

/*
 * Sea Glass's type: Newsreader for titles, Figtree for everything else
 * (the Original look moved to Google Sans Flex in 2.5; Sea Glass kept its pair).
 *
 * Newsreader is Production Type's editorial serif (OFL; see
 * NEWSREADER-OFL.txt), bundled as two fixed cuts of its variable font: a
 * display cut (optical size 72, weight 400) for page titles and the player's
 * title, and a text cut (optical size 16, weight 500) for names in lists.
 * It replaced Fraunces in 1.9's third round: Fraunces' soft, wonky shapes
 * read as odd on a phone. One weight each, so nothing may ask for bold: synthesis
 * is off, and a bold request draws the regular cut rather than a smeared one.
 *
 * Newsreader has no Hangul, and what the phone puts in its place is a sans:
 * a Korean title among English ones looked unfinished. So there's a Korean
 * serif behind it (2.7): Noto Serif KR, whose stems at Medium are as heavy as
 * Newsreader's and thin out as much (OFL; see NOTO-SERIF-KR-OFL.txt), a
 * little smaller than itself, since Hangul fills its line where Latin has
 * its small letters. It has the 2,800 syllables that are written, and the
 * hanja that turn up in headlines. One cut goes with both of Newsreader's.
 * (Android 10 and up can put one font behind another. Before that Korean is
 * the phone's own.)
 */
object SeaFaces {
    @Volatile
    private var made: Pair<FontFamily, FontFamily>? = null

    /** Newsreader's display cut, for page titles. */
    val display: FontFamily get() = (made ?: Alone).first

    /** And its text cut, for names in lists. */
    val text: FontFamily get() = (made ?: Alone).second

    /** Reads the fonts, once. Two megabytes of them are Korean, so the app does it early, off the main thread (GlassCastActivity). */
    fun ready(context: Context) {
        if (made != null) return
        synchronized(this) {
            if (made == null) made = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) Alone
            else runCatching { context.resources.let { FontFamily(both(it, R.font.newsreader_display)) to FontFamily(both(it, R.font.newsreader_text)) } }.getOrDefault(Alone)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun both(resources: Resources, latin: Int): android.graphics.Typeface {
        fun face(id: Int) = android.graphics.fonts.FontFamily.Builder(android.graphics.fonts.Font.Builder(resources, id).build()).build()
        return android.graphics.Typeface.CustomFallbackBuilder(face(latin))
            .addCustomFallback(face(R.font.noto_serif_kr))
            .setSystemFallback("serif")
            .build()
    }

    private val Alone = FontFamily(Font(R.font.newsreader_display, FontWeight.Normal)) to FontFamily(Font(R.font.newsreader_text, FontWeight.Normal))
}

/** Newsreader's text cut, for a name set in a list row (Sea Glass only). */
val SeaSerif: FontFamily get() = SeaFaces.text

private fun TextStyle.serif(family: FontFamily, tracking: Float = 0f) = copy(
    fontFamily = family,
    fontWeight = FontWeight.Normal,
    fontSynthesis = androidx.compose.ui.text.font.FontSynthesis.None,
    letterSpacing = tracking.em
)

/** The tuned type in Figtree, with the titles in Newsreader. Once [SeaFaces] is ready. */
val SeaType: Typography by lazy { TunedType.inFamily(Figtree).let { t ->
    t.copy(
        displayLarge = t.displayLarge.serif(SeaFaces.display, -0.02f),
        displayMedium = t.displayMedium.serif(SeaFaces.display, -0.02f),
        displaySmall = t.displaySmall.copy(fontSize = 38.sp, lineHeight = 44.sp).serif(SeaFaces.display, -0.015f),
        headlineLarge = t.headlineLarge.serif(SeaFaces.display, -0.01f),
        headlineMedium = t.headlineMedium.copy(fontSize = 27.sp, lineHeight = 33.sp).serif(SeaFaces.display, -0.01f),
        headlineSmall = t.headlineSmall.serif(SeaFaces.display, -0.005f),
        titleLarge = t.titleLarge.serif(SeaFaces.text),
        titleMedium = t.titleMedium.copy(fontSize = 18.sp, lineHeight = 23.sp).serif(SeaFaces.text, -0.005f),
        // Labels set in capitals (the section names in Settings, a show's
        // episode count) are spaced out, as an eyebrow should be.
        labelMedium = t.labelMedium.copy(letterSpacing = 0.12.em, fontWeight = FontWeight.SemiBold)
    )
} }

/**
 * Google Sans Flex with its ends rounded, for Material Glass (2.7.5): the same
 * font as Original's, turned the other way. It has a dial for how round the
 * ends of its letters are, and here that's all the way up, so they end the way
 * the look's drops do. Original's are cut off square, and bold.
 *
 * Two sets, as Google has it in its own newest apps. The large words are
 * light, since their size says enough. The small ones are a little narrow, and
 * what matters among them is a step heavier and not three.
 *
 * (It was plain Google Sans, in Original's weights, and side by side nobody
 * could tell the two looks' type apart.)
 */
private val Round = FontFamily(
    Font(R.font.google_sans_round_485, FontWeight.Normal),
    Font(R.font.google_sans_round_580, FontWeight.Medium),
    Font(R.font.google_sans_round_580, FontWeight.SemiBold),
    Font(R.font.google_sans_round_580, FontWeight.Bold)
)

private val Soft = FontFamily(
    Font(R.font.google_sans_soft_400, FontWeight.Normal),
    Font(R.font.google_sans_soft_480, FontWeight.Medium),
    Font(R.font.google_sans_soft_540, FontWeight.SemiBold),
    Font(R.font.google_sans_soft_600, FontWeight.Bold)
)

/** The tuned type in the rounded cuts: a page's name light, and what stands over a list or a cover a step heavier. */
val MaterialGlassType: Typography = TunedType.inFamily(Soft, Round).untracked().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontWeight = FontWeight.Normal),
        displayMedium = t.displayMedium.copy(fontWeight = FontWeight.Normal),
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Normal),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Medium),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Medium),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Medium),
        labelMedium = t.labelMedium.copy(letterSpacing = 0.02.em, fontWeight = FontWeight.SemiBold)
    )
}

/** Material Glass's face, for a label that names it in another look. */
val GlassSans: FontFamily get() = Soft
