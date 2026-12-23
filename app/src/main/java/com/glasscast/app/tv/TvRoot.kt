package com.glasscast.app.tv

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.focusProperties
import com.glasscast.app.ui.liquid.meltGlass
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.liquid.pagePiece
import com.glasscast.app.ui.scenery.KeepStill
import com.glasscast.app.ui.scenery.LocalScenery
import com.glasscast.app.ui.scenery.SceneryState
import com.glasscast.app.ui.scenery.StillScenery
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.glasscast.app.data.Episode
import com.glasscast.app.ui.tr
import com.glasscast.app.data.EpisodeSort
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.glasscast.app.ui.CookieShape
import com.glasscast.app.ui.cookiePath
import com.glasscast.app.ui.chromeBar
import com.glasscast.app.ui.chromeButton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.Feed
import com.glasscast.app.data.FeedStore
import com.glasscast.app.data.Settings
import com.glasscast.app.player.PlayerConnection
import com.glasscast.app.ui.Artwork
import com.glasscast.app.ui.artworkGround
import com.glasscast.app.ui.requestWhenReady
import com.glasscast.app.ui.rememberArtworkColors
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

internal enum class TvTab(
    val label: String,
    val icon: ImageVector,
    /** What [TvKept] keeps its page under. */
    val keptAs: String? = null
) {
    /**
     * Not a tab in the routing sense — selecting it opens the player. It lives
     * in the rail because on a TV the mini bar was the wrong idea: a strip
     * along the bottom is a thumb affordance, and reaching it by D-pad meant
     * traveling past everything else on the page. One rail stop, always in the
     * same place, is the whole interaction.
     */
    PLAYING(tr("Playing"), Icons.Filled.PlayArrow),
    LIBRARY(tr("Library"), com.glasscast.app.ui.liquid.LiquidIcons.Library, TvKept.LIBRARY),
    LATEST(tr("Latest"), com.glasscast.app.ui.liquid.LiquidIcons.Latest, TvKept.LATEST),
    DISCOVER(tr("Discover"), com.glasscast.app.ui.liquid.LiquidIcons.Discover, TvKept.DISCOVER),
    SEARCH(tr("Search"), com.glasscast.app.ui.liquid.LiquidIcons.Search, TvKept.SEARCH),
    SETTINGS(tr("Settings"), com.glasscast.app.ui.liquid.LiquidIcons.Settings, TvKept.SETTINGS)
}

