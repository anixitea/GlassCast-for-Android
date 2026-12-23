package com.glasscast.app.ui

import com.glasscast.app.ui.liquid.liquidBackdrop
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import com.glasscast.app.ui.seaglass.chromePill
import com.glasscast.app.ui.seaglass.seaCoverPool
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Feed
import com.glasscast.app.data.FeedStore
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    store: FeedStore,
    feeds: List<Feed>,
    refreshing: Boolean,
    bottomInset: androidx.compose.ui.unit.Dp,
    onOpenFeed: (Feed) -> Unit,
    /** Everything searching it needs: what's in it, and what an episode found can do. */
    episodeMap: Map<String, List<com.glasscast.app.data.Episode>> = emptyMap(),
    downloads: Map<String, com.glasscast.app.data.DownloadEntry> = emptyMap(),
    playingGuid: String? = null,
    isPlaying: Boolean = false,
    onDownload: (com.glasscast.app.data.Episode) -> Unit = {},
    onTogglePlayed: (com.glasscast.app.data.Episode) -> Unit = {},
    /** Library's search didn't have it: the same words on the Search tab. */
    onLookFurther: (String) -> Unit = {},
    /** Started and not finished (FeedStore.inProgress), minus what's playing. */
    continueListening: List<com.glasscast.app.data.Episode> = emptyList(),
    feedFor: (com.glasscast.app.data.Episode) -> Feed? = { null },
    onResume: (com.glasscast.app.data.Episode) -> Unit = {},
    /** With the point on the page it opens out of: the clock's button. */
    onOpenHistory: (androidx.compose.ui.graphics.TransformOrigin) -> Unit = {},
    /** The +'s other two ways to add shows, in Material Glass (the Search tab, an OPML file). */
    onFindShows: () -> Unit = {},
    onImport: () -> Unit = {},
    /** Episodes not yet played on a show's cover (unplayedCount). */
    unplayed: (Feed) -> Int = { 0 },
    gridSize: com.glasscast.app.data.GridSize = com.glasscast.app.data.GridSize.LARGE,
    onGridSize: (com.glasscast.app.data.GridSize) -> Unit = {},
    /** A show's long-press: Move to folder, Unsubscribe. */
    onShowActions: (Feed) -> Unit = {},
    /** A folder's long-press: Rename, Ungroup. */
    onFolderActions: (String) -> Unit = {},
    /** Opens a folder, out of the point (a fraction of this page) its tile is at. */
    onOpenFolder: (String, androidx.compose.ui.graphics.TransformOrigin) -> Unit = { _, _ -> },
    /** A folder's own cover (FolderArt), or blank. */
    folderCover: (String) -> String = { "" }
) {
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    var showAdd by remember { mutableStateOf(false) }
    // Add by RSS grows out of the + in the bar (2.3).
    val addFrom = rememberMenuAnchor()

    // The grid as tiles: shows, and folders where their first show falls.
    val items = remember(feeds) { libraryItems(feeds) }
    val morph = rememberGridMorph(gridSize)
    val small = morph.shown == com.glasscast.app.data.GridSize.SMALL
    // Where this page is, for turning a folder tile's center into a point on
    // it. Not state: read only at the moment of a tap.
    val page = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    fun originOf(center: Offset): androidx.compose.ui.graphics.TransformOrigin {
        val c = page[0]?.takeIf { it.isAttached }
        if (c == null || center == Offset.Unspecified || c.size.width == 0 || c.size.height == 0) {
            return androidx.compose.ui.graphics.TransformOrigin.Center
        }
        // The page sits still when a tile is tapped, so this is just a shift.
        val local = center - c.localToRoot(Offset.Zero)
        return androidx.compose.ui.graphics.TransformOrigin(
            (local.x / c.size.width).coerceIn(0f, 1f),
            (local.y / c.size.height).coerceIn(0f, 1f)
        )
    }

    val haptics = rememberHaptics()

    /*
     * Pull down to refresh the whole library.
     *
     * This gesture used to open Search, which is where the "ghost" search pill
     * came from: scrolling back up past the top overscrolls, the overscroll
     * counted as a pull, and the indicator faded in over the bar. Pulling a
     * list down means refresh to nearly everyone, so it means refresh here too
     * — and the search field stays where it always was, under the title.
     */
    val pullState = rememberPullToRefreshState()

    // Large title collapses into the bar over 100dp of scroll. Kept as a
    // State and read in layers, not in composition: read directly, it rebuilt
    // this whole screen on every frame of the scroll.
    val collapse = rememberTitleCollapse(
        { gridState.firstVisibleItemIndex },
        { gridState.firstVisibleItemScrollOffset }
    )
    // The search field has scrolled away: its icon joins the pill. A boolean,
    // so this recomposes once at the crossing, not per frame.
    val searchInBar by remember { androidx.compose.runtime.derivedStateOf { collapse.value > 0.6f } }

    // Searching it happens on this page (LibrarySearch.kt).
    val search = rememberLibrarySearch()
    var foundScrolled by remember { mutableStateOf(false) }
    val startSearch = {
        haptics.play(Haptic.Tap)
        scope.launch { search.start(inBar = searchInBar) }
        Unit
    }
    val stopSearch = {
        scope.launch { search.stop(inBar = searchInBar) }
        Unit
    }
    androidx.activity.compose.BackHandler(enabled = search.searching, onBack = stopSearch)
    OnTabAgain(gridState, leave = { search.searching.also { if (it) stopSearch() } })
    // The library steps out from under it altogether once it's open.
    val libraryShown by remember { derivedStateOf { search.open.value < 0.98f } }

    val pageGlass = com.glasscast.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
    val pageHaze = rememberPageHaze()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            haptics.play(Haptic.Select)
            scope.launch { store.refreshAll() }
        },
        state = pullState,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                page[0] = it
                search.page = it
            },
        indicator = {
            CookieRefreshIndicator(
                state = pullState,
                refreshing = refreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
            )
        }
    ) {

        LazyVerticalGrid(
            // As many columns as fit at the grid size's width or more. Large:
            // two on a phone, as before, four or five on a tablet. Small:
            // three on a phone, more on a foldable or tablet.
            columns = GridCells.Adaptive(minSize = morph.shown.cell()),
            state = gridState,
            modifier = Modifier.followTheme()
                .fillMaxSize()
                .underLibrarySearch(search)
                .measuredBy(morph)
                .pinchToResize(gridSize, onGridSize)
                .hazeSource(pageHaze)
                // Frosted Glass: recorded for the bar buttons' glass.
                .liquidBackdrop(pageGlass),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, bottom = bottomInset + 24.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(morph.shown.columnGap()),
            verticalArrangement = Arrangement.spacedBy(morph.shown.rowGap())
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Spacer(Modifier.statusBarsPadding().height(PageTitleTop))
                    Text(
                        text = tr("Podcasts"),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        // Gone before the bar's title arrives, so the two
                        // never show at once.
                        modifier = Modifier.bigTitleFade { collapse.value }
                    )
                    Spacer(Modifier.height(14.dp))
                    // Below the title, not above it: the page should still say
                    // what it is before it offers to leave.
                    RestingSearchPill(
                        onClick = startSearch,
                        modifier = Modifier
                            .onGloballyPositioned { search.field = it }
                            // Up and away: it's the one at the top now.
                            .graphicsLayer { alpha = if (search.open.value > 0f) 0f else 1f }
                    )
                    Spacer(Modifier.height(18.dp))
                }
            }

            // What you're part way through, before the shows: a short row
            // of covers with how far in each one is.
            if (continueListening.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "continue", contentType = "continue") {
                    ContinueListeningRow(
                        episodes = continueListening,
                        feedFor = feedFor,
                        onResume = onResume
                    )
                }
            }

            if (feeds.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyLibrary(onAdd = { showAdd = true })
                }
            }

            items(
                items,
                key = { it.key },
                contentType = { if (it is LibraryItem.Folder) "folder" else "show" }
            ) { item ->
                // Every tile moves to its new place rather than jumping: a show
                // leaving for a folder fades while the others close the gap.
                val tile = Modifier
                    .animateItem(fadeInSpec = tileFadeIn(), placementSpec = tilePlacement(), fadeOutSpec = tileFadeOut())
                    .morphing(morph)
                when (item) {
                    is LibraryItem.Show -> LibraryShowTile(
                        feed = item.feed,
                        unplayed = unplayed(item.feed),
                        small = small,
                        onClick = { onOpenFeed(item.feed) },
                        onLongClick = { onShowActions(item.feed) },
                        modifier = tile
                    )
                    is LibraryItem.Folder -> FolderTile(
                        name = item.name,
                        feeds = item.feeds,
                        unplayed = item.feeds.sumOf { unplayed(it) },
                        small = small,
                        coverUrl = folderCover(item.name),
                        onClick = { center -> onOpenFolder(item.name, originOf(center)) },
                        onLongClick = { onFolderActions(item.name) },
                        modifier = tile
                    )
                }
            }
        }

        // Glass under the bar instead of a solid background that switches on at
        // some scroll offset. The ramp is always there; what changes is only
        // whether there is anything behind it to blur.
        val scrolled by remember {
            derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
        }
        LibrarySearchResults(
            search = search,
            feeds = feeds,
            episodeMap = episodeMap,
            downloads = downloads,
            playingGuid = playingGuid,
            isPlaying = isPlaying,
            bottomInset = bottomInset,
            onOpenFeed = onOpenFeed,
            onPlay = onResume,
            onDownload = onDownload,
            onTogglePlayed = onTogglePlayed,
            onLookFurther = onLookFurther,
            onScrolled = { foundScrolled = it }
        )
        TopGlassFade(
            hazeState = pageHaze,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = if (search.searching) foundScrolled else scrolled
        )

        /*
         * The bar: controls sit in pills rather than
         * straight on the content, so they read over any cover scrolling
         * beneath. Left, the title pill, which arrives only
         * once the big "Podcasts" heading has scrolled away (the two used to
         * overlap mid-scroll). Right, the icons, always in their pill.
         */
        val pillColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        if (libraryShown) Row(
            Modifier
                .asideForLibrarySearch(search, toward = 0.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TitlePill(tr("Podcasts"), collapse, pageGlass)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .chromePill(pillColor, seed = 13, backdrop = pageGlass)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(
                    visible = searchInBar,
                    enter = expandHorizontally() + fadeIn(),
                    exit = shrinkHorizontally() + fadeOut()
                ) {
                    BarButton(Icons.Filled.Search, tr("Search library"), modifier = Modifier.onGloballyPositioned { search.glass = it }, onClick = startSearch)
                }
                val clockAt = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
                BarButton(Icons.Outlined.History, tr("History"), modifier = Modifier.onGloballyPositioned { clockAt[0] = it }) {
                    val at = clockAt[0]?.takeIf { it.isAttached }
                    onOpenHistory(originOf(at?.localToRoot(Offset(at.size.width / 2f, at.size.height / 2f)) ?: Offset.Unspecified))
                }
                BarButton(Icons.Filled.Refresh, tr("Refresh all"), spinning = refreshing) {
                    scope.launch { store.refreshAll() }
                }
                var addMenu by remember { mutableStateOf(false) }
                val glass = com.glasscast.app.ui.liquid.LocalLiquid.current != null
                BarButton(Icons.Filled.Add, if (glass) tr("Add shows") else tr("Add by RSS"), modifier = Modifier.menuAnchor(addFrom)) {
                    if (glass) addMenu = true else showAdd = true
                }
                // Material Glass: the + breaks into every way to add a show.
                if (glass) GlassMenu(
                    expanded = addMenu,
                    onDismiss = { addMenu = false },
                    anchor = addFrom,
                    content = MenuContent(
                        groups = listOf(
                            listOf(
                                MenuItem(tr("Find Shows"), Icons.Filled.Search) { onFindShows() },
                                MenuItem(tr("Add by RSS"), MaterialGlyphs.named("Podcasts")) { showAdd = true },
                                MenuItem(tr("Import OPML"), MaterialGlyphs.named("FileOpen")) { onImport() }
                            )
                        )
                    )
                )
            }
        }

        LibrarySearchField(search, onStop = stopSearch)
    }

    AddFeedPanel(
        expanded = showAdd,
        anchor = addFrom,
        store = store,
        onDismiss = { showAdd = false }
    )

}

