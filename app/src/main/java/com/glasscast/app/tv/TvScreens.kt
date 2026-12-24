@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.glasscast.app.tv

import com.glasscast.app.data.art
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.graphicsLayer
import com.glasscast.app.ui.liquid.pagePiece
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import com.glasscast.app.data.aToZ
import com.glasscast.app.ui.tr
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import com.glasscast.app.ui.rememberArtworkColors
import com.glasscast.app.ui.NewestFirstIcon
import com.glasscast.app.ui.OldestFirstIcon
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import com.glasscast.app.ui.chromeButton
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import com.glasscast.app.ui.requestWhenReady
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.DirectoryResult
import com.glasscast.app.data.Episode
import com.glasscast.app.data.EpisodeSort
import com.glasscast.app.data.Feed
import com.glasscast.app.data.FeedStore
import com.glasscast.app.data.ITunesDirectory
import com.glasscast.app.data.PodcastGenres
import com.glasscast.app.data.Settings
import com.glasscast.app.data.ShowSort
import com.glasscast.app.ui.Artwork
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.formatCompact
import com.glasscast.app.ui.formatDate
import com.glasscast.app.ui.stripHtml
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.layout
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.seaCoverPool

/**
 * Foot of every list. The now-playing bar used to sit here and needed clearing;
 * with it gone this is just overscan plus a little breathing room, which gives
 * the lists back about 130dp of usable height.
 */
@Composable
private fun bottomRoom(hasNowPlaying: Boolean) = TvSpacing.overscanV + 16.dp

@Composable
internal fun TvHeading(title: String, subtitle: String?, colors: ArtworkColors) {
    Column(Modifier.padding(bottom = 20.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = colors.content
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.contentVariant
            )
        }
    }
}

// ---------------------------------------------------------------- library

/**
 * Five across on a 16:9 panel: wide enough that a cover is legible from the
 * sofa, tight enough that a row is one sweep of the eye.
 */
internal const val TV_COLUMNS = 5

/** Shows as Settings' Show Order has them. */
internal fun List<Feed>.inOrder(order: ShowSort, latestAt: (Feed) -> Long): List<Feed> = when (order) {
    ShowSort.RECENTLY_UPDATED -> sortedByDescending(latestAt)
    ShowSort.RECENTLY_PLAYED -> sortedByDescending { it.lastPlayedAt }
    ShowSort.A_TO_Z -> aToZ()
}