/**
 * The TV shell: a nav rail on the left, content to the right, a now-playing bar
 * along the bottom, and the full player over everything.
 *
 * A rail rather than the phone's bottom bar. A remote moves in four directions,
 * and the horizontal axis is the cheap one — pressing left from anywhere in the
 * content lands on navigation, which is one press from anywhere on the screen.
 * A bottom bar would need a long run of Down presses through whatever list
 * happens to be open.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun TvRoot(
    feedStore: FeedStore,
    settings: Settings,
    player: PlayerConnection
) {
    val feeds by feedStore.feeds.collectAsStateWithLifecycle()
    val episodeMap by feedStore.episodes.collectAsStateWithLifecycle()
    val refreshing by feedStore.refreshing.collectAsStateWithLifecycle()
    val sort by settings.sort.collectAsStateWithLifecycle()
    val showSort by settings.showSort.collectAsStateWithLifecycle()

    val nowPlaying by player.currentEpisode.collectAsStateWithLifecycle()
    val nowPlayingFeed by player.currentFeed.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    // Position is NOT collected here. It ticks every 0.4s while playing; read
    // at the shell it rebuilt the whole TV interface at that rhythm — on the
    // Streamer's chip, a steady stutter under every focus move. Only the
    // player reads it, inside TvWithPosition.
    val durationMs by player.durationMs.collectAsStateWithLifecycle()
    val upNext by player.upNext.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    val skipSeconds by settings.skipSeconds.collectAsStateWithLifecycle()
    val discoverHidden by settings.discoverHidden.collectAsStateWithLifecycle()
    val episodeOrder by settings.episodeOrder.collectAsStateWithLifecycle()
    val skipSilence by settings.skipSilence.collectAsStateWithLifecycle()
    val voiceBoost by settings.voiceBoost.collectAsStateWithLifecycle()
    val skipAds by settings.skipAds.collectAsStateWithLifecycle()
    val skipIntros by settings.skipIntros.collectAsStateWithLifecycle()
    fun orderFor(url: String) = episodeOrder[url] ?: sort
    fun flipOrder(url: String): EpisodeSort {
        val next = if (orderFor(url) == EpisodeSort.NEWEST_FIRST) EpisodeSort.OLDEST_FIRST else EpisodeSort.NEWEST_FIRST
        settings.setEpisodeOrder(url, next)
        return next
    }

    // A show opened from Discover or Search is previewed, not followed:
    // Follow on its page adds it. (Opening one used to subscribe on the spot.)
    var previewUrl by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<com.glasscast.app.data.FeedFetch?>(null) }
    var menuFor by remember { mutableStateOf<Episode?>(null) }
    var showMenu by remember { mutableStateOf<TvShowMenuRequest?>(null) }
    var confirmUnfollow by remember { mutableStateOf<Feed?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    val toast = remember { TvToastState() }
    // Skip ads says so when it skips, as the phone does.
    val adLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(adLifecycle) {
        adLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            com.glasscast.app.player.AdSkipper.skipped.collect { skip ->
                val ep = feedStore.episodeByGuid(skip.guid)
                val art = ep?.let { it.imageUrl.ifBlank { feedStore.feedFor(it)?.imageUrl.orEmpty() } }.orEmpty()
                toast.show(
                    when (skip.kind) {
                        com.glasscast.app.player.AdSkipper.Kind.AD -> tr("Ad skipped")
                        com.glasscast.app.player.AdSkipper.Kind.INTRO -> tr("Intro skipped")
                        com.glasscast.app.player.AdSkipper.Kind.OUTRO -> tr("Outro skipped")
                    },
                    art
                )
            }
        }
    }
    // Sort is an icon on the show page now, so a flip says which way it went.
    fun toggleSort(url: String) {
        toast.show(if (flipOrder(url) == EpisodeSort.NEWEST_FIRST) tr("Newest first") else tr("Oldest first"))
    }
    // Kept as a State and read only inside the rail bubble's draw lambda — so
    // its ring advances without the shell ever recomposing.
    val positionState = player.positionMs.collectAsStateWithLifecycle()

    var tab by remember { mutableStateOf(TvTab.LIBRARY) }
    var selectedFeedUrl by remember { mutableStateOf<String?>(null) }
    // A Library folder (2.1), made on the phone and synced here.
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var playerOpen by remember { mutableStateOf(false) }
    var railFocused by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val contentFocus = remember { FocusRequester() }
    // The rail's stop for the page that's up.
    val railFocus = remember { FocusRequester() }
    // Holds the remote for a moment while one page goes and the next is laid
    // out, or a menu closes. When what had focus is gone, Android gives it to
    // the first thing on the screen, which was the rail: it flashed open on
    // every show, and a second press of OK opened the player.
    val between = remember { FocusRequester() }
    var betweenPages by remember { mutableStateOf(false) }
    // Where the remote was on the page, and how each page was left (TvKeep.kt).
    val keeper = remember { TvFocusKeeper() }
    val kept = remember { TvKept() }
    var pageFocused by remember { mutableStateOf(false) }
    // Counts picks in the rail: each opens its page afresh, the one that's up too.
    var picked by remember { mutableIntStateOf(0) }
    /** What an arrow up or down finds in the rail from the page, or the other way: nothing. Focus nobody had goes to [between]. */
    fun strayFocus(): FocusRequester =
        if (railFocused || pageFocused) FocusRequester.Cancel else {
            betweenPages = true
            between
        }

    val selectedFeed = feeds.firstOrNull { it.url == selectedFeedUrl }
    val bookmarkStore = (androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.glasscast.app.GlassCastApp).bookmarks
    val allBookmarks by bookmarkStore.all.collectAsStateWithLifecycle()
    // The library's top row. What's playing is left out: the rail has it.
    val playingGuid = nowPlaying?.guid
    val heardHistory by (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp)
        .history.entries.collectAsStateWithLifecycle()
    val continueListening = remember(episodeMap, feeds, playingGuid, heardHistory) {
        val heard = heardHistory.associate { it.guid to it.at }
        feedStore.inProgress(13, heard).filter { it.guid != playingGuid }.take(12)
    }

    // 2.1, as on the phone: the counts on covers, and Heard before.
    val unplayedCounts by settings.unplayedCounts.collectAsStateWithLifecycle()
    val unplayedByShow = remember(feeds, episodeMap, unplayedCounts) {
        if (!unplayedCounts) emptyMap()
        else feeds.associate { it.url to com.glasscast.app.ui.unplayedCount(it, episodeMap[it.url].orEmpty()) }
    }
    val tvApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp
    val history by tvApp.history.entries.collectAsStateWithLifecycle()
    val notHeardBefore by settings.notHeardBefore.collectAsStateWithLifecycle()
    val heardBefore by androidx.compose.runtime.produceState(emptyMap<String, Long>(), episodeMap, history, notHeardBefore) {
        delay(400)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { com.glasscast.app.data.HeardBefore.find(episodeMap, history, notHeardBefore) }.getOrDefault(emptyMap())
        }
    }
    val folderCovers by tvApp.folderArt.covers.collectAsStateWithLifecycle()
    val heardTags = remember(heardBefore) { com.glasscast.app.ui.HeardBeforeTags(heardBefore) { menuFor = it } }

    // A folder emptied by a sync (or the phone ungrouping it) closes.
    LaunchedEffect(selectedFolder, feeds) {
        val name = selectedFolder ?: return@LaunchedEffect
        if (feedStore.feeds.value.none { it.folder == name }) selectedFolder = null
    }
    fun openShow(url: String) {
        val known = feeds.firstOrNull { it.url.equals(url, ignoreCase = true) }
        if (known != null) {
            tab = TvTab.LIBRARY
            selectedFeedUrl = known.url
            previewUrl = null
        } else {
            previewUrl = url
        }
    }
    LaunchedEffect(previewUrl) {
        preview = null
        val url = previewUrl ?: return@LaunchedEffect
        val fetched = runCatching { feedStore.preview(url) }.getOrNull()
        if (fetched == null) {
            toast.show(tr("Couldn't open that show"))
            previewUrl = null
        } else {
            preview = fetched
        }
    }

    // The whole shell takes its color from whatever is playing, exactly as the
    // phone's show page does. On a large panel this matters more, not less.
    val art = nowPlaying?.imageUrl?.ifBlank { nowPlayingFeed?.imageUrl.orEmpty() }.orEmpty()
    val cover = rememberTvColors(art)
    // A picture behind the pages, if one's been picked (TvBackground.kt).
    val wish = rememberTvWish(settings)
    val weatherColoring by settings.weatherColoring.collectAsStateWithLifecycle()
    val colors = tvColorsOver(cover, wish, weatherColoring)
    val scenery = remember { SceneryState() }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    KeepStill(scenery, wish, screen)
    // What a picture that's drawn on the page's own ground has behind it, for the glass over it.
    androidx.compose.runtime.SideEffect { scenery.bare = colors.background }
    val seaTokens = com.glasscast.app.ui.seaglass.LocalSea.current

    val railWidth by animateDpAsState(
        targetValue = if (railFocused) TvSpacing.railExpanded else TvSpacing.railCollapsed,
        animationSpec = spring(),
        label = "railWidth"
    )

    // Updates: a quiet check at launch (at most twice a day); a dot on the
    // Settings stop when one is waiting.
    val updater = (androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.glasscast.app.GlassCastApp).updates
    val updateWaiting by updater.banner.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { updater.checkIfDue() }

    // Focus has to start somewhere. Without this the first D-pad press goes
    // nowhere and the screen looks frozen.
    LaunchedEffect(Unit) {
        betweenPages = true
        between.requestWhenReady()
    }

    // Claimed by the new screen a frame after the tab changes, rather than by
    // the rail during its own click — see requestWhenReady.
    // Focus goes to the page whenever what's on it changes — including a show
    // opened from Discover or Search, which is a preview, not a Library pick.
    // That case was missing: the clicked card vanished, nothing took focus,
    // and Android gave it to the only thing left on screen, the rail. Closing
    // the player drops focus the same way, so it's caught here too.
    LaunchedEffect(picked, tab, selectedFeedUrl, selectedFolder, previewUrl, preview != null, playerOpen) {
        // The player closing leaves the same page there, and the remote goes back
        // to the episode it was opened from. A show page is a lot to lay out
        // on the Streamer: it's given time.
        if (!playerOpen && !keeper.back() && !contentFocus.requestWhenReady(attempts = 24)) railFocus.requestWhenReady()
    }
    // A menu closing puts it back on what the menu was held open from. (The
    // Discover menu looks after its own: its card may have left.)
    val menuOver = menuFor != null || confirmUnfollow != null || signingIn
    val menuUp = menuOver || showMenu != null
    LaunchedEffect(menuOver) {
        if (!menuOver && !playerOpen && !keeper.back()) contentFocus.requestWhenReady(attempts = 24)
    }
    // And whatever else leaves it between pages (the row it was on went), it
    // isn't left there.
    LaunchedEffect(betweenPages, menuUp, playerOpen) {
        if (!betweenPages || menuUp || playerOpen) return@LaunchedEffect
        delay(1_100)
        if (!keeper.back() && !contentFocus.requestWhenReady()) railFocus.requestWhenReady()
    }

    // Brushes rebuilt only when the palette changes. Without remember these are
    // reallocated on every recomposition of the shell, which on TV means every
    // focus move.
    val ground = remember(colors) { artworkGround(colors) }
    // The rail is the phone tab bar's counterpart: a floating panel in the
    // cover's hue, a step darker than the page.
    val railSurface by animateColorAsState(
        if (seaTokens != null) tvPanelColor(colors) else colors.chromeBar,
        tween(600),
        label = "railSurface"
    )
    val railAccent by animateColorAsState(colors.chromeButton, tween(600), label = "railAccent")
    val dim by animateFloatAsState(if (railFocused) 1f else 0f, tween(220), label = "railDim")

    val showPage = previewUrl != null || (tab == TvTab.LIBRARY && selectedFeed != null)

    // Which screen is up, for a crash report (CrashLog.noteState).
    val stateContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(tab, showPage, selectedFolder != null, playerOpen, isPlaying) {
        com.glasscast.app.data.CrashLog.noteState(
            stateContext,
            buildString {
                append("tv ").append(tab.name.lowercase())
                if (selectedFolder != null && tab == TvTab.LIBRARY) append(" folder")
                if (showPage) append(" show")
                if (playerOpen) append(" player")
                if (isPlaying) append(" playing")
            }
        )
    }

    // The living blur holds still while the D-pad is in use, and moves again
    // a moment after the last press: redrawing a full-screen blur every frame
    // while pages scroll left the Streamer too little to scroll with.
    var navigating by remember { mutableStateOf(false) }
    val navScope = rememberCoroutineScope()
    val navReset = remember { arrayOfNulls<Job>(1) }

    // Every list scrolls the same way (TvBringIntoView); the show page
    // provides its own variant inside.
    TvCoverTones(colors) {
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides rememberTvBringIntoView(),
        com.glasscast.app.ui.LocalHeardBefore provides heardTags
    ) {
    // Material Glass: what the open rail lies over, and what a menu does.
    // Each is only kept while there's something on it.
    val under = com.glasscast.app.ui.liquid.rememberPageBackdrop(colors.background)
    val shell = com.glasscast.app.ui.liquid.rememberPageBackdrop(colors.background)
    val bar = com.glasscast.app.ui.liquid.LocalLiquid.current?.flipped
    val railTones = tvRailTones(railAccent)
    val behind = scenery.takeIf { wish != null && !showPage }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { screen = it }
            .background(ground)
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) {
                    // Set only when it changes, so holding a key recomposes
                    // nothing; the reset moves with each press.
                    if (!navigating) navigating = true
                    navReset[0]?.cancel()
                    navReset[0] = navScope.launch {
                        delay(TV_NAVIGATING_MS)
                        navigating = false
                    }
                }
                false
            }
    ) {
        Box(Modifier.fillMaxSize().liquidBackdrop(if (menuUp) shell else null)) {
        Box(Modifier.fillMaxSize().liquidBackdrop(if (railFocused) under else null)) {
        // The browse pages move too: the now-playing cover's living blur,
        // darkened evenly (see TvCoverBackdrop). A show page draws its own, so
        // this one steps aside for it; nothing playing leaves the still ground.
        // Under the open player, the open rail or a menu every backdrop holds
        // still, and so does the glass over it.
        CompositionLocalProvider(
            LocalTvBackdropMoving provides (!playerOpen && !navigating && !railFocused && !menuUp),
            LocalTvFocusKeeper provides keeper,
            LocalTvKept provides kept,
            LocalTvRail provides railFocus,
            LocalScenery provides behind
        ) {
        if (behind != null) StillScenery(scenery)
        else if (!showPage && art.isNotBlank()) TvCoverBackdrop(url = art, colors = cover, even = true)
        // A show page paints its own backdrop, so it's laid out edge to edge
        // and runs under the rail — otherwise the strip beside the rail stays
        // the shell's now-playing color while the page is another. Only its
        // content is inset. Every other page starts after the rail.
        //
        // The inset is the *collapsed* rail, and constant. It used to be the
        // rail's animated width, so every frame of the rail opening re-laid-out
        // the page under it — a five-column grid re-measured thirty times a
        // second. The expanded rail slides over the page instead.
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = if (showPage) 0.dp else TvSpacing.railCollapsed)
                .onFocusChanged { pageFocused = it.hasFocus }
                .focusProperties {
                    enter = { way -> if (way == FocusDirection.Up || way == FocusDirection.Down) strayFocus() else FocusRequester.Default }
                }
                .focusGroup()
        ) {
            Box(
                Modifier
                    .padding(start = if (showPage) TvSpacing.railCollapsed else 0.dp)
                    .size(1.dp)
                    .focusRequester(between)
                    .onFocusChanged { if (!it.isFocused) betweenPages = false }
                    // Only while it's wanted: the remote never comes across it.
                    .focusProperties { canFocus = betweenPages }
                    .focusTarget()
            )
            androidx.compose.runtime.key(picked) { when {
                previewUrl != null -> {
                    val p = preview
                    if (p == null) {
                        // Holds focus while the show loads, so it can't fall to the rail.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(start = TvSpacing.railCollapsed)
                                .focusRequester(contentFocus)
                                .tvHoldsRemote()
                                .focusable(),
                            contentAlignment = Alignment.Center
                        ) {
                            com.glasscast.app.ui.Spinner(48.dp, colors.chromeButton)
                        }
                    } else {
                        TvShowScreen(
                            feed = p.feed,
                            episodes = p.episodes,
                            sort = orderFor(p.feed.url),
                            refreshing = false,
                            hasNowPlaying = nowPlaying != null,
                            focusRequester = contentFocus,
                            onRefresh = {},
                            onPlay = { episode ->
                                player.play(episode, p.feed)
                                playerOpen = true
                            },
                            onEpisodeMenu = { menuFor = it },
                            playingGuid = nowPlaying?.guid,
                            subscribed = false,
                            onFollow = {
                                scope.launch {
                                    val reason = feedStore.subscribe(previewUrl ?: p.feed.url)
                                    if (reason == null) {
                                        toast.show(tr("Added to library"), p.feed.imageUrl)
                                        val added = feedStore.feeds.value.lastOrNull()
                                        tab = TvTab.LIBRARY
                                        selectedFeedUrl = added?.url ?: p.feed.url
                                        previewUrl = null
                                    } else {
                                        toast.show(reason)
                                    }
                                }
                            },
                            onToggleSort = { toggleSort(p.feed.url) },
                            leadingInset = TvSpacing.railCollapsed
                        )
                    }
                }
                tab == TvTab.LIBRARY && selectedFeed != null -> TvShowScreen(
                    feed = selectedFeed,
                    episodes = episodeMap[selectedFeed.url].orEmpty(),
                    sort = orderFor(selectedFeed.url),
                    refreshing = refreshing,
                    hasNowPlaying = nowPlaying != null,
                    focusRequester = contentFocus,
                    onRefresh = { scope.launch { feedStore.refresh(selectedFeed) } },
                    onPlay = { episode ->
                        player.play(episode, feedStore.feedFor(episode))
                        playerOpen = true
                    },
                    onEpisodeMenu = { menuFor = it },
                    playingGuid = nowPlaying?.guid,
                    subscribed = true,
                    onUnfollow = { confirmUnfollow = selectedFeed },
                    onToggleSort = { toggleSort(selectedFeed.url) },
                    leadingInset = TvSpacing.railCollapsed
                )

                tab == TvTab.LIBRARY && selectedFolder != null -> TvFolderScreen(
                    name = selectedFolder.orEmpty(),
                    feeds = remember(feeds, showSort, selectedFolder) {
                        feeds.filter { it.folder == selectedFolder }.inOrder(showSort) { feedStore.latestEpisodeAt(it) }
                    },
                    unplayed = { unplayedByShow[it.url] ?: 0 },
                    colors = colors,
                    focusRequester = contentFocus,
                    onOpenFeed = { selectedFeedUrl = it.url }
                )

                tab == TvTab.LIBRARY -> TvLibraryScreen(
                    feeds = feeds,
                    showSort = showSort,
                    latestAt = { feedStore.latestEpisodeAt(it) },
                    colors = colors,
                    hasNowPlaying = nowPlaying != null,
                    focusRequester = contentFocus,
                    onOpenFeed = { selectedFeedUrl = it.url },
                    continueListening = continueListening,
                    feedFor = { feedStore.feedFor(it) },
                    onPlay = { episode ->
                        player.play(episode, feedStore.feedFor(episode))
                        playerOpen = true
                    },
                    onEpisodeMenu = { menuFor = it },
                    unplayed = { unplayedByShow[it.url] ?: 0 },
                    onOpenFolder = { selectedFolder = it },
                    folderCover = { tvApp.folderArt.urlFor(it, folderCovers) }
                )

                tab == TvTab.LATEST -> TvLatestScreen(
                    feeds = feeds,
                    episodeMap = episodeMap,
                    colors = colors,
                    refreshing = refreshing,
                    hasNowPlaying = nowPlaying != null,
                    focusRequester = contentFocus,
                    onRefresh = { scope.launch { feedStore.refreshAll() } },
                    onPlay = { episode ->
                        player.play(episode, feedStore.feedFor(episode))
                        playerOpen = true
                    },
                    playingGuid = nowPlaying?.guid,
                    onEpisodeMenu = { menuFor = it }
                )

                tab == TvTab.DISCOVER -> TvDiscoverScreen(
                    feeds = feeds,
                    store = feedStore,
                    colors = colors,
                    hasNowPlaying = nowPlaying != null,
                    focusRequester = contentFocus,
                    onSubscribed = { url -> openShow(url) },
                    hidden = discoverHidden,
                    onShowMenu = { showMenu = it }
                )

                tab == TvTab.SEARCH -> TvSearchScreen(
                    store = feedStore,
                    subscribed = feeds,
                    colors = colors,
                    hasNowPlaying = nowPlaying != null,
                    focusRequester = contentFocus,
                    onSubscribed = { url -> openShow(url) }
                )

                tab == TvTab.SETTINGS -> TvSettingsScreen(
                    settings = settings,
                    library = remember(feeds, showSort, unplayedByShow, continueListening, nowPlaying?.guid, folderCovers) {
                        TvLittleLibrary(
                            items = com.glasscast.app.ui.libraryItems(feeds.inOrder(showSort) { feedStore.latestEpisodeAt(it) }),
                            shows = feeds.size,
                            unplayed = unplayedByShow,
                            folderCover = { tvApp.folderArt.urlFor(it, folderCovers) },
                            continueListening = continueListening,
                            feedFor = { feedStore.feedFor(it) },
                            episode = nowPlaying,
                            feed = nowPlayingFeed,
                            progress = if (durationMs > 0) (positionState.value.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                        )
                    },
                    colors = colors,
                    focusRequester = contentFocus,
                    updateWaiting = updateWaiting != null,
                    signingIn = signingIn,
                    onSignIn = { signingIn = true }
                )

                // PLAYING opens the player rather than routing, so it never
                // reaches here; Library is the safe resting state.
                else -> Unit
            } }
        }
        }

        // The page dims while the rail is open, so the panel reads as on top.
        // Alpha is applied in the layer, so the animation only redraws.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dim }
                .background(Color.Black.copy(alpha = if (bar != null) 0.30f else 0.38f))
        )
        }

        CompositionLocalProvider(LocalScenery provides behind) {
        Box(
            Modifier
                .fillMaxHeight()
                .width(railWidth)
        ) {
            Column(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
                    .width(railWidth - 24.dp)
                    // Material Glass: the phone's bar, stood on end, and light
                    // where the page is dark as the phone's is. At rest there's
                    // only the blurred cover behind it, so a clear piece will
                    // do; open, it's over covers and words, and it's the real
                    // glass.
                    .then(
                        if (bar != null) {
                            (if (railFocused) Modifier.meltGlass(under, dark = false, blur = 9.dp) { d ->
                                piece(0f, 0f, d.size.width / d.density, d.size.height / d.density, bar.container, 0.60f, bar.onContainer, corner = 34f)
                            } else Modifier.pagePiece(if (behind != null) bar.container else bar.container.copy(alpha = 0.60f), 34.dp))
                                .clip(RoundedCornerShape(34.dp))
                        } else {
                            Modifier.clip(RoundedCornerShape(32.dp)).background(railSurface.copy(alpha = 0.96f))
                        }
                    )
                    // Left from the page comes in at the page that's up, wherever
                    // the remote was. Focus that Android hands over because what
                    // had it is gone doesn't come in at all (see between).
                    .focusProperties {
                        enter = { way ->
                            when (way) {
                                FocusDirection.Left -> railFocus
                                FocusDirection.Up, FocusDirection.Down -> strayFocus()
                                else -> FocusRequester.Default
                            }
                        }
                    }
                    .focusGroup()
                    .onFocusChanged { railFocused = it.hasFocus }
                    // Right always leads back to the page. requestFocus() doesn't
                    // say whether focus moved — only that the target exists — so
                    // this checks that the rail actually let go. If it didn't,
                    // the key isn't consumed and the ordinary move to the right
                    // gets its turn. (Consuming it regardless was the trap: on
                    // a show opened from Search or Discover, right did nothing.)
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) {
                            // Back to what it was on, or the page's first.
                            if (!keeper.back()) runCatching { contentFocus.requestFocus() }
                            !railFocused
                        } else {
                            false
                        }
                    }
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Nothing playing, no Playing entry — a stop that opens an
                // empty screen is worse than one that isn't there.
                val episode = nowPlaying
                if (episode != null) {
                    TvRailNowPlaying(
                        artworkUrl = episode.imageUrl.ifBlank { nowPlayingFeed?.imageUrl.orEmpty() },
                        title = episode.title,
                        show = nowPlayingFeed?.title.orEmpty(),
                        isPlaying = isPlaying,
                        progress = {
                            if (durationMs > 0) positionState.value.toFloat() / durationMs else 0f
                        },
                        expanded = railFocused,
                        accent = railAccent,
                        glass = railTones,
                        onClick = { playerOpen = true }
                    )
                    Box(
                        Modifier
                            .padding(horizontal = 22.dp, vertical = 4.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(bar?.onContainer?.copy(alpha = 0.16f) ?: Color.White.copy(alpha = 0.10f))
                    )
                }

                TvTab.entries.forEach { entry ->
                    if (entry == TvTab.PLAYING) return@forEach
                    TvRailItem(
                        label = entry.label,
                        icon = entry.icon,
                        badge = entry == TvTab.SETTINGS && updateWaiting != null,
                        selected = tab == entry,
                        expanded = railFocused,
                        accent = railAccent,
                        glass = railTones,
                        modifier = if (entry == tab) Modifier.focusRequester(railFocus) else Modifier,
                        onClick = {
                            // Picked here, a page starts from its top; Back opens it as it was left.
                            entry.keptAs?.let(kept::startOver)
                            picked++
                            if (tab == entry && entry == TvTab.LIBRARY) {
                                selectedFeedUrl = null
                                selectedFolder = null
                            }
                            previewUrl = null
                            tab = entry
                        }
                    )
                }
            }
        }
        }

        AnimatedVisibility(
            visible = playerOpen && nowPlaying != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160))
        ) {
            // In its cover's colors, whatever the pages are in.
            nowPlaying?.let { episode -> TvCoverTones(cover) {
                TvWithPosition(player) { positionMs ->
                    TvPlayerScreen(
                        episode = episode,
                        feed = nowPlayingFeed,
                        isPlaying = isPlaying,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        upNext = upNext,
                        feedFor = { feedStore.feedFor(it) },
                        speed = speed,
                        colors = cover,
                        onPlayPause = player::togglePlayPause,
                        onSeekBy = player::seekBy,
                        onSeekTo = player::seekTo,
                        onSkipNext = player::skipToNext,
                        onRestart = player::restartEpisode,
                        skipSeconds = skipSeconds,
                        onSpeedChange = player::setSpeed,
                        onPlayFromUpNext = player::playFromUpNext,
                        onRemoveFromUpNext = { player.removeFromQueue(it.guid) },
                        onClose = { playerOpen = false },
                        open = playerOpen,
                        skipSilence = skipSilence,
                        voiceBoost = voiceBoost,
                        onSkipSilenceChange = settings::setSkipSilence,
                        onVoiceBoostChange = settings::setVoiceBoost,
                        skipAds = skipAds,
                        onSkipAdsChange = settings::setSkipAds,
                        skipIntros = skipIntros,
                        onSkipIntrosChange = settings::setSkipIntros,
                        bookmarks = remember(allBookmarks, episode.guid) {
                            allBookmarks.filter { it.guid == episode.guid }.sortedBy { it.positionMs }
                        },
                        onAddBookmark = { bookmarkStore.add(episode.guid, player.positionMs.value) },
                        onRemoveBookmark = bookmarkStore::remove,
                        onMoveInUpNext = player::moveInUpNext
                    )
                }
            } }
        }
        }

        CompositionLocalProvider(LocalTvBehind provides shell) {
        menuFor?.let { ep ->
            val feed = feedStore.feedFor(ep) ?: preview?.feed?.takeIf { it.url == ep.feedUrl }
            val art = ep.imageUrl.ifBlank { feed?.imageUrl.orEmpty() }
            TvEpisodeMenu(
                episode = ep,
                feed = feed,
                colors = colors,
                onDismiss = { menuFor = null },
                onPlay = {
                    player.play(ep, feed)
                    playerOpen = true
                },
                onPlayNext = {
                    player.playNext(ep, feed)
                    toast.show(tr("Playing next"), art)
                },
                onAddToQueue = {
                    player.addToQueue(ep, feed)
                    toast.show(tr("Added to Up Next"), art)
                },
                onTogglePlayed = {
                    val played = ep.effectivelyPlayed
                    feedStore.setPlayed(ep, !played)
                    toast.show(if (played) tr("Marked as unplayed") else tr("Marked as played"), art)
                },
                olderCount = remember(ep, episodeMap) { feedStore.olderUnplayedCount(ep) },
                onMarkOlder = {
                    val n = feedStore.markThisAndOlderPlayed(ep)
                    if (n > 0) toast.show(tr("Marked {0} as played", n), art)
                },
                heardBefore = ep.guid in heardBefore,
                onNotHeardBefore = { settings.markNotHeardBefore(ep.guid) }
            )
        }
        confirmUnfollow?.let { feed ->
            TvConfirmDialog(
                title = tr("Unfollow?"),
                message = tr("{0} will be removed from your library.", feed.title),
                confirmLabel = tr("Unfollow"),
                colors = colors,
                onConfirm = {
                    scope.launch { feedStore.unsubscribe(feed) }
                    selectedFeedUrl = null
                    toast.show(tr("Removed from library"), feed.imageUrl)
                },
                onDismiss = { confirmUnfollow = null }
            )
        }
        showMenu?.let { req ->
            val result = req.result
            TvShowMenu(
                result = result,
                onDismiss = {
                    showMenu = null
                    req.onClosed(false)
                },
                onFollow = {
                    showMenu = null
                    req.onClosed(true)
                    scope.launch {
                        val reason = feedStore.subscribe(result.feedUrl)
                        if (reason == null) {
                            toast.show(tr("Added to library"), result.artworkUrl)
                        } else {
                            req.onRestore()
                            toast.show(reason)
                        }
                    }
                },
                onNotInterested = {
                    showMenu = null
                    req.onClosed(true)
                    settings.hideFromDiscover(result.feedUrl, result.title, result.artworkUrl)
                    toast.show(tr("Removed from recommendations"), result.artworkUrl)
                }
            )
        }
        if (signingIn) {
            TvSignInOverlay(
                colors = colors,
                onDone = {
                    signingIn = false
                    toast.show(tr("Signed in"))
                },
                onDismiss = { signingIn = false }
            )
        }
        }
        TvToastHost(toast, accent = colors.chromeButton)
    }
    }
    }

    BackHandler(enabled = playerOpen) { playerOpen = false }
    BackHandler(enabled = !playerOpen && (previewUrl != null || selectedFeedUrl != null)) {
        if (previewUrl != null) previewUrl = null else selectedFeedUrl = null
    }
    BackHandler(enabled = !playerOpen && previewUrl == null && selectedFeedUrl == null && selectedFolder != null && tab == TvTab.LIBRARY) {
        selectedFolder = null
    }
    BackHandler(enabled = !playerOpen && previewUrl == null && selectedFeedUrl == null && tab != TvTab.LIBRARY) {
        tab = TvTab.LIBRARY
    }
}

