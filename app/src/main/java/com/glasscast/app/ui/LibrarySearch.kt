package com.glasscast.app.ui

import com.glasscast.app.data.art
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.DownloadEntry
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.ui.liquid.smooth
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Library's search, on the page itself.
 *
 * Finding something you already have and finding a new podcast are different
 * questions with the same verb: this one answers from the phone, at once and
 * offline, and the Search tab asks the directory. (One field for both made
 * the first wait on a network it never needed.)
 *
 * It used to be a sheet: the page went gray and out of focus, and a second
 * field came up over the keyboard with a line of instructions under it. Now
 * the field you tap is the field you type in. It goes up to the top of the
 * page (or grows out of the magnifying glass in the bar, once the field has
 * scrolled away), the glass turning into the way back; the title and the
 * buttons make room; and the library thins out to what matches, covers
 * gliding together as you type and episodes under them in the rows they have
 * everywhere, with their swipes and menus. The same in every look, each in
 * its own materials. Opening a show from here and coming back finds it as it
 * was left.
 */

private val FieldHeight = 54.dp
private val FieldTop = 4.dp
private val FieldSide = 14.dp

/** Whether Library is being searched, for what, and how far the page is into it. */
@Stable
internal class LibrarySearch(searching: Boolean, query: String) {
    var searching by mutableStateOf(searching)
        private set
    var query by mutableStateOf(query)

    /** 0, the library; 1, its search. Read while placing and drawing. */
    val open = Animatable(if (searching) 1f else 0f)

    /** The page, the field at rest on it, and the magnifying glass in its bar: the field comes from whichever is on screen, and goes back to it. */
    var page: LayoutCoordinates? = null
    var field: LayoutCoordinates? = null
    var glass: LayoutCoordinates? = null

    /** Where it came from, on the page. */
    var from by mutableStateOf(Rect.Zero)
        private set

    /** Set by a tap: the keyboard comes up then, and not on the way back from a show. */
    var wantsKeys = false

    /** How far up the library is at the moment ([underLibrarySearch]), and the field that's on it. */
    internal var lifted = 0f

    private fun home(inBar: Boolean): Rect? {
        val p = page?.takeIf { it.isAttached } ?: return null
        fun at(c: LayoutCoordinates?, up: Float = 0f) =
            c?.takeIf { it.isAttached }?.let { p.localBoundingBoxOf(it, clipBounds = false).translate(0f, up) }
        // Its place is where the library will have it back, not where it has taken it.
        return if (inBar) at(glass) ?: at(field, lifted) else at(field, lifted) ?: at(glass)
    }

    suspend fun start(inBar: Boolean) {
        if (searching) return
        from = home(inBar) ?: Rect.Zero
        searching = true
        wantsKeys = true
        open.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 420f, visibilityThreshold = Motion.FINE))
    }

    suspend fun stop(inBar: Boolean) {
        if (!searching) return
        // (The bar is put away while it's open. Failing both, back where it came from.)
        home(inBar)?.let { from = it }
        searching = false
        // What it was looking for goes on the way, once what it found has.
        open.animateTo(0f, spring(dampingRatio = 1f, stiffness = 460f, visibilityThreshold = Motion.FINE)) { if (value < 0.3f && query.isNotEmpty()) query = "" }
        query = ""
    }
}

@Composable
internal fun rememberLibrarySearch(): LibrarySearch = rememberSaveable(
    saver = listSaver(save = { listOf(it.searching, it.query) }, restore = { LibrarySearch(it[0] as Boolean, it[1] as String) })
) { LibrarySearch(searching = false, query = "") }

/** For the library itself: it goes up with the field, and fades, as the search opens. */
internal fun Modifier.underLibrarySearch(search: LibrarySearch): Modifier = graphicsLayer {
    val k = search.open.value
    // As far as the field goes, so the two move as one.
    search.lifted = (search.from.top - FieldTop.toPx()).coerceIn(0f, 150.dp.toPx()) * k
    if (k <= 0f) return@graphicsLayer
    alpha = 1f - smooth(0f, 0.55f, k)
    translationY = -search.lifted
}

