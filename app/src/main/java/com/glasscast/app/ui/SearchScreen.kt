package com.glasscast.app.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.DirectoryResult
import com.glasscast.app.data.Feed
import com.glasscast.app.data.FeedStore
import com.glasscast.app.data.ITunesDirectory
import com.glasscast.app.data.PodcastGenres
import com.glasscast.app.ui.scenery.hasPicture
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.async
import kotlinx.coroutines.delay

/**
 * Directory search, on its own tab. Debounced rather than fired per keystroke —
 * a search API call for every letter of a show name is rude to Apple and slow
 * on a phone connection.
 *
 * 2.3: episodes as well as shows, from every show Apple lists, whether it's
 * in the library or not. A name finds the shows named for it and, under
 * them, the episodes it's in. A row opens its show; its play button plays
 * it (adding the show, as playing from a show's page does).
 */
@Composable
fun SearchScreen(
    store: FeedStore,
    subscribed: List<Feed>,
    bottomInset: Dp,
    /** Opens the show without subscribing to it. */
    onPreviewFeed: (DirectoryResult) -> Unit,
    /** Plays an episode found by search, adding its show if it isn't in the library. */
    onPlayEpisode: (com.glasscast.app.data.EpisodeResult) -> Unit = {},
    /** The episode result being fetched to play ("feedUrl|guid"), for its spinner. */
    playingResult: String? = null,
    onAdd: (DirectoryResult) -> Unit,
    addingUrl: String?,
    /** Set when the pull gesture brought us here, so the keyboard is already up. */
    autoFocus: Boolean = false,
    onAutoFocusHandled: () -> Unit = {},
    /** Words to look for, handed on by Library's search; taken once. */
    words: String? = null,
    onWordsTaken: () -> Unit = {}
) {
    var query by remember { mutableStateOf(words.orEmpty()) }
    LaunchedEffect(words) {
        if (words != null) {
            query = words
            onWordsTaken()
        }
    }

    // Only the row you tapped carries the cover's flight key. Results can
    // include shows already in the library, and two elements with one key on
    // screen at once — a tile and a row during a tab slide — make covers fly
    // between them. Forgotten when the page is left, so there's no return
    // flight — coming back just fades (see SubscriptionsScreen).
    var tappedUrl by remember { mutableStateOf<String?>(null) }
    val openPreview: (DirectoryResult) -> Unit = {
        tappedUrl = it.feedUrl
        onPreviewFeed(it)
    }
    var results by remember { mutableStateOf<List<DirectoryResult>>(emptyList()) }
    var episodeResults by remember { mutableStateOf<List<com.glasscast.app.data.EpisodeResult>>(emptyList()) }
    var allShows by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var genre by remember { mutableStateOf(PodcastGenres.first()) }
    var charts by remember { mutableStateOf<List<DirectoryResult>>(emptyList()) }
    var loadingCharts by remember { mutableStateOf(true) }

    // Charts load per genre and are what fills the screen before anyone types —
    // an empty search page is a dead end, and most people arrive without a show
    // in mind.
    // And again when Discover's globe picks another country (2.6.5).
    val region by (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp)
        .settings.storeRegion.collectAsStateWithLifecycle()
    LaunchedEffect(genre.id, region) {
        loadingCharts = true
        charts = runCatching { ITunesDirectory.top(genre.id) }.getOrDefault(emptyList())
        loadingCharts = false
    }

    LaunchedEffect(query) {
        allShows = false
        if (query.trim().length < 2) {
            results = emptyList()
            episodeResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        // Looking from the first letter, though it waits for a pause to ask:
        // "Nothing found" used to show until it had. What an earlier word
        // found stays up while the next one is being typed.
        if (results.isEmpty() && episodeResults.isEmpty()) searching = true
        delay(400)
        searching = true
        // Shows and episodes at once: two requests in parallel, not one after the other.
        kotlinx.coroutines.coroutineScope {
            val shows = async { runCatching { ITunesDirectory.search(query) }.getOrDefault(emptyList()) }
            val episodes = async { runCatching { ITunesDirectory.searchEpisodes(query) }.getOrDefault(emptyList()) }
            results = shows.await()
            episodeResults = episodes.await()
        }
        searching = false
    }

    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current != null
    val list = rememberLazyListState()
    OnTabAgain(list)
    val focusManager = LocalFocusManager.current
    // Reading on, the keyboard goes; and what's newly found starts from its top.
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { if (it) focusManager.clearFocus() } }
    LaunchedEffect(genre.id, results, episodeResults) { if (list.firstVisibleItemIndex > 0) list.scrollToItem(0) }
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }

    /*
     * One list, whatever it's showing, running up behind the field. The title
     * goes up with it and the field stops at the top of the page. (The two
     * used to stand still over a list of their own, which was cut off in a
     * straight line under the field.)
     */
    Box(Modifier.fillMaxSize()) {
        val idle = query.trim().length < 2
        val pageHaze = rememberPageHaze()
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(bottom = bottomInset + 24.dp),
            modifier = Modifier.followTheme().fillMaxSize().hazeSource(pageHaze)
        ) {
            item(key = "title") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(status + PageTitleTop))
                    Text(
                        text = tr("Search"),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.graphicsLayer {
                            alpha = if (list.firstVisibleItemIndex > 0) 0f else 1f - (list.firstVisibleItemScrollOffset / 56.dp.toPx()).coerceIn(0f, 1f)
                        }
                    )
                    // The field's own place, over the list (SearchField, below).
                    Spacer(Modifier.height(14.dp + SearchFieldHeight + SearchFieldFoot))
                }
            }

            when {
                searching -> items(8) { index -> ResultRowSkeleton(index, first = index == 0, last = index == 7) }

                !idle && (results.isNotEmpty() || episodeResults.isNotEmpty()) -> {
                    if (results.isNotEmpty()) {
                        item(key = "showsLabel") { SectionLabel(tr("Shows")) }
                        // A few shows, then the episodes; See all for the rest.
                        val shown = if (allShows || episodeResults.isEmpty()) results else results.take(SHOWS_FIRST)
                        itemsIndexed(shown, key = { _, r -> r.feedUrl }) { index, result ->
                            ResultRow(
                                result, subscribed, addingUrl, openPreview, onAdd, tappedUrl = tappedUrl,
                                first = index == 0, last = index == shown.lastIndex
                            )
                        }
                        if (shown.size < results.size) {
                            item(key = "allShows") {
                                Text(
                                    text = tr("See all"),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (hasPicture()) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { allShows = true }
                                        .padding(horizontal = if (inGroups()) 26.dp else 20.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                    if (episodeResults.isNotEmpty()) {
                        item(key = "episodesLabel") {
                            if (results.isNotEmpty()) Spacer(Modifier.height(10.dp))
                            SectionLabel(tr("Episodes"))
                        }
                        itemsIndexed(episodeResults, key = { _, e -> "ep|" + e.feedUrl + "|" + e.guid }) { index, found ->
                            EpisodeResultRow(
                                found = found,
                                busy = playingResult == found.feedUrl + "|" + found.guid,
                                first = index == 0,
                                last = index == episodeResults.lastIndex,
                                onOpenShow = {
                                    openPreview(DirectoryResult(found.showTitle, "", found.feedUrl, found.artworkUrl, 0))
                                },
                                onPlay = { onPlayEpisode(found) }
                            )
                        }
                    }
                }

                !idle -> item { CenterNote(tr("Nothing found. A feed URL always works.")) }

                else -> {
                    item(key = "genres") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PodcastGenres.forEach { g ->
                                Pill(
                                    label = g.label,
                                    active = g.id == genre.id,
                                    onClick = { genre = g }
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        SectionLabel(if (genre.id == 0) tr("Top Shows") else tr("Top in {0}", genre.label))
                    }

                    if (loadingCharts) {
                        items(8) { index -> ResultRowSkeleton(index, first = index == 0, last = index == 7) }
                    } else if (charts.isEmpty()) {
                        item { CenterNote(tr("Charts didn't load. Search or paste a feed URL.")) }
                    } else {
                        itemsIndexed(charts, key = { _, r -> r.feedUrl }) { index, result ->
                            ResultRow(
                                result, subscribed, addingUrl, openPreview, onAdd, rank = index + 1, tappedUrl = tappedUrl,
                                first = index == 0, last = index == charts.lastIndex
                            )
                        }
                    }
                }
            }
        }

        TopGlassFade(
            hazeState = pageHaze,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )
        SearchField(
            value = query,
            onValueChange = { query = it },
            onClear = { query = "" },
            autoFocus = autoFocus,
            onAutoFocusHandled = onAutoFocusHandled,
            modifier = Modifier
                // Under the title until that's gone, then at the top of the page.
                .offset {
                    val top = (status + 4.dp).roundToPx()
                    val title = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "title" }
                    IntOffset(0, if (title == null) top else maxOf(top, title.offset + title.size - (SearchFieldHeight + SearchFieldFoot).roundToPx()))
                }
                .padding(horizontal = 20.dp)
        )
    }
}

private val SearchFieldHeight = 54.dp
private val SearchFieldFoot = 12.dp

private const val SHOWS_FIRST = 4

/** A heading like the other pages' shelves have. */
@Composable
private fun SectionLabel(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.headlineMedium,
    color = MaterialTheme.colorScheme.onBackground,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
)

/**
 * A result's own card: one of a group, a hair apart, in its cover's color, as
 * Latest's rows are. In Sea Glass a result is a plain line of the page (null),
 * and gets a card when there's a picture behind it ([lineCard]).
 */
@Composable
private fun resultCard(artworkUrl: String, first: Boolean, last: Boolean): Modifier? {
    if (!inGroups()) {
        return lineCard(artworkUrl)?.let { Modifier.padding(horizontal = 12.dp, vertical = 3.dp).fillMaxWidth().then(it) }
    }
    val (colors, _) = rememberArtworkColors(artworkUrl)
    val wash by animateColorAsState(rowColor(colors), androidx.compose.animation.core.tween(400), label = "resultWash")
    return Modifier
        .padding(horizontal = 12.dp, vertical = 1.5.dp)
        .fillMaxWidth()
        .then(groupedRow(wash, playing = false, first = first, last = last) ?: Modifier)
}

/**
 * An episode found by search: its cover, the date and its show over the
 * title, its length, and a play button. The row opens the show.
 */
@Composable
private fun EpisodeResultRow(
    found: com.glasscast.app.data.EpisodeResult,
    busy: Boolean,
    first: Boolean,
    last: Boolean,
    onOpenShow: () -> Unit,
    onPlay: () -> Unit
) {
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
    val haptics = rememberHaptics()
    val press = remember { MutableInteractionSource() }
    val card = resultCard(found.artworkUrl, first, last)
    Row(
        (if (card != null) card.clickable(onClick = onOpenShow).padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 11.dp)
        else Modifier
            .fillMaxWidth()
            .pressGive(press)
            .clickable(interactionSource = press, indication = null, onClick = onOpenShow)
            .padding(start = 20.dp, end = 12.dp, top = 9.dp, bottom = 9.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(url = found.artworkUrl, sizeDp = 58.dp, corner = 14.dp)
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = buildString {
                    if (found.pubDate > 0) append(formatDate(found.pubDate).uppercase())
                    if (found.showTitle.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(found.showTitle.uppercase())
                    }
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = found.title,
                style = com.glasscast.app.ui.seaglass.rowTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (found.durationMs > 0) {
                Spacer(Modifier.height(6.dp))
                LengthPill(label = formatCompact(found.durationMs))
            }
        }
        Spacer(Modifier.size(8.dp))
        Box(
            Modifier
                .size(42.dp)
                .buttonGlass(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape)
                .clickable(enabled = !busy) {
                    haptics.play(Haptic.Resume)
                    onPlay()
                },
            contentAlignment = Alignment.Center
        ) {
            val ink = buttonInk(MaterialTheme.colorScheme.primary)
            if (busy) {
                Spinner(18.dp, ink)
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = tr("Play"), tint = ink, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun ResultRow(
    result: DirectoryResult,
    subscribed: List<Feed>,
    addingUrl: String?,
    onPreviewFeed: (DirectoryResult) -> Unit,
    onAdd: (DirectoryResult) -> Unit,
    rank: Int = 0,
    tappedUrl: String? = null,
    first: Boolean = false,
    last: Boolean = false
) {
    val already = subscribed.any { it.url.equals(result.feedUrl, true) }
    DirectoryRow(
        sharedKey = if (tappedUrl == result.feedUrl) coverKey(result.feedUrl) else null,
        result = result,
        subscribed = already,
        busy = addingUrl == result.feedUrl,
        rank = rank,
        first = first,
        last = last,
        // Tapping the row browses; only the Add pill commits.
        onClick = { onPreviewFeed(result) },
        onAdd = { onAdd(result) }
    )
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    autoFocus: Boolean,
    onAutoFocusHandled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focused = remember { MutableInteractionSource() }
    val isFocused by focused.collectIsFocusedAsState()
    val requester = remember { FocusRequester() }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            requester.requestWhenReady()
            // One-shot: coming back to this tab by tapping shouldn't raise the
            // keyboard again.
            onAutoFocusHandled()
        }
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        interactionSource = focused,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(requester),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(SearchFieldHeight)
                    .glassField(MaterialTheme.colorScheme.surfaceContainerHigh, 27.dp, typing = isFocused)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    OwnGlyphs.SearchPodcasts,
                    contentDescription = null,
                    tint = if (isFocused) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(23.dp)
                )
                Spacer(Modifier.size(14.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = tr("Shows, hosts, topics"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClear),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = tr("Clear"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun CenterNote(text: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun DirectoryRow(
    sharedKey: String? = null,
    result: DirectoryResult,
    subscribed: Boolean,
    busy: Boolean,
    rank: Int,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    onAdd: () -> Unit
) {
    val card = resultCard(result.artworkUrl, first, last)
    Row(
        (if (card != null) card.clickable(onClick = onClick).padding(start = if (rank > 0) 10.dp else 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
        else Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
        val grouped = inGroups()
        if (rank > 0 && grouped) {
            ChartPlace(rank)
            Spacer(Modifier.width(8.dp))
        } else if (rank > 0) {
            Text(
                text = rank.toString(),
                // Sea Glass: the chart position in the serif, as a magazine sets it.
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(30.dp)
            )
        }
        Artwork(
            url = result.artworkUrl,
            sizeDp = if (grouped) 56.dp else 58.dp,
            corner = 14.dp
        )
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = result.title,
                style = com.glasscast.app.ui.seaglass.rowTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (result.episodeCount > 0) {
                    tr("{0} · {1} episodes", result.author, result.episodeCount)
                } else {
                    result.author
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.size(10.dp))
        when {
            grouped -> AddButton(subscribed, busy, onAdd)
            busy -> Spinner(18.dp, MaterialTheme.colorScheme.primary)
            subscribed -> Icon(
                Icons.Filled.Check,
                contentDescription = tr("Subscribed"),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            else -> Pill(label = tr("Add"), active = true, onClick = onAdd)
        }
    }
}

/** A place in the chart, the first three on the seven-sided cookie. */
@Composable
private fun ChartPlace(rank: Int) {
    val medal = rank <= 3
    val fill = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(28.dp)
            .then(
                if (!medal) Modifier else Modifier.drawWithCache {
                    val path = androidx.compose.ui.graphics.Path()
                    cookie7Path(path, size.width / 2f, size.height / 2f, size.minDimension / 2f)
                    onDrawBehind { drawPath(path, fill) }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleSmall,
            color = if (medal) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** A round + that turns to a check once the show is in the library. */
@Composable
private fun AddButton(subscribed: Boolean, busy: Boolean, onAdd: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier
            .size(42.dp)
            .buttonGlass(MaterialTheme.colorScheme.onSurface.copy(alpha = if (subscribed) 0f else 0.10f), CircleShape, kind = if (subscribed) ButtonGlass.Clear else ButtonGlass.Pale)
            .clickable(enabled = !busy && !subscribed) {
                haptics.play(Haptic.ToggleOn)
                onAdd()
            },
        contentAlignment = Alignment.Center
    ) {
        if (busy) Spinner(18.dp, MaterialTheme.colorScheme.primary)
        else androidx.compose.animation.Crossfade(subscribed, label = "added") { had ->
            Icon(
                if (had) Icons.Filled.Check else Icons.Filled.Add,
                contentDescription = if (had) tr("Subscribed") else tr("Add"),
                tint = if (had) MaterialTheme.colorScheme.primary else buttonInk(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