/** A rail stop: the icon at rest, the icon and its label while the rail is open. */
@Composable
internal fun TvRailItem(
    label: String,
    icon: ImageVector,
    badge: Boolean = false,
    selected: Boolean,
    expanded: Boolean,
    accent: Color,
    /** The rail's tones ([tvRailTones]). */
    glass: com.glasscast.app.ui.liquid.GlassTones?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TvGlass(
        accent = accent,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        // The current tab is filled, and focus is a ring round a piece of the
        // rail's own, so the two never look alike.
        filled = selected,
        bare = true,
        focusLights = false,
        recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
        seed = glassSeed(label),
        // The ring says it; the rail has no room to grow into. Sea Glass has no ring.
        grow = if (glass != null) 1f else 1.03f,
        glass = glass,
        onClick = onClick
    ) { ink ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = label, tint = ink, modifier = Modifier.size(24.dp))
                if (badge) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }
            if (expanded) {
                Spacer(Modifier.width(14.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * The phone's bubble, in the rail: the cover in the scalloped cookie shape,
 * with a progress ring tracing its outline. Open, it adds the title and show.
 *
 * The ring reads `progress` inside the draw lambda only, and its path and
 * PathMeasure are built once per size in drawWithCache — so the 0.4s position
 * tick redraws one small ring and recomposes nothing. It doesn't spin as the
 * phone's does: a perpetual animation would keep every browse screen
 * redrawing at 60fps for decoration.
 */
@Composable
internal fun TvRailNowPlaying(
    artworkUrl: String,
    title: String,
    show: String,
    isPlaying: Boolean,
    progress: () -> Float,
    expanded: Boolean,
    accent: Color,
    /** The rail's tones ([tvRailTones]). */
    glass: com.glasscast.app.ui.liquid.GlassTones?,
    onClick: () -> Unit
) = TvGlass(
    accent = accent,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
    bare = true,
    focusLights = false,
    recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
    corner = 0.86f,
    grow = 1f,
    glass = glass,
    onClick = onClick
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        TvRailBubble(artworkUrl, title, show, isPlaying, progress, expanded, accent, glass)
    }
}

/** What's in it: the bubble, and beside it, open, the title and show. */
@Composable
private fun TvRailBubble(
    artworkUrl: String,
    title: String,
    show: String,
    isPlaying: Boolean,
    progress: () -> Float,
    expanded: Boolean,
    accent: Color,
    glass: com.glasscast.app.ui.liquid.GlassTones?
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Sea Glass: the phone's pebble bubble, held still, the line tracing
        // the pebble's edge.
        val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
        // Material Glass: the phone's seven-sided cookie, held still, the
        // time along its edge.
        val seven = tvLiquid()
        val line = glass?.primary?.takeIf { seven } ?: accent
        val track = glass?.onContainer?.copy(alpha = 0.20f) ?: Color.White.copy(alpha = 0.18f)
        Box(
            Modifier
                .size(48.dp)
                .drawWithCache {
                    val strokePx = 3.dp.toPx()
                    val outline = if (sea) {
                        Path().also {
                            com.glasscast.app.ui.seaBubbleOutline(
                                it, size.width - strokePx, size.height - strokePx, density,
                                e = 1f, cornerDp = 0f, turn = 0f
                            )
                            it.translate(androidx.compose.ui.geometry.Offset(strokePx / 2f, strokePx / 2f))
                        }
                    } else if (seven) {
                        Path().also {
                            com.glasscast.app.ui.cookie7Path(it, size.width / 2f, size.height / 2f, size.minDimension / 2f, inset = strokePx / 2f)
                        }
                    } else {
                        cookiePath(size.width, size.height, inset = strokePx / 2f)
                    }
                    outline.close()
                    val measure = PathMeasure().apply { setPath(outline, true) }
                    val length = measure.length
                    val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                    val arc = Path()
                    onDrawWithContent {
                        drawContent()
                        drawPath(outline, track, style = stroke)
                        val fraction = progress().coerceIn(0f, 1f)
                        if (fraction > 0f) {
                            arc.reset()
                            measure.getSegment(0f, length * fraction, arc, true)
                            drawPath(arc, line, style = stroke)
                        }
                    }
                }
        ) {
            Box(
                Modifier
                    .padding(6.dp)
                    .fillMaxSize()
                    .clip(if (sea) SeaBubbleShape else if (seven) Cookie7 else CookieShape())
            ) {
                Artwork(url = artworkUrl, sizeDp = 48.dp, corner = 0.dp, fill = true)
            }
        }
        if (expanded) {
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isPlaying) tr("Now playing") else tr("Paused"),
                    style = MaterialTheme.typography.labelSmall,
                    color = line,
                    maxLines = 1
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = glass?.onContainer ?: Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = show,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass?.onContainer?.copy(alpha = 0.78f) ?: Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The phone's bubble's outline: Material's seven-sided cookie, held still. */
private val Cookie7: androidx.compose.ui.graphics.Shape = object : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ) = androidx.compose.ui.graphics.Outline.Generic(
        Path().also {
            com.glasscast.app.ui.cookie7Path(it, size.width / 2f, size.height / 2f, size.minDimension / 2f)
            it.close()
        }
    )
}

/** A recomposition boundary around the playback position; see TvRoot. */
@Composable
private fun TvWithPosition(
    player: PlayerConnection,
    content: @Composable (Long) -> Unit
) {
    val position by player.positionMs.collectAsStateWithLifecycle()
    content(position)
}

/** How long after the last press the D-pad still counts as in use (see `navigating` in TvRoot). */
private const val TV_NAVIGATING_MS = 900L