/** For the bar's title and buttons, which make room for the field. */
internal fun Modifier.asideForLibrarySearch(search: LibrarySearch, toward: Dp): Modifier = graphicsLayer {
    val k = search.open.value
    alpha = 1f - smooth(0f, 0.42f, k)
    translationX = toward.toPx() * k
}

/** The field, on its way up from the page and back, over everything else on it. */
@Composable
internal fun LibrarySearchField(search: LibrarySearch, onStop: () -> Unit) {
    val shown by remember(search) { derivedStateOf { search.searching || search.open.value > 0f } }
    if (!shown) return
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val haptics = rememberHaptics()
    val typing = remember { MutableInteractionSource() }
    val focused by typing.collectIsFocusedAsState()
    LaunchedEffect(search.searching) {
        if (search.searching && search.wantsKeys) {
            search.wantsKeys = false
            focus.requestWhenReady()
        } else if (!search.searching) {
            focusManager.clearFocus()
        }
    }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .layout { measurable, constraints ->
                val k = search.open.value
                val to = Rect(
                    Offset(FieldSide.toPx(), (status + FieldTop).toPx()),
                    androidx.compose.ui.geometry.Size(constraints.maxWidth - FieldSide.toPx() * 2f, FieldHeight.toPx())
                )
                val from = search.from.takeIf { it.width > 1f } ?: to.translate(0f, 60.dp.toPx())
                fun m(a: Float, b: Float) = a + (b - a) * k
                val field = measurable.measure(
                    Constraints.fixed(
                        m(from.width, to.width).roundToInt().coerceAtLeast(1),
                        m(from.height, to.height).roundToInt().coerceAtLeast(1)
                    )
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    field.place(m(from.left, to.left).roundToInt(), m(from.top, to.top).roundToInt())
                }
            }
            .glassField(MaterialTheme.colorScheme.surfaceContainerHigh, FieldHeight / 2, typing = focused && search.searching),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The magnifying glass turns over into the way back.
        Box(
            Modifier
                .fillMaxHeight()
                .width(54.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = tr("Back")) {
                    haptics.play(Haptic.Tap)
                    onStop()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Search, contentDescription = null, tint = quiet,
                modifier = Modifier.size(21.dp).graphicsLayer {
                    val k = search.open.value
                    alpha = 1f - smooth(0.12f, 0.50f, k)
                    rotationZ = 70f * k
                }
            )
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"), tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(23.dp).graphicsLayer {
                    val k = search.open.value
                    alpha = smooth(0.38f, 0.85f, k)
                    rotationZ = -70f * (1f - k)
                }
            )
        }
        BasicTextField(
            value = search.query,
            onValueChange = { search.query = it },
            singleLine = true,
            enabled = search.searching,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            interactionSource = typing,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                // Out of the magnifying glass in the bar, there's no room for words at first.
                .graphicsLayer { alpha = if (search.from.width > 120.dp.toPx()) 1f else smooth(0.30f, 0.75f, search.open.value) }
                .focusRequester(focus),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (search.query.isEmpty()) Text(
                        text = tr("Search your library"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = quiet,
                        maxLines = 1
                    )
                    inner()
                }
            }
        )
        if (search.query.isNotEmpty()) {
            Box(
                Modifier
                    .padding(horizontal = 6.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.play(Haptic.Tap)
                        search.query = ""
                        focus.requestSafely()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, contentDescription = tr("Clear"), tint = quiet, modifier = Modifier.size(21.dp))
            }
        } else {
            Spacer(Modifier.width(18.dp))
        }
    }
}

// ------------------------------------------------------------ what it finds

private class LibraryFound(val words: List<String>, val shows: List<Feed>, val episodes: List<Episode>) {
    companion object {
        val Nothing = LibraryFound(emptyList(), emptyList(), emptyList())
    }
}

/**
 * Every word has to be there, in any order and any case: in a show's name, its
 * maker's or its folder's; or in an episode's title, with the rest allowed to
 * be its show's ("theo massie"). What starts with it comes first, then what
 * has it as a phrase, newest first.
 */
