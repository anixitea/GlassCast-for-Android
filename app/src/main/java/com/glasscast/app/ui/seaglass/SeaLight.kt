package com.glasscast.app.ui.seaglass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * What of the pages looks at the light behind them: the blur at the top of
 * each one that's up. It had the bare paper in it, so a page that was scrolled
 * was cut across under the clock where the light stopped.
 */
@Stable
internal class SeaGround { val hazes = mutableStateListOf<HazeState>() }

/** The light behind the page this is on. Null in the other looks, and on a page with a ground of its own. */
internal val LocalSeaGround = compositionLocalOf<SeaGround?> { null }

/** Tells the light about a page's own blur, for as long as the page is up. */
@Composable
internal fun ReachSeaLight(haze: HazeState) {
    val ground = LocalSeaGround.current ?: return
    DisposableEffect(ground, haze) {
        ground.hazes += haze
        onDispose { ground.hazes -= haze }
    }
}

/**
 * The light on Sea Glass's pages (2.7): the accent's glass and two waters,
 * pooled at the top of the paper the way sun comes through a window with
 * colored glass standing in it. It lies still, and shifts a little as you go
 * from tab to tab. The paper was bare before, and the look with the most color
 * in it had the plainest pages. Not there with a picture behind the pages, or
 * on AMOLED Black.
 */
@Composable
internal fun SeaLight(tab: Int, modifier: Modifier = Modifier, under: SeaGround? = null) {
    val sea = LocalSea.current ?: return
    if (sea.ground == Color.Black) return
    val at by animateFloatAsState(tab.toFloat(), spring(dampingRatio = 1f, stiffness = 50f), label = "seaLight")
    val brand by animateColorAsState(sea.brand.body, tween(900), label = "seaBrand")
    val lagoon = if (sea.dark) Color(0xFF1D4A55) else Pigments.Lagoon.body
    val mint = if (sea.dark) Color(0xFF1C4A3E) else Pigments.Mint.body
    // Every page's blur reads it too, under what the page itself has.
    val watched = under?.hazes?.fold(modifier) { m, haze -> m.hazeSource(haze, zIndex = -1f) } ?: modifier
    Canvas(watched.fillMaxSize()) {
        val w = minOf(size.width, size.height)
        fun pool(color: Color, x: Float, y: Float, reach: Float, strength: Float) {
            val c = Offset(size.width * x, w * y)
            val r = w * reach
            drawCircle(
                Brush.radialGradient(
                    0f to color.copy(alpha = strength), 0.45f to color.copy(alpha = strength * 0.52f), 1f to color.copy(alpha = 0f),
                    center = c, radius = r
                ),
                radius = r, center = c
            )
        }
        val shift = (at - 2.5f) * 0.045f
        val k = if (sea.dark) 0.85f else 1f
        pool(lagoon, 1.02f - shift * 1.6f, 0.02f, 1.00f, 0.62f * k)
        pool(brand, 0.02f - shift, 0.10f, 0.92f, 0.70f * k)
        pool(mint, 0.62f - shift * 2.2f, 0.66f, 0.70f, 0.34f * k)
    }
}
