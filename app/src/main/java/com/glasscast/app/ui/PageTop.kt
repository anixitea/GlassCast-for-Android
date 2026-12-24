package com.glasscast.app.ui

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.seaglass.chromePill
import dev.chrisbanes.haze.HazeState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState

/** How far a list's big title has gone up under the clock ([rememberTitleCollapse]). */
@Composable
internal fun rememberTitleCollapse(list: LazyListState): State<Float> =
    rememberTitleCollapse({ list.firstVisibleItemIndex }, { list.firstVisibleItemScrollOffset })

/**
 * The top of a page whose title scrolls away with it: the blur under the
 * clock, and the title again, small, once the big one has gone. It goes over
 * the page's list, in the box that holds both. Library and Settings had this
 * to themselves; Latest kept its title still over a list cut off in a
 * straight line, and Discover and Downloads ran on under the clock.
 */
@Composable
internal fun BoxScope.PageTop(
    title: String,
    list: LazyListState,
    collapse: State<Float>,
    hazeState: HazeState,
    /** Material Glass: the list, for the title's pill to be real glass over it. */
    page: LiquidBackdrop? = null
) {
    val scrolled by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    TopGlassFade(
        hazeState = hazeState,
        pageColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.align(Alignment.TopCenter),
        active = scrolled
    )
    if (scrolled) Box(
        Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .statusBarsPadding()
            .height(60.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        TitlePill(title, collapse, page)
    }
}

/**
 * A page's title, small, in a pill of its own: comes up once the big one is out
 * of the way. It's the same pill as the buttons beside it and as tall, so in
 * Material Glass it takes the page's own backdrop ([page]) and is real glass
 * too. It used to be bare text there, on a wash of the page's color over
 * whatever had scrolled up behind it.
 *
 * It's there or it isn't. (It came in with the scrolling itself, and a page
 * left half way had half a pill over whatever was at its top.)
 */
@Composable
internal fun TitlePill(title: String, collapse: State<Float>, page: LiquidBackdrop?, modifier: Modifier = Modifier, seed: Int = 12) {
    val wanted by remember(collapse) { derivedStateOf { collapse.value > 0.82f } }
    val shown by animateFloatAsState(if (wanted) 1f else 0f, if (wanted) Motion.fine(Motion.pop()) else Motion.fine(Motion.fastSpatial()), label = "titlePill")
    // Not there at all until it starts to arrive: glass costs a little to draw.
    val there by remember { derivedStateOf { shown > 0.01f } }
    if (!there) return
    Box(
        modifier
            .graphicsLayer {
                alpha = (shown * 1.6f).coerceIn(0f, 1f)
                val k = 0.72f + 0.28f * shown
                scaleX = k
                scaleY = k
                // Out of the button beside it.
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .chromePill(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), seed = seed, backdrop = page)
            .heightIn(min = 44.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** How far under the clock a page's big title starts, clear of the bar over it: the same on every tab, so nothing jumps as you go between them. */
internal val PageTitleTop = 56.dp

/**
 * The buttons at a tab's top right: in one pill, in the same place on every
 * tab, and still there when the page has been scrolled. [one] for a single
 * button, whose pill is round. (Each tab had its own idea of these: Latest's
 * and Discover's went up with the title, at two heights and in two styles.)
 */
@Composable
internal fun BoxScope.PageButtons(page: LiquidBackdrop?, one: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .height(60.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Row(
            Modifier
                .chromePill(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), seed = 13, backdrop = page)
                .animateContentSize(Motion.spatial())
                .padding(horizontal = if (one) 2.dp else 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/** Counts the taps on the tab that's already open. */
internal val LocalTabAgain = compositionLocalOf { 0 }

/**
 * Its own tab tapped again: [leave] what's open on the page (true if there
 * was something), and failing that, back up to the top.
 */
@Composable
internal fun OnTabAgain(list: ScrollableState, leave: () -> Boolean = { false }) {
    val taps = LocalTabAgain.current
    // The taps from before this page was opened aren't for it.
    val before = remember { taps }
    LaunchedEffect(taps) {
        if (taps == before || leave()) return@LaunchedEffect
        when (list) {
            is LazyListState -> {
                // From far down it's a short ride: the last few rows, not all of them.
                if (list.firstVisibleItemIndex > 10) list.scrollToItem(10)
                list.animateScrollToItem(0)
            }
            is LazyGridState -> {
                if (list.firstVisibleItemIndex > 14) list.scrollToItem(14)
                list.animateScrollToItem(0)
            }
            else -> list.animateScrollBy(-100_000f)
        }
    }
}