private fun findInLibrary(query: String, feeds: List<Feed>, episodes: Map<String, List<Episode>>): LibraryFound {
    val whole = query.trim()
    val words = whole.split(' ', '\n', '\t').filter { it.isNotBlank() }
    if (words.isEmpty()) return LibraryFound.Nothing
    fun rank(title: String) = when {
        title.startsWith(whole, ignoreCase = true) -> 0
        title.contains(whole, ignoreCase = true) -> 1
        else -> 2
    }
    val shows = feeds
        .filter { f -> words.all { w -> f.title.contains(w, true) || f.author.contains(w, true) || f.folder.contains(w, true) } }
        .sortedBy { rank(it.title) }
    // One letter of the alphabet is in nearly everything. One of Hangul or Kanji isn't.
    if (whole.length == 1 && whole[0].code < 0x250) return LibraryFound(words, shows, emptyList())
    val byUrl = feeds.associateBy { it.url }
    val found = ArrayList<Episode>()
    for ((url, list) in episodes) {
        val show = byUrl[url] ?: continue
        val left = words.filterNot { show.title.contains(it, true) }
        list.filterTo(found) { e ->
            words.any { e.title.contains(it, true) } && left.all { e.title.contains(it, true) }
        }
    }
    found.sortWith(compareBy<Episode> { rank(it.title) }.thenByDescending { it.pubDate })
    return LibraryFound(words, shows, found.take(60))
}

/** The words being looked for, so the rows can show where they are ([marked]). */
internal val LocalSearchWords = compositionLocalOf { emptyList<String>() }

/** A title, with the words being looked for picked out in the accent. */
@Composable
internal fun marked(title: String): AnnotatedString {
    val words = LocalSearchWords.current
    val accent = MaterialTheme.colorScheme.primary
    return remember(title, words, accent) {
        if (words.isEmpty()) AnnotatedString(title) else buildAnnotatedString {
            append(title)
            words.forEach { w ->
                var at = title.indexOf(w, ignoreCase = true)
                while (at >= 0) {
                    addStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold), at, at + w.length)
                    at = title.indexOf(w, at + w.length, ignoreCase = true)
                }
            }
        }
    }
}

/** Pulling the results down does nothing: the library under them is what a pull refreshes. */
private object NoPull : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f) Offset(0f, available.y) else Offset.Zero
}