@Composable
fun TvLibraryScreen(
    feeds: List<Feed>,
    showSort: ShowSort,
    latestAt: (Feed) -> Long,
    colors: ArtworkColors,
    hasNowPlaying: Boolean,
    focusRequester: FocusRequester,
    onOpenFeed: (Feed) -> Unit,
    /** Started and not finished (FeedStore.inProgress), minus what's playing. */
    continueListening: List<Episode> = emptyList(),
    feedFor: (Episode) -> Feed? = { null },
    onPlay: (Episode) -> Unit = {},
    onEpisodeMenu: (Episode) -> Unit = {},
    /** Episodes not yet played, for the count on a cover (2.1). */
    unplayed: (Feed) -> Int = { 0 },
    /** Folders come from the phone (2.1): the TV shows them and opens them. */
    onOpenFolder: (String) -> Unit = {},
    /** A folder's own cover, set on the phone, or blank. */
    folderCover: (String) -> String = { "" }
) {
    val ordered = remember(feeds, showSort) { feeds.inOrder(showSort, latestAt) }
    val items = remember(ordered) { com.glasscast.app.ui.libraryItems(ordered) }
    // Back from a show or a folder comes in on it, with the page where it was.
    val kept = LocalTvKept.current
    val cameFrom = remember { kept.opened(TvKept.LIBRARY) }
    val home = remember(items) { items.indexOfFirst { it.key == cameFrom } }

    if (ordered.isEmpty()) {
        // The empty state has to be focusable too. Every screen is handed a
        // FocusRequester and something has to carry it, or focus arrives at a
        // screen with nowhere to land and the remote stops responding.
        TvEmpty(
            title = tr("Nothing here yet"),
            body = tr("Add shows from the Search tab, or import an OPML file from the phone app."),
            colors = colors,
            focusRequester = focusRequester
        )
        return
    }

    val grid = kept.grid(TvKept.LIBRARY)
    val top = rememberTvTop { grid.animateScrollToItem(0) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Fixed(TV_COLUMNS),
        contentPadding = PaddingValues(
            start = TvTileMargin,
            end = TvTileMargin,
            top = TvSpacing.overscanV,
            bottom = bottomRoom(hasNowPlaying)
        ),
        horizontalArrangement = Arrangement.spacedBy(TvTileGap),
        verticalArrangement = Arrangement.spacedBy(TvTileGap),
        modifier = Modifier.fillMaxSize()
    ) {
        // What you were in the middle of, one press from the top: a row of
        // wide cards above the shows. Focus starts on the first of them.
        if (continueListening.isNotEmpty()) {
            item(key = "continue", span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
                Column(Modifier.padding(bottom = 8.dp).then(top.first("continue"))) {
                    Text(
                        text = tr("Continue Listening"),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.content,
                        modifier = Modifier.padding(start = TvSpacing.overscanH - TvTileMargin)
                    )
                    TvUsualScroll { LazyRow(
                        state = kept.list(TvKept.LIBRARY + ":continue"),
                        // Out to the screen's edges, so the row scrolls under the
                        // margins and a focused card's grow isn't clipped.
                        modifier = Modifier.bleed(TvTileMargin),
                        // In line with the tiles' edges under it, or left from a card
                        // went down to a tile and not to the rail.
                        contentPadding = PaddingValues(horizontal = TvTileMargin, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(continueListening, key = { _, e -> "continue:" + e.guid }) { index, episode ->
                            TvContinueCard(
                                episode = episode,
                                feed = feedFor(episode),
                                colors = colors,
                                modifier = when {
                                    index > 0 -> Modifier
                                    home < 0 -> Modifier.tvLeftIsRail().focusRequester(focusRequester)
                                    else -> Modifier.tvLeftIsRail()
                                },
                                onLongClick = { onEpisodeMenu(episode) },
                                onClick = { onPlay(episode) }
                            )
                        }
                    } }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.padding(start = TvSpacing.overscanH - TvTileMargin)) {
                TvHeading(tr("Podcasts"), tr("{0} shows", ordered.size), colors)
            }
        }

        itemsIndexed(
            items,
            key = { _, item -> item.key },
            contentType = { _, item -> if (item is com.glasscast.app.ui.LibraryItem.Folder) "folder" else "show" }
        ) { index, item ->
            val starts = if (home >= 0) index == home else index == 0 && continueListening.isEmpty()
            val first = (if (index % TV_COLUMNS == 0) Modifier.tvLeftIsRail() else Modifier)
                .then(if (index < TV_COLUMNS && continueListening.isEmpty()) top.first(item.key) else Modifier)
                .then(if (starts) Modifier.focusRequester(focusRequester) else Modifier)
            when (item) {
                is com.glasscast.app.ui.LibraryItem.Show -> TvShowTile(
                    feed = item.feed,
                    unplayed = unplayed(item.feed),
                    colors = colors,
                    modifier = first,
                    onClick = {
                        kept.open(TvKept.LIBRARY, item.key)
                        onOpenFeed(item.feed)
                    }
                )
                is com.glasscast.app.ui.LibraryItem.Folder -> TvFolderTile(
                    name = item.name,
                    feeds = item.feeds,
                    unplayed = item.feeds.sumOf { unplayed(it) },
                    colors = colors,
                    coverUrl = folderCover(item.name),
                    modifier = first,
                    onClick = {
                        kept.open(TvKept.LIBRARY, item.key)
                        onOpenFolder(item.name)
                    }
                )
            }
        }
    }
    }
}

/**
 * A Continue listening card: the cover, the show, the title, and how far in
 * (a bar and the time left). Select plays it from where it was left; holding
 * select opens the episode menu.
 */
@Composable
internal fun TvContinueCard(
    episode: Episode,
    feed: Feed?,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    val ring = colors.chromeButton
    val art = episode.art(feed)
    val rest = tvCard(colors, art)
    Row(
        modifier
            .width(470.dp)
            .tvFocusable(
                shape = RoundedCornerShape(TvCardCorner),
                accent = ring,
                scale = 1.04f,
                rest = rest,
                lift = tvLift(ring, rest),
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(TvTilePad),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(url = art, sizeDp = 104.dp, corner = TvCoverCorner)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = feed?.title.orEmpty().uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.contentVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.content.copy(alpha = 0.16f))
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(episode.progress.coerceIn(0f, 1f))
                            .background(ring)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = tr("{0} left", formatCompact(episode.durationMs - episode.positionMs)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.contentVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Widens a child by [by] on each side of the room it's given, for a row
 * inside a padded list that should still run to the screen's edges.
 */
private fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val wide = constraints.copy(
        minWidth = (constraints.minWidth + extra * 2).coerceAtMost(constraints.maxWidth + extra * 2),
        maxWidth = constraints.maxWidth + extra * 2
    )
    val placeable = measurable.measure(wide)
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

// ----------------------------------------------------------------- discover

/**
 * What the Discover hold menu needs from the screen that opened it: the show,
 * and how to put focus back when the menu closes.
 *
 * [onClosed] with `hide = true` means the show is leaving the screen
 * (followed or Not interested) — it's hidden at once, and focus goes to
 * whatever slides into its place. [onRestore] brings it back if following
 * failed.
 */
class TvShowMenuRequest(
    val result: com.glasscast.app.data.DirectoryResult,
    val onClosed: (hide: Boolean) -> Unit,
    val onRestore: () -> Unit
)

/**
 * Where focus should land when a menu closes: a card, by row and position.
 * [claimed] is a plain field on purpose — clearing a state here would
 * recompose the claiming card and cancel its own focus request mid-flight.
 */
private class FocusSlot(val row: String, val index: Int) {
    var claimed = false
}

/** Written from focus callbacks and read in effects — not state, so it never recomposes. */
private class FocusFlag {
    var inList = false
}

/**
 * Discover, for the sofa: the phone's shelves, laid out for a remote.
 *
 * Same recommendations as the phone — the library's own genres, shows played
 * in the last fortnight weighted up, charts minus anything followed — built by
 * the same shared function, so the two can never disagree. Each shelf is a row;
 * the D-pad moves along it, up and down moves between shelves. OK opens the
 * show's preview; **holding OK** opens a menu to follow it or mark it Not
 * interested without leaving Discover.
 *
 * Focus is looked after, because on a TV a card vanishing from under focus
 * leaves the remote pointing at nothing:
 * - when the menu closes, focus returns to the card — or, if the card left,
 *   to the one that slid into its place (the last in its row if it was the
 *   last; the first card if its whole row went);
 * - when the shelves are rebuilt (following changes the genres they come
 *   from), focus that was in the list and lost its card goes to the first card.
 */
@Composable
fun TvDiscoverScreen(
    feeds: List<Feed>,
    store: com.glasscast.app.data.FeedStore,
    colors: ArtworkColors,
    hasNowPlaying: Boolean,
    focusRequester: FocusRequester,
    onSubscribed: (String) -> Unit,
    /** Marked "Not interested" on the phone; the TV respects it too. */
    hidden: Set<String> = emptySet(),
    onShowMenu: (TvShowMenuRequest) -> Unit = {}
) {
    // Back from a show opens on the same shelves, on the card it was opened
    // from. They used to be found all over again, for a page of "Finding shows…".
    val kept = LocalTvKept.current
    var shelves by remember { mutableStateOf(kept.shelves?.second) }
    val cameFrom = remember { kept.opened(TvKept.DISCOVER) }
    // Shows that left through the hold menu, hidden at once — before a
    // follow has finished, or Settings has written Not interested.
    var gone by remember { mutableStateOf(emptySet<String>()) }
    var returnTo by remember { mutableStateOf<FocusSlot?>(null) }
    val focusFlag = remember { FocusFlag() }

    // Libraries from before category parsing need their categories fetched
    // once, or every recommendation falls back to the generic charts.
    LaunchedEffect(Unit) {
        if (feeds.any { it.categories.isEmpty() }) runCatching { store.backfillCategories() }
    }
    val genreKey = feeds.joinToString { it.url + ":" + it.categories.size + ":" + it.lastPlayedAt / 86_400_000 }
    // The country Settings picks (2.6.5), or where the TV is.
    val region by (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp)
        .settings.storeRegion.collectAsStateWithLifecycle()
    LaunchedEffect(genreKey, region) {
        val madeFor = "$genreKey@$region"
        if (kept.shelves?.first == madeFor) return@LaunchedEffect
        val built = runCatching { com.glasscast.app.ui.buildShelves(feeds) }.getOrDefault(emptyList())
        val hadFocus = focusFlag.inList
        shelves = built
        // Nothing found is asked for again next time.
        kept.shelves = if (built.isEmpty()) null else madeFor to built
        if (hadFocus) {
            // If the focused card survived the rebuild, focus is still in the
            // list and nothing happens. If it didn't, focus went with it.
            delay(160)
            if (!focusFlag.inList) focusRequester.requestWhenReady()
        }
    }

    val followed = remember(feeds) { feeds.map { it.url.lowercase() }.toSet() }
    val loaded = shelves?.map { shelf ->
        shelf.copy(items = shelf.items.filterNot {
            it.feedUrl in hidden || it.feedUrl in gone || it.feedUrl.lowercase() in followed
        })
    }?.filter { it.items.isNotEmpty() }
    // The loading card held focus; when the shelves replace it, hand focus to
    // the first card, or the remote would be pointing at nothing.
    val opensLoaded = remember { loaded != null }
    LaunchedEffect(loaded != null) {
        if (loaded != null && !opensLoaded) focusRequester.requestWhenReady()
    }
    // A card claims [returnTo] if it's there; if its whole row went, nothing
    // can, and focus goes to the first card.
    LaunchedEffect(returnTo) {
        val slot = returnTo ?: return@LaunchedEffect
        delay(200)
        if (!slot.claimed) {
            slot.claimed = true
            focusRequester.requestWhenReady()
        }
    }

    fun menuFor(result: com.glasscast.app.data.DirectoryResult, row: String, index: Int) {
        onShowMenu(
            TvShowMenuRequest(
                result = result,
                onClosed = { hide ->
                    if (hide) gone = gone + result.feedUrl
                    returnTo = FocusSlot(row, index)
                },
                onRestore = { gone = gone - result.feedUrl }
            )
        )
    }

    /** Focus for one card: claims [returnTo] when it names this slot. */
    @Composable
    fun rememberCardFocus(row: String, index: Int, rowSize: Int): FocusRequester {
        val me = remember { FocusRequester() }
        val slot = returnTo
        LaunchedEffect(slot) {
            if (slot != null && !slot.claimed && slot.row == row && index == slot.index.coerceAtMost(rowSize - 1)) {
                slot.claimed = true
                me.requestWhenReady()
            }
        }
        return me
    }

    when {
        loaded == null -> TvEmpty(
            title = tr("Finding shows…"),
            body = tr("Building picks from the shows you follow."),
            colors = colors,
            focusRequester = focusRequester
        )
        loaded.isEmpty() -> TvEmpty(
            title = tr("Nothing to suggest right now"),
            body = tr("Couldn't reach the podcast directory. Check the connection and come back."),
            colors = colors,
            focusRequester = focusRequester
        )
        else -> { val list = kept.list(TvKept.DISCOVER)
        val top = rememberTvTop { list.animateScrollToItem(0) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) { LazyColumn(
            state = list,
            contentPadding = PaddingValues(top = TvSpacing.overscanV, bottom = bottomRoom(hasNowPlaying)),
            verticalArrangement = Arrangement.spacedBy(30.dp),
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { focusFlag.inList = it.hasFocus }
        ) {
            item {
                Box(Modifier.padding(horizontal = TvSpacing.overscanH)) {
                    TvHeading(
                        tr("Discover"),
                        if (feeds.isEmpty()) "What people are listening to" else tr("Picked from the shows you follow"),
                        colors
                    )
                }
            }
            // The phone's "Top picks for you": the head of each shelf as big
            // cover cards, title over a darkening foot. Not repeated below.
            val picks = loaded.flatMap { it.items.take(2) }.distinctBy { it.feedUrl }.take(6)
            val pickUrls = picks.map { it.feedUrl }.toSet()
            val rows = loaded
                .map { it.copy(items = it.items.filterNot { r -> r.feedUrl in pickUrls }) }
                .filter { it.items.isNotEmpty() }
            // Where the remote comes in: the card a show was opened from, if
            // it's still there, or the first of all.
            fun cardName(row: String, r: com.glasscast.app.data.DirectoryResult) = row + "|" + r.feedUrl
            val names = picks.map { cardName(PICKS_ROW, it) } + rows.flatMap { row -> row.items.map { cardName(row.title, it) } }
            val home = cameFrom?.takeIf { it in names } ?: names.firstOrNull()

            if (picks.isNotEmpty()) {
                item(key = "picks", contentType = "picks") {
                    Column(top.first("picks")) {
                        Text(
                            text = tr("Top picks for you"),
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.content,
                            modifier = Modifier.padding(horizontal = TvSpacing.overscanH)
                        )
                        TvUsualScroll { LazyRow(
                            state = kept.list(TvKept.DISCOVER + PICKS_ROW),
                            contentPadding = PaddingValues(horizontal = TvTileMargin, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(TvTileGap)
                        ) {
                            itemsIndexed(picks, key = { _, r -> "pick:" + r.feedUrl }) { index, result ->
                                val me = rememberCardFocus(PICKS_ROW, index, picks.size)
                                TvPickCard(
                                    result = result,
                                    colors = colors,
                                    busy = false,
                                    modifier = (if (index == 0) Modifier.tvLeftIsRail() else Modifier)
                                        .focusRequester(me)
                                        .then(if (cardName(PICKS_ROW, result) == home) Modifier.focusRequester(focusRequester) else Modifier),
                                    onLongClick = { menuFor(result, PICKS_ROW, index) }
                                ) {
                                    kept.open(TvKept.DISCOVER, cardName(PICKS_ROW, result))
                                    onSubscribed(result.feedUrl)
                                }
                            }
                        } }
                    }
                }
            }

            items(rows, key = { it.title }, contentType = { "shelf" }) { shelf ->
                Column(if (picks.isEmpty() && shelf === rows.first()) top.first("shelf") else Modifier) {
                    Column(Modifier.padding(horizontal = TvSpacing.overscanH)) {
                        Text(
                            text = shelf.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.content
                        )
                        Text(
                            text = shelf.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.contentVariant
                        )
                    }
                    TvUsualScroll { LazyRow(
                        state = kept.list(TvKept.DISCOVER + shelf.title),
                        // Vertical room so a focused card's scale-up isn't clipped.
                        contentPadding = PaddingValues(horizontal = TvTileMargin, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(TvTileGap)
                    ) {
                        itemsIndexed(shelf.items, key = { _, result -> shelf.title + result.feedUrl }) { index, result ->
                            val me = rememberCardFocus(shelf.title, index, shelf.items.size)
                            Column(
                                (if (index == 0) Modifier.tvLeftIsRail() else Modifier)
                                    .width(210.dp + TvTilePad * 2)
                                    .focusRequester(me)
                                    .then(if (cardName(shelf.title, result) == home) Modifier.focusRequester(focusRequester) else Modifier)
                                    .tvFocusable(
                                        accent = colors.chromeButton,
                                        onLongClick = { menuFor(result, shelf.title, index) }
                                    ) {
                                        kept.open(TvKept.DISCOVER, cardName(shelf.title, result))
                                        onSubscribed(result.feedUrl)
                                    }
                                    .padding(TvTilePad)
                            ) {
                                Artwork(url = result.artworkUrl, sizeDp = 210.dp, corner = TvCoverCorner)
                                Spacer(Modifier.height(10.dp))
                                Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                                    Text(
                                        text = result.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.content,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = result.author,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.contentVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } }
                }
            }
        } } }
    }
}

/** The picks row's name for [FocusSlot] — can't collide with a shelf title. */
private const val PICKS_ROW = "::picks::"

/** A big cover card: the art full-bleed, the name over a darkening foot. */
@Composable
private fun TvPickCard(
    result: com.glasscast.app.data.DirectoryResult,
    colors: ArtworkColors,
    busy: Boolean,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Box(
        modifier
            .size(width = 236.dp + TvTilePad * 2, height = 288.dp + TvTilePad * 2)
            .tvFocusable(
                shape = RoundedCornerShape(32.dp),
                accent = colors.chromeButton,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(TvTilePad)
            .clip(RoundedCornerShape(24.dp))
    ) {
        Artwork(
            url = result.artworkUrl,
            sizeDp = 288.dp,
            corner = 0.dp,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.8f)
                    )
                )
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp)
        ) {
            Text(
                text = result.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (busy) tr("Following") + "…" else result.author,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ----------------------------------------------------------------- latest

@Composable
fun TvLatestScreen(
    feeds: List<Feed>,
    episodeMap: Map<String, List<Episode>>,
    colors: ArtworkColors,
    refreshing: Boolean,
    hasNowPlaying: Boolean,
    focusRequester: FocusRequester,
    onRefresh: () -> Unit,
    onPlay: (Episode) -> Unit,
    playingGuid: String? = null,
    onEpisodeMenu: (Episode) -> Unit = {}
) {
    val feedsByUrl = remember(feeds) { feeds.associateBy { it.url } }
    val latest = remember(episodeMap, feeds) {
        episodeMap.filterKeys(feedsByUrl::containsKey)
            .values.flatten()
            .sortedByDescending { it.pubDate }
            .take(120)
    }

    val list = LocalTvKept.current.list(TvKept.LATEST)
    val top = rememberTvTop { list.animateScrollToItem(0) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(
            start = TvSpacing.overscanH,
            end = TvSpacing.overscanH,
            top = TvSpacing.overscanV,
            bottom = bottomRoom(hasNowPlaying)
        ),
        verticalArrangement = Arrangement.spacedBy(tvRowGap()),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TvHeading(
                        tr("Latest"),
                        tr("{0} unplayed across {1} shows", latest.count { !it.effectivelyPlayed }, feeds.size),
                        colors
                    )
                }
                TvPillButton(
                    label = if (refreshing) tr("Refreshing…") else tr("Refresh"),
                    icon = Icons.Filled.Refresh,
                    colors = colors,
                    busy = refreshing,
                    modifier = Modifier.tvLeftIsRail().then(top.first("refresh")).then(if (latest.isEmpty()) Modifier.focusRequester(focusRequester) else Modifier),
                    onClick = onRefresh
                )
            }
        }

        itemsIndexed(latest, key = { _, it -> it.guid }, contentType = { _, _ -> "episode" }) { index, episode ->
            TvEpisodeRow(
                episode = episode,
                feed = feedsByUrl[episode.feedUrl],
                colors = colors,
                showArtwork = true,
                first = index == 0,
                last = index == latest.lastIndex,
                // It opens on the newest one.
                modifier = if (index == 0) top.first("newest").focusRequester(focusRequester) else Modifier,
                onClick = { onPlay(episode) },
                onLongClick = { onEpisodeMenu(episode) },
                isCurrent = episode.guid == playingGuid
            )
        }
    }
    }
}

// ------------------------------------------------------------------- show

/**
 * The show page on TV — follows the phone's. It sits on the show's own blurred
 * cover (not the now-playing one) under a dark veil, and takes that cover's
 * colors for its buttons and accents.
 *
 * Scrolling: on a TV, Compose's default brings every focused item to 30% of
 * the list's height. The header's buttons sit lower than that, so focusing
 * any of them scrolled the page down — cutting off the title and cover —
 * while the header's own scroll-to-top pulled it back: the page slid up and
 * down on every move between Resume, Refresh and Back. Here the list only
 * scrolls when the focused item is out of a comfortable band, and not at all
 * while the header holds focus; entering the header shows it whole.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvShowScreen(
    feed: Feed,
    episodes: List<Episode>,
    sort: EpisodeSort,
    refreshing: Boolean,
    hasNowPlaying: Boolean,
    focusRequester: FocusRequester,
    onRefresh: () -> Unit,
    onPlay: (Episode) -> Unit,
    onEpisodeMenu: (Episode) -> Unit,
    playingGuid: String? = null,
    subscribed: Boolean = true,
    onFollow: () -> Unit = {},
    onUnfollow: () -> Unit = {},
    onToggleSort: () -> Unit = {},
    /**
     * Room for the nav rail. The show page is laid out edge to edge so its
     * backdrop runs under the rail too — the strip beside the rail used to be
     * the shell's now-playing color — and only its content is inset.
     */
    leadingInset: Dp = 0.dp
) {
    val showColors = rememberTvColors(feed.art)
    val seaOn = LocalSea.current != null
    val hero = showColors.tones != null
    val pc = remember(showColors, seaOn) {
        if (seaOn || hero) {
            // The tide's ink already reads on its ground, and so does Material Glass's.
            showColors.copy(accent = showColors.chromeButton)
        } else {
            showColors.copy(
                content = Color.White,
                contentVariant = Color.White.copy(alpha = 0.7f),
                accent = showColors.chromeButton
            )
        }
    }
    val ordered = remember(episodes, sort) {
        when (sort) {
            EpisodeSort.NEWEST_FIRST -> episodes.sortedByDescending { it.pubDate }
            EpisodeSort.OLDEST_FIRST -> episodes.sortedBy { it.pubDate }
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val notes = remember(feed.description) { stripHtml(feed.description) }
    val updatedLine = remember(ordered) {
        buildString {
            append(tr("{0} EPISODES", ordered.size))
            val latest = ordered.maxOfOrNull { it.pubDate } ?: 0L
            if (latest > 0) append(tr(" · UPDATED {0}", formatDate(latest).uppercase()))
        }
    }
    var headerHasFocus by remember { mutableStateOf(false) }
    val scrollSpec = remember { TvHoldStillSpec { headerHasFocus } }

    TvCoverTones(pc) {
    Box(Modifier.fillMaxSize()) {
        TvCoverBackdrop(url = feed.art, colors = showColors)
        if (!seaOn && !hero) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        // Material Glass: the cover fills the top right and melts into the
        // page, as it does on the phone, and goes up with the list.
        if (hero) Artwork(
            url = feed.art,
            sizeDp = 430.dp,
            corner = 0.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .graphicsLayer {
                    val gone = if (listState.firstVisibleItemIndex > 0) size.height else listState.firstVisibleItemScrollOffset.toFloat()
                    translationY = -gone
                    alpha = 1f - 0.6f * (gone / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                }
                .meltsInto(left = 0.62f, foot = 0.46f)
        )

        CompositionLocalProvider(LocalBringIntoViewSpec provides scrollSpec) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = leadingInset + TvSpacing.overscanH,
                    end = TvSpacing.overscanH,
                    top = TvSpacing.overscanV,
                    bottom = bottomRoom(hasNowPlaying)
                ),
                verticalArrangement = Arrangement.spacedBy(tvRowGap()),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "header") {
                    Row(
                        Modifier
                            .then(if (hero) Modifier.padding(top = 18.dp, end = 250.dp).heightIn(min = 270.dp) else Modifier)
                            .padding(bottom = 22.dp)
                            .onFocusChanged {
                                val now = it.hasFocus
                                if (now && !headerHasFocus) scope.launch { listState.animateScrollToItem(0) }
                                headerHasFocus = now
                            }
                    ) {
                        if (!hero) {
                            Artwork(
                                url = feed.art,
                                sizeDp = 260.dp,
                                corner = 24.dp,
                                modifier = Modifier.seaCoverPool(feed.art, 24.dp)
                            )
                            Spacer(Modifier.width(34.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            // The show's maker over its name, as on the phone.
                            if (hero && feed.author.isNotBlank()) {
                                Text(feed.author, style = MaterialTheme.typography.titleSmall, color = pc.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(
                                text = feed.title,
                                style = MaterialTheme.typography.displaySmall,
                                color = pc.content,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!hero && feed.author.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(feed.author, style = MaterialTheme.typography.titleSmall, color = pc.accent)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(updatedLine, style = MaterialTheme.typography.labelMedium, color = pc.contentVariant)
                            if (notes.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                // Three lines; select them to read the rest (and
                                // again to fold it) — the TV's show info.
                                var notesOpen by remember(feed.url) { mutableStateOf(false) }
                                Text(
                                    text = notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = pc.contentVariant,
                                    maxLines = if (notesOpen) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .offset(x = (-8).dp)
                                        .tvLeftIsRail()
                                        .tvFocusable(
                                            shape = RoundedCornerShape(12.dp),
                                            accent = pc.accent,
                                            scale = 1.02f
                                        ) { notesOpen = !notesOpen }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.height(20.dp))
                            // Beside a 260dp cover there's about 478dp. Four labeled
                            // pills took ~470 before Refresh, which got 8dp: its
                            // label wrapped a letter per line into the tall
                            // sliver at the right, and that sliver's height was
                            // the gap above the episodes.
                            //
                            // Now the action you'd take is labeled (Play / Resume,
                            // and Follow while you aren't), and the rest are round
                            // icon buttons: Following is a check, sort and refresh
                            // are their icons. Play takes whatever width is left,
                            // so a long translation shortens its label instead of
                            // squeezing a neighbor, and no label can wrap.
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val next = ordered.firstOrNull { !it.effectivelyPlayed } ?: ordered.firstOrNull()
                                TvPillButton(
                                    label = if (next?.let { it.positionMs > 1_000 && !it.effectivelyPlayed } == true) tr("Resume") else tr("Play latest"),
                                    icon = Icons.Filled.PlayArrow,
                                    colors = pc,
                                    filled = true,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .tvLeftIsRail()
                                        .focusRequester(focusRequester),
                                    onClick = { next?.let(onPlay) }
                                )
                                if (subscribed) {
                                    TvIconButton(
                                        icon = Icons.Filled.Check,
                                        description = tr("Following"),
                                        colors = pc,
                                        tint = pc.accent,
                                        onClick = onUnfollow
                                    )
                                } else {
                                    TvPillButton(
                                        label = tr("Follow"),
                                        icon = Icons.Filled.Add,
                                        colors = pc,
                                        onClick = onFollow
                                    )
                                }
                                TvIconButton(
                                    icon = if (sort == EpisodeSort.NEWEST_FIRST) NewestFirstIcon else OldestFirstIcon,
                                    description = if (sort == EpisodeSort.NEWEST_FIRST) tr("Newest first") else tr("Oldest first"),
                                    colors = pc,
                                    onClick = onToggleSort
                                )
                                if (subscribed) {
                                    TvIconButton(
                                        icon = Icons.Filled.Refresh,
                                        description = tr("Refresh"),
                                        colors = pc,
                                        busy = refreshing,
                                        onClick = onRefresh
                                    )
                                }
                            }
                        }
                    }
                }
                itemsIndexed(ordered, key = { _, it -> it.guid }, contentType = { _, _ -> "episode" }) { index, episode ->
                    TvEpisodeRow(
                        episode = episode,
                        feed = feed,
                        colors = pc,
                        showArtwork = false,
                        first = index == 0,
                        last = index == ordered.lastIndex,
                        onClick = { onPlay(episode) },
                        onLongClick = { onEpisodeMenu(episode) },
                        isCurrent = episode.guid == playingGuid
                    )
                }
            }
        }
    }
    }
}

/**
 * The show page's own: scroll only when the focused item leaves a comfortable
 * band (10%–85% of the list), and not at all while [holding] (the header has
 * focus). Same scroll motion as everywhere else (TvScrollSpring); before, this
 * one set only the distance and scrolled with the default animation.
 */
@OptIn(ExperimentalFoundationApi::class)
private class TvHoldStillSpec(private val holding: () -> Boolean) : BringIntoViewSpec {
    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> = TvScrollSpring

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (holding()) return 0f
        val top = containerSize * 0.10f
        val bottom = containerSize * 0.85f
        return when {
            offset >= top && offset + size <= bottom -> 0f
            offset < top -> offset - top
            else -> offset + size - bottom
        }
    }
}

@Composable
fun TvSearchScreen(
    store: FeedStore,
    subscribed: List<Feed>,
    colors: ArtworkColors,
    hasNowPlaying: Boolean,
    focusRequester: FocusRequester,
    onSubscribed: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    // Kept: Back from a show finds the words still there, and what they found.
    val kept = LocalTvKept.current
    val search = kept.search
    val query = search.query
    val genre = search.genre
    val cameFrom = remember { kept.opened(TvKept.SEARCH) }
    var busy by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<String?>(null) }

    /*
     * A pasted URL is added, anything else is searched.
     *
     * Typing a feed URL on a remote is miserable, so this doesn't get its own
     * screen — but it does need to exist, because the TV has no other way to
     * add a show that the directory doesn't list. One field that recognizes a
     * URL costs nothing and covers it.
     */
    val looksLikeUrl = remember(query) {
        val q = query.trim()
        q.startsWith("http://", true) || q.startsWith("https://", true) ||
            q.startsWith("feed://", true) ||
            (q.contains('.') && !q.contains(' ') && q.length > 6)
    }

    val region by (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp)
        .settings.storeRegion.collectAsStateWithLifecycle()
    LaunchedEffect(genre.id, region) {
        val chart = "${genre.id}@$region"
        if (search.chartsFor == chart) return@LaunchedEffect
        busy = true
        search.charts = runCatching { ITunesDirectory.top(genre.id) }.getOrDefault(emptyList())
        search.chartsFor = if (search.charts.isEmpty()) "" else chart
        busy = false
    }

    LaunchedEffect(query, looksLikeUrl) {
        if (looksLikeUrl || query.trim().length < 2) {
            search.results = emptyList()
            search.resultsFor = ""
            return@LaunchedEffect
        }
        if (search.resultsFor == query) return@LaunchedEffect
        delay(450)
        busy = true
        search.results = runCatching { ITunesDirectory.search(query) }.getOrDefault(emptyList())
        search.resultsFor = query
        busy = false
    }

    val shown = if (!looksLikeUrl && query.trim().length >= 2) search.results else search.charts
    val home = remember(shown) { shown.indexOfFirst { it.feedUrl == cameFrom } }

    val list = kept.list(TvKept.SEARCH)
    val top = rememberTvTop { list.animateScrollToItem(0) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(
            start = TvSpacing.overscanH,
            end = TvSpacing.overscanH,
            top = TvSpacing.overscanV,
            bottom = bottomRoom(hasNowPlaying)
        ),
        verticalArrangement = Arrangement.spacedBy(tvRowGap()),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            TvHeading(tr("Search"), null, colors)

            /*
             * The field itself is the focus target.
             *
             * It was wrapped in a focusable Row, which swallowed focus before
             * the text field could ever receive it — so the D-pad landed on the
             * row, the field was never focused, and the system keyboard had no
             * reason to appear. A focusable container around a focusable child
             * is one focus stop too many on TV.
             *
             * With the field focused, Google TV raises its own IME, which is
             * what people expect: their remote's keyboard, with voice input,
             * rather than a key grid drawn in-app.
             */
            val fieldInteraction = remember { MutableInteractionSource() }
            val fieldFocused by fieldInteraction.collectIsFocusedAsState()
            val keyboard = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current

            LaunchedEffect(fieldFocused) {
                if (fieldFocused) keyboard?.show()
            }

            // It turns to the color everything does with the remote on it, and there's no line round it.
            val lift = tvLift(colors.accent).fill
            val rest = tvPlainCard(colors)
            val ground by animateColorAsState(if (fieldFocused) lift else rest, tween(180), label = "searchField")
            Row(
                top.first("field")
                    .fillMaxWidth(0.62f)
                    .then(
                        if (tvLiquid()) Modifier.pagePiece(ground)
                        else Modifier.clip(RoundedCornerShape(percent = 50)).background(ground)
                    )
                    // Some remotes (a phone's, say) are keyboards to a text field,
                    // which keeps the arrows for its cursor, and there was no way out.
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                            Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                            Key.DirectionLeft -> query.isEmpty() && focusManager.moveFocus(FocusDirection.Left)
                            else -> false
                        }
                    }
                    .padding(horizontal = 26.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    com.glasscast.app.ui.OwnGlyphs.SearchPodcasts,
                    contentDescription = null,
                    tint = if (fieldFocused) colors.accent else colors.contentVariant,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(16.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = tr("Shows, hosts, topics"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.contentVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { search.query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.content),
                        cursorBrush = SolidColor(colors.accent),
                        interactionSource = fieldInteraction,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        // The screen's own requester, attached here — chaining
                        // two focusRequester modifiers on one node is ambiguous
                        // about which wins.
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (home < 0) Modifier.focusRequester(focusRequester) else Modifier)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            if (looksLikeUrl) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvPillButton(
                        label = if (adding != null) "Adding…" else tr("Add this feed"),
                        icon = Icons.Filled.Add,
                        colors = colors,
                        filled = true,
                        busy = adding != null,
                        onClick = {
                            if (adding == null) {
                                adding = query.trim()
                                scope.launch {
                                    val reason = store.subscribe(query.trim())
                                    adding = null
                                    if (reason == null) onSubscribed(query.trim())
                                }
                            }
                        }
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            if (!looksLikeUrl && query.trim().length < 2) {
                Row(
                    // Scrolls: the last ones were squeezed to a couple of letters.
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PodcastGenres.take(7).forEachIndexed { i, g ->
                        TvPillButton(
                            label = g.label,
                            icon = null,
                            colors = colors,
                            filled = g.id == genre.id,
                            modifier = if (i == 0) Modifier.tvLeftIsRail() else Modifier,
                            onClick = { search.genre = g }
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        if (busy && shown.isEmpty()) {
            item {
                Text(
                    text = tr("Loading…"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.contentVariant
                )
            }
        }

        itemsIndexed(shown, key = { _, it -> it.feedUrl }) { index, result ->
            val already = subscribed.any { it.url.equals(result.feedUrl, true) }
            val rest = tvCard(colors, result.artworkUrl)
            Row(
                Modifier
                    .fillMaxWidth()
                    .tvLeftIsRail()
                    .then(if (index == home) Modifier.focusRequester(focusRequester) else Modifier)
                    .tvFocusableRow(
                        accent = colors.accent,
                        shape = tvRowShape(index == 0, index == shown.lastIndex),
                        rest = rest,
                        lift = tvLift(colors.accent, rest)
                    ) {
                        kept.open(TvKept.SEARCH, result.feedUrl)
                        onSubscribed(result.feedUrl)
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(url = result.artworkUrl, sizeDp = 82.dp, corner = 16.dp)
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = result.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = result.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.contentVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(16.dp))
                when {
                    adding == result.feedUrl -> com.glasscast.app.ui.Spinner(22.dp, colors.accent)
                    already -> Icon(
                        Icons.Filled.Check,
                        contentDescription = tr("In your library"),
                        tint = colors.accent,
                        modifier = Modifier.size(26.dp)
                    )
                    else -> Icon(
                        Icons.Filled.Add,
                        contentDescription = tr("Add"),
                        tint = colors.contentVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
    }
}

// ------------------------------------------------------------------ parts

@OptIn(ExperimentalFoundationApi::class)
/**
 * An episode as a card, like the phone's rows: a resting surface so each row
 * reads as an object, the date line, the title, and state — a progress bar
 * when started, a check when played, a waveform when it's what's playing.
 *
 * The waveform is static. The phone animates its equaliser, but on TV any
 * perpetual animation keeps the whole screen redrawing at 60fps.
 */
@Composable
fun TvEpisodeRow(
    episode: Episode,
    feed: Feed?,
    colors: ArtworkColors,
    showArtwork: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isCurrent: Boolean = false,
    /** Where it is in its list: a group's ends are round. */
    first: Boolean = false,
    last: Boolean = false,
    modifier: Modifier = Modifier
) {
    val played = episode.effectivelyPlayed
    val started = episode.positionMs > 1_000 && !played && episode.durationMs > 0
    val ring = colors.chromeButton
    // Looks like one you've played (2.1); the episode menu has Not heard before.
    val heard = episode.guid in com.glasscast.app.ui.LocalHeardBefore.current.heard
    val dateLine = remember(episode.pubDate, feed?.title, showArtwork) {
        buildString {
            append(formatDate(episode.pubDate).uppercase())
            if (showArtwork) feed?.title?.takeIf { it.isNotBlank() }?.let { append(" · ${it.uppercase()}") }
        }
    }

    val art = episode.art(feed)
    // In a list of several shows', each is in its show's color.
    val rest = tvCard(colors, art.takeIf { showArtwork }, isCurrent)
    Row(
        modifier
            .fillMaxWidth()
            .tvLeftIsRail()
            .tvFocusableRow(
                onLongClick = onLongClick,
                accent = ring,
                shape = tvRowShape(first, last, isCurrent),
                rest = rest,
                lift = if (showArtwork) tvLift(ring, rest) else tvLift(ring),
                onClick = onClick
            )
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showArtwork) {
            Artwork(url = art, sizeDp = 76.dp, corner = 16.dp)
            Spacer(Modifier.width(20.dp))
        }

        Column(Modifier.weight(1f)) {
            Text(
                text = dateLine,
                style = MaterialTheme.typography.labelMedium,
                color = colors.contentVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (played && !isCurrent) colors.contentVariant else colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (started || played || isCurrent || heard) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (heard) {
                        TvHeardBeforeTag(colors)
                        Spacer(Modifier.width(10.dp))
                    }
                    if (isCurrent) {
                        Icon(
                            Icons.Filled.GraphicEq,
                            contentDescription = tr("Now playing"),
                            tint = ring,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (started) {
                        Box(
                            Modifier
                                .width(120.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.content.copy(alpha = 0.16f))
                        ) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(
                                        (episode.positionMs.toFloat() / episode.durationMs).coerceIn(0f, 1f)
                                    )
                                    .background(ring)
                            )
                        }
                    } else if (played) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = tr("Played"),
                            tint = colors.contentVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tr("Played"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.contentVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(20.dp))
        Text(
            text = if (started) {
                tr("{0} left", formatCompact(episode.durationMs - episode.positionMs))
            } else {
                formatCompact(episode.durationMs)
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.contentVariant
        )

    }
}

@Composable
fun TvPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    @Composable
    fun Inside(labelColor: Color, inner: Modifier) {
        Row(inner.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (busy) {
                com.glasscast.app.ui.Spinner(18.dp, labelColor)
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = labelColor, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    TvGlass(
        accent = colors.chromeButton,
        modifier = modifier,
        filled = filled,
        // Pills come in rows of options: lit means chosen.
        focusLights = false,
        seed = glassSeed(label),
        onClick = onClick
    ) { ink -> Inside(ink, Modifier) }
}

/**
 * A round button the height of a [TvPillButton], for an action its icon names
 * well enough — the pills' focus vocabulary (grow and ring) on a circle.
 */
@Composable
fun TvIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    tint: Color = colors.content,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    var on by remember { mutableStateOf(false) }
    TvGlass(
        accent = colors.chromeButton,
        modifier = modifier.size(53.dp).onFocusChanged { on = it.hasFocus },
        seed = glassSeed(description),
        grow = 1.08f,
        onClick = onClick
    ) { ink ->
        // Lit, it's in the glass's ink: a tint is the color it's lit with, as often as not.
        val shown = if (on || tint == colors.content) ink else tint
        if (busy) {
            com.glasscast.app.ui.Spinner(20.dp, shown)
        } else {
            Icon(icon, contentDescription = description, tint = shown, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun TvEmpty(
    title: String,
    body: String,
    colors: ArtworkColors,
    focusRequester: FocusRequester? = null
) {
    Box(
        Modifier
            .fillMaxSize()
            .then(focusRequester?.let { Modifier.focusRequester(it).tvHoldsRemote() } ?: Modifier)
            .focusable(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = colors.content)
            Spacer(Modifier.height(10.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.contentVariant
            )
        }
    }
}
