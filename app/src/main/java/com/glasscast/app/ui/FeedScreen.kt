package com.glasscast.app.ui

import androidx.compose.material3.pulltorefresh.pullToRefresh
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.seaglass.drawSeaWash
import com.glasscast.app.ui.seaglass.clearGlass
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.glasscast.app.ui.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.itemsIndexed
import com.glasscast.app.data.Episode
import com.glasscast.app.data.EpisodeSort
import com.glasscast.app.data.Feed
import com.glasscast.app.data.FeedStore
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.glasscast.app.ui.seaglass.coverPool

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    feed: Feed,
    episodes: List<Episode>,
    sort: EpisodeSort,
    onToggleSort: () -> Unit = {},
    store: FeedStore,
    refreshing: Boolean,
    bottomInset: Dp,
    /** False when this is a preview of a show that isn't in the library yet. */
    subscribed: Boolean = true,
    subscribing: Boolean = false,
    hidePlayed: Boolean = false,
    onHidePlayedChange: (Boolean) -> Unit = {},
    onSubscribe: () -> Unit = {},
    /** Unsubscribes. The check asks first, in a menu of its own. Null leaves the check a plain mark. */
    onUnsubscribe: (() -> Unit)? = null,
    onBack: () -> Unit,
    onPlay: (Episode) -> Unit,
    /** An episode swiped left: downloads it, or cancels or removes its download. */
    onDownload: (Episode) -> Unit = {},
    onTogglePlayed: (Episode) -> Unit = {},
    playingGuid: String? = null,
    isPlaying: Boolean = false,
    downloads: Map<String, com.glasscast.app.data.DownloadEntry> = emptyMap(),
    /** Whether this show downloads new episodes on Wi-Fi; null hides the switch (a preview). */
    autoDownload: Boolean = false,
    onAutoDownloadChange: ((Boolean) -> Unit)? = null,
    /** Opens a show from the shelf of shows like this one (2.3). Null: no shelf. */
    onOpenShow: ((com.glasscast.app.data.DirectoryResult) -> Unit)? = null,
    /** The shelf's show being fetched to open, for its "Opening…". */
    openingUrl: String? = null,
    /** Shows marked Not interested in Discover: kept off the shelf too. */
    hidden: Set<String> = emptySet()
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val sorted = remember(episodes, sort) {
        when (sort) {
            EpisodeSort.NEWEST_FIRST -> episodes.sortedByDescending { it.pubDate }
            EpisodeSort.OLDEST_FIRST -> episodes.sortedBy { it.pubDate }
        }
    }

    // Only for shows you actually subscribe to — a preview has no played state
    // worth filtering, and hiding rows there would just look like a short feed.
    // "Downloaded" narrows the list to what's on the phone — for a flight, or
    // a commute underground. Not saved: it's a moment's filter, not a setting.
    var downloadedOnly by rememberSaveable { mutableStateOf(false) }
    // See all is a choice made each visit (2.3): back on the page, it opens on the latest again.
    var showAll by remember(feed.url) { mutableStateOf(false) }

    // Shows like this one (2.3): the chart of the show's own category, less
    // what's in the library, this show, and anything marked Not interested.
    var similar by remember(feed.url) { mutableStateOf<List<com.glasscast.app.data.DirectoryResult>>(emptyList()) }
    if (onOpenShow != null) {
        LaunchedEffect(feed.url) {
            val genre = feed.categories.firstNotNullOfOrNull { genreFor(it) } ?: return@LaunchedEffect
            val have = store.feeds.value.mapTo(HashSet()) { it.url.lowercase() }
            similar = runCatching { com.glasscast.app.data.ITunesDirectory.top(genre, 40) }.getOrDefault(emptyList())
                .filter {
                    it.feedUrl.lowercase() !in have && it.feedUrl !in hidden &&
                        !it.feedUrl.equals(feed.url, true) && !it.title.equals(feed.title, true)
                }
                .take(12)
        }
    }
    val ordered = remember(sorted, hidePlayed, subscribed, downloadedOnly, downloads) {
        (if (hidePlayed && subscribed) sorted.filterNot { it.effectivelyPlayed } else sorted)
            .let { list -> if (downloadedOnly) list.filter { downloads[it.guid]?.state == com.glasscast.app.data.DownloadState.DONE } else list }
    }

    val (coverColors, _) = rememberArtworkColors(feed.imageUrl)
    /*
     * Sea Glass: the show's page is paper (or the tide), not its blurred
     * cover. The cover's color stays, as glass: a wash of it at the top of
     * the page, a pool under the cover, and the accent in its ink. Every part
     * below reads these colors, so they're swapped here once.
     */
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val glassShow = com.glasscast.app.ui.liquid.LocalLiquid.current?.tones
    // Settings > Player's Full-Screen Cover goes for this page too: off, the cover is a card.
    val fullCover by (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp)
        .settings.fullCover.collectAsStateWithLifecycle()
    val glass = tokens?.let { com.glasscast.app.ui.seaglass.animatePigment(remember(coverColors, it.dark) { com.glasscast.app.ui.seaglass.seaPigment(coverColors.meshAccent, it.dark) }) }
    val seaWash = if (tokens != null && glass != null) com.glasscast.app.ui.seaglass.seaWash(coverColors, glass, tokens) else null
    val washColors = if (tokens != null && glass != null && seaWash != null) {
        coverColors.copy(
            background = seaWash.ground,
            wash = seaWash.ground,
            elevated = com.glasscast.app.ui.seaglass.quietFill(tokens),
            accent = if (tokens.dark) glass.edge else glass.ink,
            content = tokens.ink,
            contentVariant = tokens.muted,
            divider = tokens.hairline,
            // Paper with a little of the show's color in it.
            card = androidx.compose.ui.graphics.lerp(tokens.card, glass.body, if (tokens.dark) 0.16f else 0.18f)
        )
    } else if (glassShow != null) {
        // Material Glass: the page is the color the cover ends in, and what sits
        // on it is the cover's accent (coverTones).
        coverColors.copy(
            background = glassShow.surface,
            wash = glassShow.wash,
            elevated = glassShow.cardHigh,
            accent = glassShow.primary,
            content = glassShow.onSurface,
            contentVariant = glassShow.onSurfaceVariant,
            divider = glassShow.outline,
            card = glassShow.card
        )
    } else {
        coverColors
    }
    var showInfo by remember { mutableStateOf(false) }
    var coverBitmap by remember(feed.url) { mutableStateOf<android.graphics.Bitmap?>(null) }

    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 220f).coerceIn(0f, 1f)
        }
    }

    // The header and the episode list, shared by the two layouts below.
    @Composable
    fun ShowHeader(compact: Boolean) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.statusBarsPadding().height(60.dp))
                    Artwork(
                        url = feed.imageUrl,
                        sizeDp = if (compact) 220.dp else 268.dp,
                        corner = 22.dp,
                        onBitmap = { coverBitmap = it },
                        modifier = Modifier
                            .betweenPlayer(if (compact) 220.dp else 268.dp, 22.dp)
                            .then(if (tokens != null && glass != null) Modifier.coverPool(glass, 22f, tokens.dark) else Modifier)
                            // Where the tapped tile's cover lands (2.6).
                            .flightTarget(RoundedCornerShape(22.dp))
                    )
                    Spacer(Modifier.height(18.dp))

                    // Marquee rather than three wrapped lines: show titles
                    // run long, and a header that changes height between
                    // shows makes the whole page feel unstable.
                    Text(
                        text = feed.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = washColors.content,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 2000,
                                repeatDelayMillis = 2000
                            )
                    )
                    if (feed.author.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = feed.author,
                            style = MaterialTheme.typography.titleSmall,
                            color = washColors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = buildString {
                            append(tr("{0} EPISODES", sorted.size))
                            val latest = sorted.maxOfOrNull { it.pubDate } ?: 0L
                            if (latest > 0) append(tr(" · UPDATED {0}", formatDate(latest).uppercase()))
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = washColors.contentVariant
                    )
                }
    }

    // The actions under the header: the button group and the filters.
    @Composable
    fun ShowActions() {
        // Sea Glass: the clear glass here picks up the show's color.
        androidx.compose.runtime.CompositionLocalProvider(com.glasscast.app.ui.seaglass.LocalSeaTint provides glass) {

        /*
         * One connected group rather than three separate buttons —
         * The show's actions. Play takes the wide center slot and the
         * library/refresh actions the narrow ends, so the thing you came
         * here to do is also the biggest target.
         */
        val next = ordered.firstOrNull { !it.effectivelyPlayed } ?: ordered.firstOrNull()

        // The cover's own background color, checked against the page
        // the button sits on (see showPlayColors).
        val darkPage = com.glasscast.app.ui.theme.LocalIsDark.current
        val (playFill, playGlyph) = remember(washColors.accent, washColors.background, coverBitmap, darkPage) {
            showPlayColors(coverBitmap, washColors.accent, washColors.background, darkPage)
        }
        val quiet = washColors.content.copy(alpha = 0.12f)

        ButtonGroup(
            height = if (glassShow != null) 72.dp else 62.dp,
            modifier = Modifier
                .padding(horizontal = if (glassShow != null) 20.dp else 40.dp)
                .padding(bottom = 20.dp)
        ) {
            var askLeave by remember { mutableStateOf(false) }
            GroupButton(
                position = GroupPosition.Start,
                container = if (subscribed) washColors.accent.copy(alpha = if (askLeave) 0.34f else 0.22f) else quiet,
                content = if (subscribed) washColors.accent else washColors.content,
                icon = if (subscribed) Icons.Filled.Check else Icons.Filled.Add,
                description = if (subscribed) tr("In your library") else tr("Add to library"),
                iconSize = 24.dp,
                enabled = subscribed || !subscribing,
                overlay = {
                    // Out of the check itself, like every other menu.
                    GlassMenu(
                        expanded = askLeave,
                        onDismiss = { askLeave = false },
                        content = listOf(
                            MenuItem(tr("Unsubscribe"), Icons.Outlined.DeleteOutline, destructive = true) { onUnsubscribe?.invoke() },
                            MenuItem(tr("Cancel"), Icons.Filled.Close)
                        ).let { answers ->
                            val ask = MenuHeader(tr("Unsubscribe?"), feed.title, feed.imageUrl)
                            MenuContent(header = ask, groups = listOf(answers), glassHeader = ask, glass = listOf(answers))
                        }
                    )
                }
            ) {
                if (subscribed) askLeave = onUnsubscribe != null else if (!subscribing) onSubscribe()
            }
            GroupButton(
                position = GroupPosition.Middle,
                container = playFill,
                content = playGlyph,
                icon = Icons.Filled.PlayArrow,
                label = tr("Play"),
                weight = 2.1f,
                iconSize = 24.dp,
                enabled = next != null
            ) {
                next?.let(onPlay)
            }
            /*
             * The ⋯ (2.3): the order, the filters and downloading what's new,
             * which used to be a row of pills under the group. They're kept a
             * tap away instead of always on the page. Refreshing is pulling
             * the page down, and notifications are the bell behind the (i).
             */
            var showMenu by remember { mutableStateOf(false) }
            val anyDownloaded = downloads.values.any { it.feedUrl == feed.url && it.state == com.glasscast.app.data.DownloadState.DONE }
            GroupButton(
                position = GroupPosition.End,
                // The pair either side of Play in one color.
                container = if (glassShow == null && tokens == null) washColors.accent.copy(alpha = if (showMenu) 0.34f else 0.22f)
                else if (showMenu) washColors.content.copy(alpha = 0.2f) else quiet,
                content = washColors.content,
                icon = Icons.Filled.MoreHoriz,
                description = tr("More"),
                iconSize = 24.dp,
                // A preview has nothing to filter or refresh yet.
                enabled = subscribed,
                overlay = {
                    // The order, as a pair of buttons, the chosen one lit.
                    val order = listOf(
                        MenuItem(tr("Newest first"), NewestFirstIcon, checked = sort == EpisodeSort.NEWEST_FIRST, keepOpen = true) {
                            if (sort != EpisodeSort.NEWEST_FIRST) onToggleSort()
                        },
                        MenuItem(tr("Oldest first"), OldestFirstIcon, checked = sort == EpisodeSort.OLDEST_FIRST, keepOpen = true) {
                            if (sort != EpisodeSort.OLDEST_FIRST) onToggleSort()
                        }
                    )
                    val hide = MenuItem(tr("Hide played"), OwnGlyphs.HidePlayed, checked = hidePlayed, keepOpen = true) {
                        onHidePlayedChange(!hidePlayed)
                    }
                    val onlyHere = if (!anyDownloaded && !downloadedOnly) null
                    else MenuItem(tr("Downloaded only"), Icons.Filled.FilterList, checked = downloadedOnly, keepOpen = true) { downloadedOnly = !downloadedOnly }
                    val auto = if (onAutoDownloadChange == null) null
                    else MenuItem(tr("Download new episodes"), com.glasscast.app.ui.liquid.LiquidIcons.Downloads, checked = autoDownload, keepOpen = true) {
                        onAutoDownloadChange(!autoDownload)
                    }
                    GlassMenu(
                        expanded = showMenu,
                        onDismiss = { showMenu = false },
                        artUrl = feed.imageUrl,
                        content = MenuContent(
                            header = MenuHeader(feed.title, feed.author, feed.imageUrl),
                            quick = listOf(order),
                            groups = listOf(listOfNotNull(hide, onlyHere, auto)),
                            glass = listOf(order, listOfNotNull(hide, onlyHere), listOfNotNull(auto))
                        )
                    )
                }
            ) {
                showMenu = !showMenu
            }
        }

        // A filter that's on says so under the group, so a short list is
        // never a mystery; tapping it turns the filter off.
        if (subscribed && downloadedOnly) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                horizontalArrangement = if (glassShow != null) Arrangement.Start else Arrangement.Center
            ) {
                Pill(
                    label = tr("Downloaded only"),
                    active = true,
                    accent = washColors.accent,
                    onClick = { downloadedOnly = false }
                )
            }
        }
        }
    }

    // Newest first, the page opens on the latest few; See all brings the
    // rest (2.3). Oldest first is for going through a show from the start,
    // so that order shows everything.
    val cut = sort == EpisodeSort.NEWEST_FIRST && !showAll && ordered.size > LATEST_FIRST
    val listed = remember(ordered, cut) { if (cut) ordered.take(LATEST_FIRST) else ordered }

    fun LazyListScope.showEpisodes() {

        itemsIndexed(listed, key = { _, it -> it.guid }) { index, episode ->
            EpisodeSwipes(
                accent = washColors.accent,
                download = downloads[episode.guid],
                onDownload = { onDownload(episode) },
                played = episode.effectivelyPlayed,
                onTogglePlayed = { onTogglePlayed(episode) },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = rowGap()),
                enabled = subscribed
            ) {
                EpisodeRow(
                    episode = episode,
                    colors = washColors,
                    playing = episode.guid == playingGuid,
                    isPlaying = isPlaying,
                    download = downloads[episode.guid],
                    // A preview's episodes aren't in the library to act on.
                    menu = subscribed,
                    first = index == 0,
                    last = index == listed.lastIndex,
                    onClick = { onPlay(episode) }
                )
            }
        }
        if (cut) {
            item(key = "seeAll") {
                SeeAllEpisodes(count = ordered.size, colors = washColors) { showAll = true }
            }
        }
        if (similar.isNotEmpty() && onOpenShow != null) {
            item(key = "similar") {
                SimilarShows(
                    shows = similar,
                    colors = washColors,
                    openingUrl = openingUrl,
                    onOpen = onOpenShow
                )
            }
        }
    }

    // Landscape on a tablet: the header holds still on the left over a
    // backdrop fixed behind both panes; the episodes scroll on the right.
    // Portrait is as it always was — the header scrolls with the list.
    val config = LocalConfiguration.current
    val twoPane = config.screenWidthDp > config.screenHeightDp && config.screenHeightDp >= 480
    // Frosted Glass: the back and info buttons are real glass over the page
    // (rememberPageBackdrop).
    val pageGlass = com.glasscast.app.ui.liquid.rememberPageBackdrop(if (twoPane) washColors.wash else washColors.background)
    val pageHaze = rememberPageHaze()
    val glassDark = washColors.wash.luminance() < 0.5f

    // Pulling the page down refreshes the show, as Library and Latest do
    // (Jonathan). It was a choice in the ⋯.
    val pull = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val haptics = rememberHaptics()
    Box(
        Modifier
            .fillMaxSize()
            .pullToRefresh(
                isRefreshing = refreshing,
                state = pull,
                onRefresh = {
                    haptics.play(Haptic.Select)
                    scope.launch { store.refresh(feed) }
                }
            )
    ) {
        // The page's ground, for the blur at its top to look at with the rest.
        // It had the rows alone, over a color that was only nearly this one.
        Box(
            Modifier
                .matchParentSize()
                .hazeSource(pageHaze, zIndex = -1f)
                // Material Glass's wash is the header's, and scrolls off with it (below).
                // Left on the page it stayed behind the top third of the screen, and
                // it's a card's own lightness: every card up there went into it.
                .then(if (glassShow != null && !twoPane) Modifier.background(glassShow.surface) else Modifier.background(artworkGround(washColors)))
                .then(
                    if (tokens != null && seaWash != null) {
                        // The cover's colors, washed across the page: its glass
                        // color pooled behind the header, two more of its colors
                        // coming in from the sides, and the paper tinted under it all.
                        Modifier.drawBehind {
                            val center = if (twoPane) Offset(size.width * 0.21f, size.height * 0.4f) else Offset(size.width / 2f, 240.dp.toPx())
                            drawSeaWash(seaWash, tokens.dark, center, maxOf(size.width * 0.85f, 440.dp.toPx()))
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            if (twoPane && tokens == null) ArtworkBackdrop(url = feed.imageUrl, colors = washColors, modifier = Modifier.fillMaxSize())
        }

        if (twoPane) {
            Row(
                Modifier
                    .fillMaxSize()
                    .hazeSource(pageHaze)
                    .liquidBackdrop(pageGlass)
            ) {
                Box(
                    Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .padding(bottom = bottomInset)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Column {
                        ShowHeader(compact = true)
                        ShowActions()
                    }
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 72.dp, end = 12.dp, bottom = bottomInset + 24.dp),
                    modifier = Modifier.followTheme()
                        .weight(0.58f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                ) {
                    showEpisodes()
                }
            }
        } else {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = bottomInset + 24.dp),
            modifier = Modifier.followTheme()
                .fillMaxSize()
                .hazeSource(pageHaze)
                .liquidBackdrop(pageGlass)
        ) {
            item {
                /*
                 * Top-anchored, not bottom-anchored in a tall box.
                 *
                 * The old header reserved 580dp and pinned its content to the
                 * bottom of it, which put the cover at the vertical middle of
                 * the screen with dead space above — it read as a layout
                 * mistake. Sizing the header to its content and starting it
                 * just under the bar brings the cover, the title and the
                 * actions all into the first screenful.
                 */
                Column(
                    if (glassShow == null) Modifier else Modifier.background(
                        // The color the cover ends in, down past the title, and
                        // the page's own by the foot of the buttons.
                        Brush.verticalGradient(0f to glassShow.wash, 0.70f to glassShow.wash, 0.97f to glassShow.surface, 1f to glassShow.surface)
                    )
                ) {
                if (glassShow != null && fullCover) {
                    GlassShowHeader(
                        feed = feed,
                        count = sorted.size,
                        latest = sorted.maxOfOrNull { it.pubDate } ?: 0L,
                        tones = glassShow,
                        ground = washColors.wash,
                        scrolled = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f },
                        onBitmap = { coverBitmap = it }
                    )
                } else Box(Modifier.fillMaxWidth()) {
                    if (tokens == null) ArtworkBackdrop(
                        url = feed.imageUrl,
                        colors = washColors,
                        modifier = Modifier
                            .matchParentSize()
                    )

                    ShowHeader(compact = false)
                }

                ShowActions()
                }
            }
            showEpisodes()
        }
        }

        // The soft blur only once the header has scrolled away: over the
        // header itself it would just smear the artwork.
        val feedScrolled by remember {
            derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
        }
        TopGlassFade(
            hazeState = pageHaze,
            // Sea Glass: the paper as the cover's wash tints it up there.
            pageColor = if (seaWash != null) androidx.compose.ui.graphics.lerp(seaWash.ground, seaWash.main, 0.34f) else washColors.wash,
            active = feedScrolled,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .alpha(collapse)
        )

        // A long show's scrubber, at the right edge, clear of the back and
        // info buttons and of the mini player and tab bar (2.3).
        DateScrubber(
            state = listState,
            episodes = listed,
            colors = washColors,
            glass = glass,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .statusBarsPadding()
                .padding(top = 64.dp, bottom = bottomInset + 12.dp)
        )

        /*
         * A floating back button, not a bar.
         *
         * The bar used to fade the show's title in as the header's title
         * scrolled away — and because the bar had no opaque surface, both
         * titles were visible at once for most of that scroll, one sliding
         * under the other. The header already names the show; the button
         * only needs to get you back.
         */
        if (tokens != null) {
            // Sea Glass: pebbles of clear glass.
            com.glasscast.app.ui.seaglass.GlassButton(
                onClick = onBack,
                pigment = tokens.clearGlass(glass),
                dark = tokens.dark,
                seed = 51,
                modifier = Modifier
                    .aboveFlyingArtwork(LocalNavScope.current)
                    .statusBarsPadding()
                    .padding(start = 14.dp, top = 6.dp)
                    .size(44.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"), tint = tokens.ink, modifier = Modifier.size(22.dp))
            }
        } else if (glassShow == null) Box(
            // Material Glass has none: the phone's own back is all it takes, and
            // this was one more thing on the cover.
            Modifier
                .aboveFlyingArtwork(LocalNavScope.current)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 6.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = tr("Back"),
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        // Show info, the back button's twin on the right: the show's
        // description in a tray that grows out of it (2.3; the show's
        // Download new episodes setting is in the ⋯ now, not here too).
        val hasInfo = subscribed || feed.description.isNotBlank() || feed.categories.isNotEmpty()
        val infoFrom = rememberMenuAnchor()
        if (hasInfo && tokens != null) {
            com.glasscast.app.ui.seaglass.GlassButton(
                onClick = { showInfo = true },
                pigment = tokens.clearGlass(glass),
                dark = tokens.dark,
                seed = 52,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .aboveFlyingArtwork(LocalNavScope.current)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 6.dp)
                    .size(44.dp)
                    .menuAnchor(infoFrom)
            ) {
                Icon(Icons.Outlined.Info, contentDescription = tr("Info"), tint = tokens.ink, modifier = Modifier.size(22.dp))
            }
        } else if (hasInfo && pageGlass != null) {
            com.glasscast.app.ui.liquid.LiquidGlassButton(
                backdrop = pageGlass,
                icon = Icons.Outlined.Info,
                description = tr("Info"),
                dark = glassDark,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .aboveFlyingArtwork(LocalNavScope.current)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 6.dp)
                    .menuAnchor(infoFrom),
                onClick = { showInfo = true }
            )
        } else if (hasInfo) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .aboveFlyingArtwork(LocalNavScope.current)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 6.dp)
                    .size(44.dp)
                    .menuAnchor(infoFrom)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.34f))
                    .clickable { showInfo = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = tr("Info"),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        CookieRefreshIndicator(
            state = pull,
            refreshing = refreshing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        )
        ShowInfoPanel(
            expanded = showInfo,
            feed = feed,
            subscribed = subscribed,
            episodeCount = episodes.size,
            anchor = infoFrom,
            onDismiss = { showInfo = false }
        )
    }
}