/** What's found, in place of the library. Before a word is typed, the shows played last. */
@Composable
internal fun LibrarySearchResults(
    search: LibrarySearch,
    feeds: List<Feed>,
    episodeMap: Map<String, List<Episode>>,
    downloads: Map<String, DownloadEntry>,
    playingGuid: String?,
    isPlaying: Boolean,
    bottomInset: Dp,
    onOpenFeed: (Feed) -> Unit,
    onPlay: (Episode) -> Unit,
    onDownload: (Episode) -> Unit,
    onTogglePlayed: (Episode) -> Unit,
    /** The same words, in the whole directory. */
    onLookFurther: (String) -> Unit,
    /** Whether anything has gone up under the field. */
    onScrolled: (Boolean) -> Unit
) {
    val shown by remember(search) { derivedStateOf { search.searching || search.open.value > 0.02f } }
    if (!shown) return
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val found by produceState(LibraryFound.Nothing, search.query, feeds, episodeMap) {
        val query = search.query
        if (query.isBlank()) {
            value = LibraryFound.Nothing
            return@produceState
        }
        // A beat between letters: a big library is a lot of titles.
        delay(70)
        value = withContext(Dispatchers.Default) { findInLibrary(query, feeds, episodeMap) }
    }
    val lately = remember(feeds) {
        feeds.filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }.take(8)
    }
    val byUrl = remember(feeds) { feeds.associateBy { it.url } }
    val looking = found.words.isNotEmpty()
    val covers = if (looking) found.shows.take(12) else lately.ifEmpty { feeds.take(8) }
    val grid = rememberLazyGridState()
    val focusManager = LocalFocusManager.current
    LaunchedEffect(grid) {
        // Reading on, the keyboard goes.
        snapshotFlow { grid.isScrollInProgress }.collect { if (it) focusManager.clearFocus() }
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 0 }.collect(onScrolled)
    }
    LaunchedEffect(found) { if (grid.firstVisibleItemIndex > 0) grid.scrollToItem(0) }
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current != null

    CompositionLocalProvider(LocalSearchWords provides found.words) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 84.dp),
            state = grid,
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = status + FieldTop + FieldHeight + 16.dp, bottom = bottomInset + 24.dp
            ),
            modifier = Modifier.followTheme()
                .fillMaxSize()
                .imePadding()
                .graphicsLayer {
                    val k = search.open.value
                    alpha = smooth(0.30f, 0.95f, k)
                    translationY = (1f - k) * 44.dp.toPx()
                }
                .nestedScroll(NoPull)
        ) {
            if (covers.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "shows", contentType = "heading") {
                    SearchHeading(if (looking || lately.isEmpty()) tr("Shows") else tr("Recently Played"))
                }
                items(covers, key = { "show|" + it.url }, contentType = { "show" }) { feed ->
                    FoundShow(
                        feed,
                        Modifier.animateItem(fadeInSpec = tileFadeIn(), placementSpec = tilePlacement(), fadeOutSpec = tileFadeOut())
                    ) { onOpenFeed(feed) }
                }
            }
            if (found.episodes.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "episodes", contentType = "heading") {
                    SearchHeading(tr("Episodes"), Modifier.padding(top = if (covers.isEmpty()) 0.dp else 10.dp))
                }
                itemsIndexed(
                    found.episodes, key = { _, e -> "episode|" + e.guid }, contentType = { _, _ -> "episode" },
                    span = { _, _ -> GridItemSpan(maxLineSpan) }
                ) { index, episode ->
                    EpisodeSwipes(
                        accent = MaterialTheme.colorScheme.primary,
                        download = downloads[episode.guid],
                        onDownload = { onDownload(episode) },
                        played = episode.effectivelyPlayed,
                        onTogglePlayed = { onTogglePlayed(episode) },
                        modifier = Modifier
                            .animateItem(fadeInSpec = tileFadeIn(), placementSpec = tilePlacement(), fadeOutSpec = tileFadeOut())
                            .padding(vertical = if (liquid) 1.5.dp else 3.dp)
                    ) {
                        LatestRow(
                            episode = episode,
                            feed = byUrl[episode.feedUrl],
                            playing = episode.guid == playingGuid,
                            isPlaying = isPlaying,
                            download = downloads[episode.guid],
                            first = index == 0,
                            last = index == found.episodes.lastIndex,
                            onClick = { onPlay(episode) }
                        )
                    }
                }
            }
            if (looking) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "further", contentType = "further") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(top = if (covers.isEmpty() && found.episodes.isEmpty()) 34.dp else 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (covers.isEmpty() && found.episodes.isEmpty()) {
                            Text(
                                text = tr("Nothing in your library matches"),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                        }
                        Row(
                            Modifier
                                .height(46.dp)
                                .buttonGlass(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .clickable { onLookFurther(search.query.trim()) }
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ink = buttonInk(MaterialTheme.colorScheme.primary)
                            Icon(Icons.Filled.Search, contentDescription = null, tint = ink, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(9.dp))
                            Text(tr("Search all podcasts"), style = MaterialTheme.typography.titleSmall, color = ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.padding(start = 6.dp, top = 6.dp, bottom = 8.dp)
    )
}

/** A show found: its cover and a line of its name. */
@Composable
private fun FoundShow(feed: Feed, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressGive(press)
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .padding(horizontal = 5.dp)
            .padding(bottom = 12.dp)
    ) {
        Artwork(
            url = feed.art, sizeDp = 92.dp, fill = true,
            corner = if (com.glasscast.app.ui.liquid.LocalLiquid.current != null) 18.dp else 14.dp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = marked(feed.title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