@Composable
internal fun BarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    spinning: Boolean = false,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    onClick: () -> Unit
) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (spinning) {
            Spinner(19.dp, MaterialTheme.colorScheme.primary)
        } else {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = if (enabled) tint else tint.copy(alpha = 0.38f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Continue Listening, at the top of Library, laid out the way Apple Music
 * lays out a shelf of songs: columns of three rows that page sideways, the
 * next column peeking in at the edge. Each row is the cover, the episode and
 * its show, and under them how far in you are (a line, and the time left),
 * with a menu button for the episode's actions; a hairline between rows
 * starts where the text does. Tapping a row carries on from where you were.
 * The grid's side margins are undone so the shelf runs to the screen's edges.
 */
@Composable
private fun ContinueListeningRow(
    episodes: List<com.glasscast.app.data.Episode>,
    feedFor: (com.glasscast.app.data.Episode) -> Feed?,
    onResume: (com.glasscast.app.data.Episode) -> Unit
) {
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
    val haptics = rememberHaptics()
    val menus = episodeMenuAvailable()
    val columns = remember(episodes) { episodes.chunked(3) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val corner = if (sea) 12.dp else 10.dp
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
    Column(Modifier.padding(bottom = 10.dp)) {
        // The section's name in the bold the other shelves use (Discover's).
        Text(
            text = tr("Continue Listening"),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.followTheme()
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    // Out past the grid's 20dp margins, so the shelf pages edge to edge.
                    val extra = 20.dp.roundToPx()
                    val wide = constraints.maxWidth + extra * 2
                    val p = measurable.measure(constraints.copy(maxWidth = wide, minWidth = wide))
                    layout(constraints.maxWidth, p.height) { p.place(-extra, 0) }
                }
        ) {
            // A column is the screen less a peek of the next one; one column
            // alone takes the width.
            val columnWidth = if (columns.size > 1) maxWidth - 20.dp - 44.dp else maxWidth - 40.dp
            androidx.compose.foundation.lazy.LazyRow(
                state = listState,
                flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(
                    listState,
                    androidx.compose.foundation.gestures.snapping.SnapPosition.Start
                ),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.followTheme().fillMaxWidth()
            ) {
                items(columns.size, key = { "continue-col:" + columns[it].first().guid }) { c ->
                    Column(Modifier.width(columnWidth)) {
                        // Each row's anchor up front, so the line between two
                        // rows can see whether either is being held.
                        val anchors = List(columns[c].size) { rememberMenuAnchor() }
                        columns[c].forEachIndexed { i, episode ->
                            val feed = feedFor(episode)
                            val art = episode.imageUrl.ifBlank { feed?.imageUrl.orEmpty() }
                            val left = (episode.durationMs - episode.positionMs).coerceAtLeast(0L)
                            // Its menu, from its ⋯ or by holding the row (2.4),
                            // the row swelling and lifting as it opens.
                            var menuOpen by remember { mutableStateOf(false) }
                            var held by remember { mutableStateOf(false) }
                            val row = anchors[i]
                            // A group of flat cards, as every list is, each in its show's color. In Sea
                            // Glass plain lines, or a card for each when there's a picture behind the page.
                            val group = groupedRow(rowColor(rememberArtworkColors(art).first), playing = false, first = i == 0, last = i == columns[c].lastIndex, anchor = row)
                            val card = group ?: lineCard(art)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(86.dp)
                                    // Held, it lifts as a card with as much page
                                    // left of the cover as right of the ⋯: the row
                                    // reaches that far out past the cover (it
                                    // started at the cover's edge, 2.4).
                                    .layout { measurable, constraints ->
                                        val extra = if (card != null) 0 else LiftMargin.roundToPx()
                                        val w = constraints.maxWidth + extra
                                        val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                                        layout(constraints.maxWidth, p.height) { p.place(-extra, 0) }
                                    }
                                    // Cut to the corners it has where it is in the group ([groupedRow] has set them), or the
                                    // page behind a rounder one shows in the corners of the lifted card.
                                    .then(
                                        if (group != null) Modifier.menuAnchor(row, row.corner, row.foot)
                                        else Modifier.menuAnchor(row, if (card != null) 20.dp else corner + LiftMargin)
                                    )
                                    .then(card ?: Modifier)
                                    .holdForMenu(
                                        row,
                                        onClick = {
                                            haptics.play(Haptic.Resume)
                                            onResume(episode)
                                        },
                                        onHold = if (menus) ({
                                            held = true
                                            menuOpen = true
                                        }) else null
                                    )
                                    .padding(start = LiftMargin, end = if (card != null) 6.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Artwork(url = art, sizeDp = 64.dp, corner = corner)
                                Spacer(Modifier.width(13.dp))
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    Column(Modifier.align(Alignment.CenterStart)) {
                                        Text(
                                            text = episode.title,
                                            style = com.glasscast.app.ui.seaglass.rowTitleStyle(),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = feed?.title.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(7.dp))
                                        // How far in: the played part of a short
                                        // line, and the time that's left.
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                Modifier
                                                    .width(56.dp)
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(track)
                                            ) {
                                                Box(
                                                    Modifier
                                                        .fillMaxWidth(episode.progress.coerceIn(0.05f, 1f))
                                                        .fillMaxHeight()
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if (left > 0) tr("{0} left", formatCompact(left)) else formatCompact(episode.durationMs),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = accent,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                // Its ⋯, the menu growing out of it (2.3).
                                EpisodeMoreButton(
                                    episode = episode,
                                    expanded = menuOpen,
                                    onExpandedChange = {
                                        if (it) held = false
                                        menuOpen = it
                                    },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    size = 40.dp,
                                    anchor = if (held) PressedAnchor else null
                                )
                            }
                            // The line under the words, between two rows. Out of
                            // the rows, and gone while either swells, so a held
                            // row lifts as a clean card (the lines used to show
                            // along its top and bottom edges).
                            if (card != null) {
                                if (i < columns[c].lastIndex) Spacer(Modifier.height(if (group != null) 3.dp else 6.dp))
                            } else if (i < columns[c].lastIndex) {
                                val below = anchors[i + 1]
                                Box(
                                    Modifier
                                        .padding(start = 64.dp + 13.dp, end = 40.dp)
                                        .fillMaxWidth()
                                        .height(0.5.dp)
                                        .graphicsLayer {
                                            val swell = maxOf(row.lift.value, below.lift.value) - 1f
                                            alpha = 1f - (swell / 0.01f).coerceIn(0f, 1f)
                                        }
                                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * How far a Continue Listening row reaches out past its cover, so held it
 * lifts with the same margin of page left of the cover as right of the ⋯
 * (whose button keeps about this much beside the dots).
 */
private val LiftMargin = 12.dp

@Composable
private fun EmptyLibrary(onAdd: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = tr("Nothing here yet"),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = tr("Paste an RSS feed URL to add your first show. Directory search arrives in the next build."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(20.dp))
        Pill(label = tr("Add a show"), active = true, onClick = onAdd)
    }
}


@Composable
private fun RestingSearchPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .glassField(MaterialTheme.colorScheme.surfaceContainerHigh, 25.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = tr("Search your library"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