/**
 * Show info, from the ⓘ on the show page (2.3): a tray like the ⋯'s, growing
 * out of the button and folding back into it, with the show at its head and
 * under it the episode count, the categories and the feed's description in
 * full (the header has room for a few lines of it at most). In the show's
 * colors when dynamic color is on, as the ⋯ is.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShowInfoPanel(
    expanded: Boolean,
    feed: Feed,
    subscribed: Boolean,
    episodeCount: Int,
    anchor: MenuAnchor,
    onDismiss: () -> Unit
) {
    // The show's new-episode notifications (2.5): a bell beside its name.
    // Turning one on with them all off turns them on, for this show.
    val context = androidx.compose.ui.platform.LocalContext.current
    val appSettings = (context.applicationContext as com.glasscast.app.GlassCastApp).settings
    val anyNotify by appSettings.newEpisodeNotifications.collectAsStateWithLifecycle()
    val quiet by appSettings.quietFeeds.collectAsStateWithLifecycle()
    val notifies = anyNotify && feed.url !in quiet
    val allow = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    val bell = MenuItem(tr("Notifications"), if (notifies) BellOnIcon else BellOffIcon, checked = notifies, keepOpen = true) {
        if (!notifies) {
            if (!anyNotify) appSettings.setNewEpisodeNotifications(true)
            if (android.os.Build.VERSION.SDK_INT >= 33 && !com.glasscast.app.background.NewEpisodeNotifier.canPost(context)) {
                allow.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        appSettings.setFeedNotifies(feed.url, !notifies)
    }
    GlassPanel(
        expanded = expanded,
        onDismiss = onDismiss,
        header = MenuHeader(feed.title, feed.author, feed.imageUrl, actions = if (subscribed) listOf(bell) else emptyList()),
        anchor = anchor
    ) { c ->
        val description = remember(feed.description) { stripHtml(feed.description) }
        Text(
            tr("{0} EPISODES", episodeCount),
            style = MaterialTheme.typography.labelMedium,
            color = c.muted
        )
        if (feed.categories.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                feed.categories.distinct().take(8).forEach { category ->
                    Text(
                        category,
                        style = MaterialTheme.typography.labelLarge,
                        color = c.ink,
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(c.tile)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        if (description.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(description, style = MaterialTheme.typography.bodyLarge, color = c.ink.copy(alpha = 0.88f))
        }
        Spacer(Modifier.height(6.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeRow(
    episode: Episode,
    colors: ArtworkColors,
    playing: Boolean,
    isPlaying: Boolean,
    download: com.glasscast.app.data.DownloadEntry? = null,
    menu: Boolean = true,
    /** Where it sits in the list: the ends of a group are round. */
    first: Boolean = false,
    last: Boolean = false,
    onClick: () -> Unit
) {
    val played = episode.effectivelyPlayed
    val summary = remember(episode.description) { stripHtml(episode.description) }
    // The ⋯ menu, opened from its button or by holding the row (2.3). Held,
    // the row swells and lifts and the menu grows out of it (holdForMenu).
    var menuOpen by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val row = rememberMenuAnchor()
    val hasMenu = menu && episodeMenuAvailable()

    /*
     * A card, and an opaque one. It has to be: the swipe reveal sits behind
     * it and must stay hidden until the card actually moves. The played fade
     * is applied to the contents only for the same reason — fading the card
     * itself would let the reveal show through every played row.
     */
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    // One group of flat cards in the cover's tones, its ends round and its
    // middles nearly square. The one playing stands out of it, round on every
    // corner and in the deeper tone. Sea Glass's are cards of paper.
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val (top, foot) = if (tokens != null) 20.dp to 20.dp else groupedCorners(playing, first, last)
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = foot, bottomStart = foot)
    Column(
        Modifier
            .fillMaxWidth()
            // Held, it lifts out of the group, cut to its own corners.
            .menuAnchor(row, maxOf(20.dp, top), maxOf(20.dp, foot))
            .clip(shape)
            .background(
                if (liquid != null && playing) liquid.tones.lit
                else colors.card.takeOrElse { colors.elevated }.let {
                    if (playing && tokens == null) livelier(it, colors.accent, com.glasscast.app.ui.theme.LocalIsDark.current) else it
                }
            )
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, RoundedCornerShape(20.dp)) else Modifier)
            .holdForMenu(row, onClick = onClick, onHold = if (hasMenu) ({
                held = true
                menuOpen = true
            }) else null)
            .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)
    ) {
    Column(Modifier.alpha(if (played && !playing) 0.55f else 1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (playing) {
                Equalizer(color = colors.accent, playing = isPlaying, size = 13.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = formatDate(episode.pubDate).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                // Sea Glass: dates in the show's ink.
                color = if (com.glasscast.app.ui.seaglass.LocalSea.current != null) colors.accent else colors.contentVariant
            )
            if (played) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = tr("Played"),
                    tint = colors.contentVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = episode.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (summary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = colors.contentVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val label = if (episode.positionMs > 1_000 && !played && episode.durationMs > 0) {
                tr("{0} left", formatCompact(episode.durationMs - episode.positionMs))
            } else {
                formatCompact(episode.durationMs)
            }
            if (label.isNotBlank()) LengthPill(label = label)
            HeardBeforeChip(episode)
            if (download != null) {
                Spacer(Modifier.width(8.dp))
                DownloadBadge(download)
            }

            if (episode.positionMs > 1_000 && !played && episode.durationMs > 0) {
                Spacer(Modifier.width(12.dp))
                LinearProgressIndicator(
                    progress = { episode.progress },
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp),
                    color = colors.accent,
                    trackColor = colors.content.copy(alpha = 0.12f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (hasMenu) {
                Spacer(Modifier.width(6.dp))
                EpisodeMoreButton(
                    episode = episode,
                    expanded = menuOpen,
                    onExpandedChange = {
                        if (it) held = false
                        menuOpen = it
                    },
                    tint = colors.contentVariant,
                    place = MenuPlace.SHOW,
                    size = 32.dp,
                    anchor = if (held) PressedAnchor else null
                )
            }
        }
    }
    }
}

/**
 * A show's header in Material Glass: the cover from edge to edge, melting
 * into its own color at the foot, with the show's name set large over the
 * place where it goes. The cover lags the page a little as it scrolls away.
 */
@Composable
private fun GlassShowHeader(
    feed: Feed,
    count: Int,
    latest: Long,
    tones: com.glasscast.app.ui.liquid.GlassTones,
    /** The page at its top, which the cover melts into. */
    ground: Color,
    scrolled: () -> Float,
    onBitmap: (android.graphics.Bitmap?) -> Unit
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.followTheme().fillMaxWidth()) {
        val side = maxWidth
        Artwork(
            url = feed.imageUrl,
            sizeDp = side,
            corner = 0.dp,
            onBitmap = onBitmap,
            modifier = Modifier
                .betweenPlayer(side, 0.dp)
                .graphicsLayer { translationY = scrolled() * 0.42f }
                // Where the tapped tile's cover lands (2.6). The melt is part
                // of what flies, so nothing changes when it lands.
                .flightTarget(RoundedCornerShape(0.dp))
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Black,
                            0.42f to Color.Black,
                            0.58f to Color.Black.copy(alpha = 0.86f),
                            0.72f to Color.Black.copy(alpha = 0.48f),
                            // Low enough by here for its maker's name to read over any cover.
                            0.82f to Color.Black.copy(alpha = 0.22f),
                            0.92f to Color.Black.copy(alpha = 0.07f),
                            1.00f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        )
        // The status bar's icons, legible over any cover. This and the name are
        // drawn over the cover while it flies in from its tile; under it, they
        // only turned up once it had landed.
        Box(
            Modifier
                .aboveFlyingArtwork(LocalNavScope.current)
                .fillMaxWidth()
                .height(96.dp)
                .background(Brush.verticalGradient(listOf(ground.copy(alpha = 0.46f), ground.copy(alpha = 0f))))
        )
        Column(
            Modifier
                .aboveFlyingArtwork(LocalNavScope.current)
                .fillMaxWidth()
                .padding(top = side * 0.80f)
                .padding(horizontal = 24.dp)
                .padding(bottom = 18.dp)
        ) {
            if (feed.author.isNotBlank()) {
                Text(
                    text = feed.author,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tones.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
            }
            val long = feed.title.length > 24
            Text(
                text = feed.title,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (long) 30.sp else 40.sp,
                    lineHeight = if (long) 34.sp else 44.sp,
                    letterSpacing = (-0.6).sp
                ),
                color = tones.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = buildString {
                    append(tr("{0} EPISODES", count))
                    if (latest > 0) append(tr(" · UPDATED {0}", formatDate(latest).uppercase()))
                },
                style = MaterialTheme.typography.labelMedium,
                color = tones.onSurfaceVariant
            )
        }
    }
}

/** How many episodes a show's page opens on, newest first, before See all. */
private const val LATEST_FIRST = 10

/** See all, under a show's latest episodes: how many there are, in the show's accent. */
@Composable
private fun SeeAllEpisodes(count: Int, colors: ArtworkColors, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .pressGive(press)
            .buttonGlass(colors.content.copy(alpha = 0.07f), RoundedCornerShape(20.dp), corner = 26.dp)
            .clickable(interactionSource = press, indication = null) {
                haptics.play(Haptic.Tap)
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = tr("See all {0} episodes", count),
            style = MaterialTheme.typography.titleSmall,
            color = colors.accent,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Shows like this one, under its episodes: a shelf of covers to close the
 * page on. Tapping one opens it
 * the way a search result does, without adding it.
 */
@Composable
private fun SimilarShows(
    shows: List<com.glasscast.app.data.DirectoryResult>,
    colors: ArtworkColors,
    openingUrl: String?,
    onOpen: (com.glasscast.app.data.DirectoryResult) -> Unit
) {
    val haptics = rememberHaptics()
    Column(Modifier.padding(top = 26.dp, bottom = 8.dp)) {
        Text(
            text = tr("You might also like"),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.content,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.followTheme(),
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(shows, key = { it.feedUrl }) { show ->
                val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Column(
                    Modifier
                        .width(132.dp)
                        .pressGive(press, 0.95f)
                        .clickable(interactionSource = press, indication = null) {
                            haptics.play(Haptic.Tap)
                            onOpen(show)
                        }
                ) {
                    Artwork(url = show.artworkUrl, sizeDp = 132.dp, corner = 16.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = show.title,
                        style = com.glasscast.app.ui.seaglass.rowTitleStyle(),
                        color = colors.content,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (openingUrl == show.feedUrl) tr("Opening…") else show.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.contentVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
