package com.glasscast.app.tv

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.Background
import com.glasscast.app.data.Settings
import com.glasscast.app.data.Sky
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.colorsOf
import com.glasscast.app.ui.scenery.Wish
import com.glasscast.app.ui.scenery.stillTile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * The backgrounds on a TV (Settings > Background; 2.7).
 *
 * They're the phone's, the weather too, but nothing about them is live. A
 * phone's picture is three screenfuls that slide past each other, with rain
 * falling through them, and a TV has a fraction of a phone's memory. Its
 * picture is painted once, flat, and stands still ([com.glasscast.app.ui.scenery.paintStill]).
 * And a TV doesn't know where it is, so the weather there is the one you pick.
 *
 * It's behind the pages of the rail. A show's page and the player have their
 * covers.
 */

/** What's behind the TV's pages, or null for the cover that's playing. */
@Composable
internal fun rememberTvWish(settings: Settings): Wish? {
    val background by settings.background.collectAsStateWithLifecycle()
    val sky by settings.weatherSky.collectAsStateWithLifecycle()
    val real by settings.weatherReal.collectAsStateWithLifecycle()
    return remember(background, sky, real) { tvWish(background, sky, real) }
}

/** The one it starts with, where a phone would look outside. */
internal val TvSky = Sky.NIGHT

/** [background] as a TV asks for it: always by night. */
internal fun tvWish(background: Background, sky: Sky?, real: Boolean): Wish? = when (background) {
    Background.NONE -> null
    Background.WEATHER -> (sky ?: TvSky).let { Wish(Background.WEATHER, it, real, it.dark) }
    else -> Wish(background, null, real = false, dark = true)
}

/** The pages' colors with [wish] behind them: the sky's own with Weather Coloring on, and quiet words that don't sink into a picture. */
@Composable
internal fun tvColorsOver(cover: ArtworkColors, wish: Wish?, coloring: Boolean): ArtworkColors {
    if (wish == null) return cover
    val tint = wish.sky?.takeIf { coloring }?.let { Color(it.tint) }
    val glass = tvLiquid()
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    return remember(cover, tint, glass, sea) {
        val own = if (tint == null) cover else colorsOf(tint, dark = true).forTv(glass, sea)
        val quiet = lerp(own.contentVariant, own.content, 0.55f)
        own.copy(contentVariant = quiet, tones = own.tones?.copy(onSurfaceVariant = quiet))
    }
}

/** The little pictures Settings has made, so that coming back to it has them there. */
private val made = LruCache<String, ImageBitmap>(40)

/** One at a time: there are thirty of them, and a TV has little to paint them with. */
private val painting = Mutex()

/** [wish] as a little picture [px] big. Null until it's painted. */
@Composable
internal fun rememberTvScene(wish: Wish, px: IntSize): ImageBitmap? {
    val context = LocalContext.current
    val key = "$wish/$px"
    val art by produceState(made.get(key), key) {
        value = made.get(key) ?: painting.withLock { stillTile(context, wish, px) }?.also { made.put(key, it) }
    }
    return art
}
