package com.glasscast.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.theme.LocalIsDark
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout

/** Side inset for floating chrome, so the page shows past it on both edges. */
val GlassGutter = 14.dp

/** Corner radius shared by the mini player and the tab bar, so they stack as one object. */
val GlassCorner = 26.dp

/**
 * The hairline that makes glass read as glass. A light top edge is what a real
 * pane catches, and without it a blurred panel just looks like a smudge.
 */
@Composable
fun glassEdge(): Color =
    if (LocalIsDark.current) Color.White.copy(alpha = 0.12f)
    else Color.White.copy(alpha = 0.55f)

/**
 * Frosted panel. Falls back to a solid container when blur isn't available —
 * Haze needs RenderEffect (API 31+), and below that a translucent panel over
 * unblurred content is worse than an opaque one.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun Modifier.glassPanel(
    hazeState: HazeState,
    shape: RoundedCornerShape,
    container: Color = MaterialTheme.colorScheme.surfaceContainer
): Modifier {
    // Solid now. A live blur here re-rendered whatever
    // was behind it on every frame; an opaque tint costs a single fill.
    val edge = glassEdge()
    return this
        .clip(shape)
        .background(container.copy(alpha = 0.97f))
        .border(0.5.dp, edge, shape)
}

/**
 * What the blur at the top of a page looks at ([TopGlassFade]): this goes on
 * the page's list as its hazeSource, and to the strip. The strip used to be
 * given the app's own source, which holds the whole page and the strip with
 * it. A blur can't look at something it's part of, so it never drew a thing.
 */
@Composable
internal fun rememberPageHaze(): HazeState = remember { HazeState() }.also {
    com.glasscast.app.ui.scenery.ReachScenery(it)
    com.glasscast.app.ui.seaglass.ReachSeaLight(it)
}

/**
 * The blur at the top of a page, once something has scrolled up under the
 * clock: slight, strongest at the screen's edge and gone just below the bar,
 * the way the page softens under the tab bar.
 *
 * It's only a blur. It used to come with a wash of the page's own color, for
 * titles that stood there bare, and that read as fog over whatever cover was
 * going by. The titles are in pills now ([TitlePill]) and need none.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun TopGlassFade(
    /** The page's own, from [rememberPageHaze]. */
    hazeState: HazeState,
    pageColor: Color,
    modifier: Modifier = Modifier,
    /** False while the page is at its top: there's nothing up there but its own still header. */
    active: Boolean = true
) {
    if (!active) return
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val style = remember(pageColor) {
        HazeStyle(backgroundColor = pageColor, tint = HazeTint(pageColor.copy(alpha = 0.10f)), blurRadius = 10.dp, noiseFactor = 0f)
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(statusInset + 76.dp)
            .hazeEffect(state = hazeState, style = style) {
                progressive = HazeProgressive.verticalGradient(startIntensity = 1f, endIntensity = 0f)
                // Whatever sits inside a source only looks at sources below that
                // one unless told otherwise, and every page is inside the app's.
                canDrawArea = { true }
                // Blur a scaled-down copy. Haze's own benchmarks put the saving
                // at 5-20% of its cost: small, but free, and the result is
                // indistinguishable under a blur this soft.
                inputScale = HazeInputScale.Auto
            }
    )
}

/**
 * The blur ramp under the floating chrome — the bottom counterpart to
 * [TopGlassFade].
 *
 * The panels themselves are glass, but content was sliding under them against a
 * hard edge: sharp text right up to the panel's border, blurred text inside it.
 * A ramp behind them blurs the page on the way in, so the transition happens
 * over 100dp instead of at a line.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun BottomGlassFade(
    hazeState: HazeState,
    pageColor: Color,
    /** Read while measuring, so a height that animates re-lays this out without recomposing. */
    height: () -> Dp,
    modifier: Modifier = Modifier
) {
    /*
     * The one blur behind all the bottom chrome. The tab bar used to run its
     * own blur on top of this one — two passes over the same pixels. Now the
     * bar is a tinted pane over this blur, which still reads as frosted glass,
     * and the ramp runs a little stronger at its foot to carry the bar alone.
     */
    Box(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val h = height().roundToPx().coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                layout(placeable.width, h) { placeable.place(0, 0) }
            }
            .hazeEffect(state = hazeState, style = HazeMaterials.ultraThin(pageColor)) {
                progressive = HazeProgressive.verticalGradient(
                    startIntensity = 0f,
                    endIntensity = 0.9f
                )
                inputScale = HazeInputScale.Auto
                noiseFactor = 0f
            }
    )
}

data class GlassTab(val label: String, val icon: ImageVector)

/** Spacer under scrolling content so the last row clears the floating chrome. */
@Composable
fun glassBottomInset(miniPlayerVisible: Boolean): androidx.compose.ui.unit.Dp {
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Liquid Glass: the capsule and the accessory above it, and the gaps.
    if (com.glasscast.app.ui.liquid.LocalLiquid.current != null) {
        return navInset + 8.dp + com.glasscast.app.ui.liquid.liquidChromeHeight(miniPlayerVisible) + 6.dp
    }
    return navInset + 66.dp + if (miniPlayerVisible) 78.dp else 0.dp
}
