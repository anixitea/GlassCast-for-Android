package com.glasscast.app.ui

import com.glasscast.app.data.art
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import com.glasscast.app.data.aToZ
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.outlined.LibraryAddCheck
import com.glasscast.app.data.EpisodeSort
import com.glasscast.app.data.CrashLog
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import kotlin.math.roundToInt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.Done
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.data.FeedFetch
import com.glasscast.app.data.FeedStore
import com.glasscast.app.data.ImageStore
import com.glasscast.app.data.Settings
import com.glasscast.app.data.ShowSort
import com.glasscast.app.player.PlayerConnection
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.glasscast.app.ui.liquid.liquidBackdrop
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.foundation.layout.widthIn

private enum class Tab { LIBRARY, LATEST, DOWNLOADS, DISCOVER, SEARCH, SETTINGS }

/**
 * Where the content area is. [tab] orders the horizontal slide between tabs;
 * [depth] tells a push (into a show) from a pop (back out of one).
 */
private sealed interface Dest {
    val tab: Int
    val depth: Int
    val key: String

    data object Library : Dest { override val tab = 0; override val depth = 0; override val key = "library" }
    /** A show; one deeper when it was opened from inside a folder. */
    data class Show(
        val url: String,
        override val depth: Int = 1,
        /** The tapped tile's key, for its cover to fly into the page's header (2.6). Not part of the key. */
        val flight: String? = null
    ) : Dest {
        override val tab = 0; override val key = "show:$url"
    }
    /**
     * A Library folder (2.1). Which one is the root's folderName, not part of
     * the destination: renaming the open folder then retitles the page in
     * place instead of counting as a move to another page.
     */
    data object Folder : Dest { override val tab = 0; override val depth = 1; override val key = "folder" }
    /** What you've listened to (2.7, a sheet before), opened out of Library's clock. */
    data object History : Dest { override val tab = 0; override val depth = 1; override val key = "history" }
    data object Latest : Dest { override val tab = 1; override val depth = 0; override val key = "latest" }
    data object Downloads : Dest { override val tab = 2; override val depth = 0; override val key = "downloads" }
    data object Discover : Dest { override val tab = 3; override val depth = 0; override val key = "discover" }
    data object Search : Dest { override val tab = 4; override val depth = 0; override val key = "search" }
    data object Settings : Dest { override val tab = 5; override val depth = 0; override val key = "settings" }
    /** A show you don't follow yet, opened from [tab] — Discover or Search. */
    data class Preview(val fetch: com.glasscast.app.data.FeedFetch, override val tab: Int) : Dest {
        override val depth = 1; override val key = "preview:${fetch.feed.url}"
    }
}

/** The mini player card's box (MiniPlayer). */
private val MiniPlayerHeight = 76.dp

/** The closing player's fade: none for the first half, while it lands, then away. */
private val MinimizeFade = androidx.compose.animation.core.Easing { f ->
    val t = ((f - 0.5f) / 0.5f).coerceIn(0f, 1f)
    t * t * (3f - 2f * t)
}

/** The bar's strip above the navigation bar: the 60dp pill, 8dp under it, 8dp of air over it. */
private val TabBarStripHeight = 76.dp

/** Near-critically damped: pages should arrive firmly, not bounce like the tab pill. */
private fun <T> pageSpring() = androidx.compose.animation.core.spring<T>(
    dampingRatio = 0.92f,
    stiffness = 380f
)

/**
 * Library and Search, a mini player welded to the top of the bar, and the full
 * player as a sheet over everything, drawn in Material.
 *
 * Up Next is not a tab: it belongs to what's playing, so it opens as a sheet
 * from the player alongside speed and the timer.
 *
 * Still plain state rather than navigation-compose: the whole graph is two tabs
 * plus one detail screen, and a nav library would add a dependency and a second
 * source of truth about what's on screen for no behavior we need.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GlassCastRoot(
    feedStore: FeedStore,
    imageStore: ImageStore,
    settings: Settings,
    player: PlayerConnection,
    pendingOpml: android.net.Uri? = null,
    onOpmlHandled: () -> Unit = {},
    /** A show to open from a new-episode notification. */
    pendingOpenFeed: String? = null,
    onOpenFeedHandled: () -> Unit = {},
    /** A launcher shortcut or the widget's card (see Shortcuts). */
    pendingShortcut: String? = null,
    onShortcutHandled: () -> Unit = {},
    /** The picture behind the pages (ui/scenery). Null with none. */
    background: com.glasscast.app.ui.scenery.Wish? = null
) {
    val haptics = rememberHaptics()
    val feeds by feedStore.feeds.collectAsStateWithLifecycle()
    val episodeMap by feedStore.episodes.collectAsStateWithLifecycle()
    val refreshing by feedStore.refreshing.collectAsStateWithLifecycle()
    val sort by settings.sort.collectAsStateWithLifecycle()
    val showSort by settings.showSort.collectAsStateWithLifecycle()
    val gridSize by settings.gridSize.collectAsStateWithLifecycle()
    val hidePlayed by settings.hidePlayedInLatest.collectAsStateWithLifecycle()
    val hidePlayedInShows by settings.hidePlayedInShows.collectAsStateWithLifecycle()
    val keepPlayed by settings.keepPlayed.collectAsStateWithLifecycle()
    val waveLine by settings.waveLine.collectAsStateWithLifecycle()
    val simplePlayer by settings.simplePlayer.collectAsStateWithLifecycle()
    val keepPlaying by settings.keepPlaying.collectAsStateWithLifecycle()
    val shuffleShow by settings.shuffleShow.collectAsStateWithLifecycle()
    val shuffleSeed by settings.shuffleSeed.collectAsStateWithLifecycle()
    val fullCover by settings.fullCover.collectAsStateWithLifecycle()
    val keepDownloads by settings.keepDownloads.collectAsStateWithLifecycle()
    val shakeToRestart by settings.shakeToRestart.collectAsStateWithLifecycle()
    val skipSilence by settings.skipSilence.collectAsStateWithLifecycle()
    val discoverHidden by settings.discoverHidden.collectAsStateWithLifecycle()
    val episodeOrder by settings.episodeOrder.collectAsStateWithLifecycle()
    fun orderFor(url: String) = episodeOrder[url] ?: sort
    fun flipOrder(url: String) = settings.setEpisodeOrder(
        url,
        if (orderFor(url) == EpisodeSort.NEWEST_FIRST) EpisodeSort.OLDEST_FIRST else EpisodeSort.NEWEST_FIRST
    )
    val voiceBoost by settings.voiceBoost.collectAsStateWithLifecycle()
    val skipAds by settings.skipAds.collectAsStateWithLifecycle()
    val skipIntros by settings.skipIntros.collectAsStateWithLifecycle()
    val skipSeconds by settings.skipSeconds.collectAsStateWithLifecycle()
    val glassCastApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp
    val bookmarkStore = glassCastApp.bookmarks
    val allBookmarks by bookmarkStore.all.collectAsStateWithLifecycle()
    val autoDownloadShows by settings.autoDownload.collectAsStateWithLifecycle()
    val adaptiveTabBar by settings.adaptiveTabBar.collectAsStateWithLifecycle()

    // The service reads this off SleepTimer rather than taking a dependency on
    // Settings, so it has to be mirrored across whenever it changes.
    LaunchedEffect(shakeToRestart) {
        com.glasscast.app.player.SleepTimer.setShakeEnabled(shakeToRestart)
    }
    val theme by settings.theme.collectAsStateWithLifecycle()

    val currentEpisode by player.currentEpisode.collectAsStateWithLifecycle()
    val currentFeed by player.currentFeed.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val buffering by player.buffering.collectAsStateWithLifecycle()
    // Position is deliberately NOT collected here. It ticks every 0.4s while
    // playing; read at this level it rebuilt every screen at that rhythm — a
    // steady hitch under every scroll. Only the three things that show it read
    // it, through WithPosition, so a tick recomposes them and nothing else.
    val durationMs by player.durationMs.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    val upNext by player.upNext.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as com.glasscast.app.GlassCastApp

    // The launch mark: drawn over the app until it has faded, once per
    // process (see GlassCastApp.splashPlayed). "Opened" is when it starts to
    // fade; anything that waits for the app to be showing keys off that.
    var splashDone by remember { mutableStateOf(app.splashPlayed) }
    var opened by remember { mutableStateOf(app.splashPlayed) }
    // The opening's clock (2.3): the app comes up to full size inside its ring.
    val launchClock = remember { androidx.compose.animation.core.Animatable(0f) }

    /*
     * Android 13+ needs permission to post notifications. Asked once, after the
     * splash rather than over it, and only while new-episode notifications are
     * on. Denying leaves the setting on and simply silent; Settings says so.
     */
    val updater = app.updates
    val downloadStore = (context.applicationContext as com.glasscast.app.GlassCastApp).downloads
    val gpodder = (context.applicationContext as com.glasscast.app.GlassCastApp).gpodder
    val syncStatus by gpodder.status.collectAsStateWithLifecycle()
    var syncOpen by remember { mutableStateOf(false) }
    val downloads by downloadStore.entries.collectAsStateWithLifecycle()
    val updateBanner by updater.banner.collectAsStateWithLifecycle()
    var updateSheetOpen by remember { mutableStateOf(false) }
    // What the update's tray grows out of: the banner, or Settings' row (2.4).
    val updateBannerAnchor = rememberMenuAnchor()
    val updateRowAnchor = rememberMenuAnchor()
    var updateFrom by remember { mutableStateOf<MenuAnchor?>(null) }
    // A quiet check once the app has opened — at most twice a day.
    LaunchedEffect(opened) {
        if (opened) updater.checkIfDue()
    }
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(opened) {
        if (!opened) return@LaunchedEffect
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            settings.newEpisodeNotifications.value &&
            !settings.notificationPromptShown &&
            !com.glasscast.app.background.NewEpisodeNotifier.canPost(context)
        ) {
            settings.markNotificationPromptShown()
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var tab by remember { mutableStateOf(Tab.LIBRARY) }
    val pageState = rememberSaveableStateHolder()
    var selectedFeedUrl by remember { mutableStateOf<String?>(null) }
    // The tile the show was opened from, for its cover's flight (2.6).
    var selectedFlight by remember { mutableStateOf<String?>(null) }
    // The Library folder that's open, if one is (2.1). folderName outlives it,
    // so the page can still draw its name while it closes; folderOrigin is the
    // point on the page it opened out of and closes back into.
    var openFolder by remember { mutableStateOf<String?>(null) }
    var folderName by remember { mutableStateOf("") }
    var folderOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    var libraryMenu by remember { mutableStateOf<LibraryMenu?>(null) }
    var playerOpen by remember { mutableStateOf(false) }
    // The mini player or the bubble being pulled up into it (2.7).
    val lift = remember { PlayerLift() }
    // The player is closing by shrinking into the mini player (2.4, see
    // PlayerScreen's Minimize): it stays until it has landed, and the mini
    // player is there under it at once rather than fading in beside it.
    var minimizing by remember { mutableStateOf(false) }
    // What was under the player when its show's page was opened from it (2.7;
    // see openPlayingShow), which back from that page returns to.
    var underPlayer by remember { mutableStateOf<UnderPlayer?>(null) }
    // The player is fading over that page, and the pages under it change
    // places without moving: it's in front of them.
    var overShow by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf(false) }
    LaunchedEffect(playerOpen) {
        if (!playerOpen) return@LaunchedEffect
        minimizing = false
        if (!overShow) underPlayer = null
    }
    // A notification tap lands on that show's page, over whatever was open.
    LaunchedEffect(pendingOpenFeed) {
        val url = pendingOpenFeed ?: return@LaunchedEffect
        playerOpen = false
        tab = Tab.LIBRARY
        openFolder = null
        selectedFeedUrl = url
        onOpenFeedHandled()
    }
    // Launcher shortcuts and the widget: a tab, or the player.
    LaunchedEffect(pendingShortcut) {
        val action = pendingShortcut ?: return@LaunchedEffect
        when (action) {
            com.glasscast.app.Shortcuts.RESUME, com.glasscast.app.Shortcuts.OPEN_PLAYER -> {
                if (action == com.glasscast.app.Shortcuts.RESUME) player.resume()
                // From a cold start the episode appears once the library has
                // loaded; nothing saved, and the app just opens.
                val episode = kotlinx.coroutines.withTimeoutOrNull(3_000) {
                    player.currentEpisode.first { it != null }
                }
                if (episode != null) playerOpen = true
            }
            else -> {
                playerOpen = false
                tab = when (action) {
                    com.glasscast.app.Shortcuts.LATEST -> Tab.LATEST
                    com.glasscast.app.Shortcuts.SEARCH -> Tab.SEARCH
                    else -> Tab.DOWNLOADS
                }
            }
        }
        onShortcutHandled()
    }

    // The chrome takes the playing cover's hue. Animated, so moving to an
    // episode with different art re-tints the bar rather than snapping it.
    val nowArt = currentEpisode?.art(currentFeed).orEmpty()
    val (nowColors, _) = rememberArtworkColors(nowArt)
    // States, read only where they're drawn: a cover change or a page change
    // fades the bar without recomposing the whole app every frame.
    val chromeTint = animateColorAsState(nowColors.chromeBar, tween(600), label = "chromeBar")
    val chromeTintPale = animateColorAsState(nowColors.chromeBarPale, tween(600), label = "chromeBarPale")

    // One confirmation pill for the whole app; every queueing path goes
    // through queueEpisode so none of them can forget to answer.
    val toast = remember { ToastState() }
    // Transcripts (2.5): a transcription started from a menu finishes out of
    // sight, so how it ended is said in a toast — ready, or why not.
    LaunchedEffect(Unit) {
        var before = emptyMap<String, com.glasscast.app.data.TranscriptJob>()
        glassCastApp.transcripts.jobs.collect { now ->
            for ((key, job) in before) {
                if (job != com.glasscast.app.data.TranscriptJob.Working) continue
                when (val after = now[key]) {
                    null -> if (glassCastApp.transcripts.hasKey(key)) {
                        toast.show(text = tr("Transcript ready"), icon = OwnGlyphs.Transcript)
                    }
                    is com.glasscast.app.data.TranscriptJob.Failed -> toast.show(
                        text = failureText(after.reason, settings.transcriptService.value?.label.orEmpty()),
                        icon = OwnGlyphs.Transcript
                    )
                    else -> Unit
                }
            }
            before = now
        }
    }
    // Skip ads says so when it skips — only while the app is on screen; the
    // skip itself happens in the service either way.
    val adLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(adLifecycle) {
        adLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            com.glasscast.app.player.AdSkipper.skipped.collect { skip ->
                val ep = feedStore.episodeByGuid(skip.guid)
                val art = ep?.let { it.art(feedStore.feedFor(it)) }.orEmpty()
                // Undo plays the break after all (and leaves it be after that).
                toast.show(
                    text = when (skip.kind) {
                        com.glasscast.app.player.AdSkipper.Kind.AD -> tr("Ad skipped")
                        com.glasscast.app.player.AdSkipper.Kind.INTRO -> tr("Intro skipped")
                        com.glasscast.app.player.AdSkipper.Kind.OUTRO -> tr("Outro skipped")
                    },
                    artUrl = art,
                    icon = Icons.Filled.FastForward,
                    action = tr("Undo"),
                    onAction = {
                        com.glasscast.app.player.AdSkipper.allow(skip.guid, skip.startMs)
                        player.seekTo(skip.startMs)
                    }
                )
            }
        }
    }
    // Right-swipe: flip played, and say which way it went.
    fun togglePlayed(episode: com.glasscast.app.data.Episode) {
        val nowPlayed = !episode.effectivelyPlayed
        feedStore.setPlayed(episode, nowPlayed)
        toast.show(
            text = if (nowPlayed) tr("Marked as played") else tr("Marked as unplayed"),
            artUrl = episode.art(feedStore.feedFor(episode)),
            icon = if (nowPlayed) Icons.Filled.Done else Icons.Filled.RemoveDone
        )
    }

    // On a show's page the same swipe takes the earlier ones with it, and can be taken back.
    fun markThisAndEarlier(episode: com.glasscast.app.data.Episode) {
        val before = feedStore.markThisAndOlderPlayed(episode)
        if (before.isEmpty()) return
        val art = episode.art(feedStore.feedFor(episode))
        toast.show(
            text = if (before.size == 1) tr("Marked as played") else tr("Marked {0} as played", before.size),
            artUrl = art,
            icon = if (before.size == 1) Icons.Filled.Done else Icons.Filled.DoneAll,
            action = tr("Undo"),
            onAction = { feedStore.putBack(before) }
        )
    }

    fun queueEpisode(episode: com.glasscast.app.data.Episode, next: Boolean) {
        val feed = feedStore.feedFor(episode)
        if (next) player.playNext(episode, feed) else player.addToQueue(episode, feed)
        toast.show(
            text = if (next) tr("Playing next") else tr("Added to Up Next"),
            artUrl = episode.art(feed),
            icon = if (next) PlayNextIcon else PlayLaterIcon
        )
    }

    /*
     * The mini player gets out of the way while you scroll: scrolling down
     * collapses it to a bubble beside the tab bar,
     * scrolling back up restores it. Read from the nested-scroll stream rather
     * than any one list's state, so every screen gets it without knowing.
     *
     * The 8px dead band keeps a resting finger's jitter from flapping it.
     */
    // Stays as it is across pages: bubble on Library stays a bubble on
    // Discover. Only scrolling changes it (it used to reset to the card on
    // every page change).
    var chromeCollapsed by remember { mutableStateOf(false) }
    /*
     * Collapse on a deliberate scroll, not a twitch. This flipped on any 8px of
     * movement, so nudging a short list back and forth swapped card and bubble
     * again and again — a full transition each time. Now it takes ~48dp of
     * travel in one direction, and changing direction starts the count over.
     */
    val collapseThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.toPx() }
    val collapseOnScroll = remember(collapseThreshold) {
        object : NestedScrollConnection {
            var travel = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if ((dy < 0f && travel > 0f) || (dy > 0f && travel < 0f)) travel = 0f
                travel += dy
                if (travel < -collapseThreshold) {
                    chromeCollapsed = true
                    travel = 0f
                } else if (travel > collapseThreshold) {
                    chromeCollapsed = false
                    travel = 0f
                }
                return Offset.Zero
            }
        }
    }
    // Card ⇄ bubble as one animated value, read only while placing and drawing
    // (see MiniPlayer). The bar's measured bounds place the bubble on it.
    val chromeIsCollapsed = chromeCollapsed && currentEpisode != null
    // Critically damped: it must never overshoot. An underdamped spring dipped
    // just below 0 on the way back, the bubble slot below read that as a
    // negative width, and Compose crashed on it.
    val collapseAnim = animateFloatAsState(
        targetValue = if (chromeIsCollapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f),
        visibilityThreshold = Motion.FINE,
        label = "chromeCollapse"
    )
    var barBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // Material Glass's goes the same way in the same time, and has a bounce of
    // its own on top: the bubble lands, gives, and comes back (chromeGeometry
    // squashes it for what's past the end). It was one bouncy spring for the
    // whole of it, and a spring that's going to overshoot gets where it's going
    // at full speed: the mini player was open in half the time the others take.
    val landing = remember { Animatable(0f) }
    LaunchedEffect(chromeIsCollapsed) {
        if (!chromeIsCollapsed) landing.animateTo(0f, spring(dampingRatio = 1f, stiffness = 900f))
        else {
            androidx.compose.runtime.snapshotFlow { collapseAnim.value }.first { it > 0.90f }
            landing.bounce()
        }
    }
    // The player coming down into the bubble lands in it the same way.
    LaunchedEffect(playerOpen) {
        if (playerOpen || collapseAnim.value < 1f) return@LaunchedEffect
        kotlinx.coroutines.delay(BUBBLE_CATCH_MS)
        landing.bounce()
    }
    val liquidMinimize = remember { androidx.compose.runtime.derivedStateOf { collapseAnim.value + landing.value } }

    /*
     * Every episode's ⋯ menu (2.3), built here where playing, queueing,
     * marking and downloading live, and read by each row (EpisodeMenu.kt).
     * Built once: what changes (downloads, what's playing) is read through
     * these when a menu opens, and a menu that's open recomposes with them.
     */
    val downloadsNow = androidx.compose.runtime.rememberUpdatedState(downloads)
    // History, a page of Library's, and the point it opened out of: its clock.
    var historyOpen by remember { mutableStateOf(false) }
    var historyOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    val playingNow = androidx.compose.runtime.rememberUpdatedState(currentEpisode?.guid)
    // (openPlayingShow, which is further down, with the pages it moves.)
    val playingShow = remember { mutableStateOf<(Feed) -> Unit>({}) }
    /** Downloads an episode; one that's on its way is stopped, one that's here is taken off the phone. Says which. */
    fun toggleDownload(ep: com.glasscast.app.data.Episode) {
        val feed = feedStore.feedFor(ep)
        val said = when (downloadsNow.value[ep.guid]?.state) {
            com.glasscast.app.data.DownloadState.DONE -> {
                downloadStore.remove(ep.guid)
                tr("Download removed")
            }
            com.glasscast.app.data.DownloadState.QUEUED, com.glasscast.app.data.DownloadState.RUNNING -> {
                downloadStore.remove(ep.guid)
                tr("Download canceled")
            }
            else -> {
                downloadStore.start(ep, feed)
                tr("Downloading")
            }
        }
        toast.show(text = said, artUrl = ep.art(feed), icon = com.glasscast.app.ui.liquid.LiquidIcons.Downloads)
    }
    val episodeMenu = remember {
        EpisodeMenuSource { ep, place ->
            val feed = feedStore.feedFor(ep)
            val art = ep.art(feed)
            val current = ep.guid == playingNow.value
            val played = ep.effectivelyPlayed
            val queued = player.isQueued(ep.guid)

            val next = if (current) null else MenuItem(tr("Play next"), PlayNextIcon) { queueEpisode(ep, next = true) }
            val later = when {
                queued -> MenuItem(tr("Remove from Up Next"), Icons.Filled.RemoveCircleOutline) { player.removeFromQueue(ep.guid) }
                current -> null
                else -> MenuItem(tr("Play later"), PlayLaterIcon) { queueEpisode(ep, next = false) }
            }
            // The episode's notes, to read before deciding to play it (2.6.5).
            val notes = if (ep.description.isBlank()) null else MenuItem(tr("Notes"), Icons.Outlined.Info, page = {
                MenuPage(
                    title = tr("Notes"),
                    notes = MenuNotes(
                        html = ep.description,
                        eyebrow = listOf(formatDate(ep.pubDate), formatLength(ep.durationMs))
                            .filter { it.isNotBlank() }
                            .joinToString("  ·  ")
                            .uppercase(),
                        onTime = { ms ->
                            if (ep.guid != playingNow.value) player.play(ep, feed)
                            player.seekTo(ms)
                            playerOpen = true
                        }
                    )
                )
            })
            val toShow = if (place == MenuPlace.SHOW || feed == null) null else MenuItem(tr("Go to show"), Icons.Outlined.Podcasts) {
                if (playerOpen) return@MenuItem playingShow.value(feed)
                // From History itself, back is to History.
                if (tab != Tab.LIBRARY || playerOpen) historyOpen = false
                tab = Tab.LIBRARY
                selectedFeedUrl = feed.url
                playerOpen = false
            }
            val mark = MenuItem(
                if (played) tr("Mark as unplayed") else tr("Mark as played"),
                if (played) Icons.Filled.RemoveDone else Icons.Filled.Done
            ) { togglePlayed(ep) }
            // On a show's own page, and only with something for it to do: the
            // swipe there does the same. In a short menu it was a line about
            // other episodes, one tap away from the one about this one.
            val earlier = if (place != MenuPlace.SHOW || played || feedStore.olderUnplayedCount(ep) < 2) null
            else MenuItem(tr("Mark this and earlier as played"), Icons.Filled.DoneAll) { markThisAndEarlier(ep) }
            // In every one of them (2.7.5). It was only a swipe, and nobody found it.
            val download = when (downloadsNow.value[ep.guid]?.state) {
                com.glasscast.app.data.DownloadState.DONE ->
                    MenuItem(tr("Remove download"), Icons.Outlined.DeleteOutline, destructive = true) { toggleDownload(ep) }
                com.glasscast.app.data.DownloadState.QUEUED, com.glasscast.app.data.DownloadState.RUNNING ->
                    MenuItem(tr("Cancel download"), Icons.Outlined.Close) { toggleDownload(ep) }
                else -> MenuItem(tr("Download"), com.glasscast.app.ui.liquid.LiquidIcons.Downloads) { toggleDownload(ep) }
            }
            // Transcripts (2.5): only once a key is set up, and only for an
            // episode without one made or on its way.
            val transcripts = glassCastApp.transcripts
            val service = settings.transcriptService.value
            val transcribe = if (service != null && transcripts.canTranscribe() && !transcripts.has(ep) &&
                transcripts.jobs.value[transcripts.keyFor(ep)] != com.glasscast.app.data.TranscriptJob.Working
            ) {
                MenuItem(tr("Transcribe"), OwnGlyphs.Transcribe, detail = service.label) {
                    transcripts.transcribe(ep)
                    toast.show(text = tr("Transcribing…"), artUrl = art, icon = OwnGlyphs.Transcribe)
                }
            } else null

            // Material Glass: the same choices, two to a line. What makes a file or a
            // transcript of it stands together at the foot.
            val kept = listOfNotNull(download, transcribe)
            val glass = if (earlier != null) {
                // The two about played one over the other, each a line of its own.
                (if (queued) listOf(listOfNotNull(next, notes), listOfNotNull(later)) else listOf(listOfNotNull(next, later))) +
                    (if (kept.size == 2) listOf(kept, if (queued) emptyList() else listOfNotNull(notes)) else listOf((if (queued) emptyList() else listOfNotNull(notes)) + kept)) +
                    listOf(listOf(mark), listOf(earlier))
            } else if (place == MenuPlace.PLAYER) {
                // The panel under the player has its notes and Up Next.
                if (kept.size == 2) listOf(listOfNotNull(toShow, mark), kept) else listOf(listOfNotNull(toShow), listOf(mark) + kept)
            } else {
                val rest = listOfNotNull(if (queued) next else null, notes, toShow, mark) + if (kept.size == 2) emptyList() else kept
                val pairs = rest.chunked(2)
                // Taking it out of Up Next is a line to itself: the words are long.
                (if (queued) listOfNotNull(pairs.firstOrNull(), listOfNotNull(later)) + pairs.drop(1) else listOf(listOfNotNull(next, later)) + pairs) +
                    if (kept.size == 2) listOf(kept) else emptyList()
            }

            MenuContent(
                // The trays name the episode, with its notes behind the (i) beside it.
                header = MenuHeader(title = ep.title, subtitle = feed?.title.orEmpty(), artUrl = art, actions = listOfNotNull(notes)),
                quick = listOf(listOfNotNull(next, later)).filter { it.isNotEmpty() },
                wide = toShow,
                groups = listOf(listOfNotNull(mark, earlier, download, transcribe)),
                glass = glass.filter { it.isNotEmpty() },
                // Simple Menu: the same again as symbols, the likeliest first.
                fan = if (place == MenuPlace.PLAYER) listOfNotNull(toShow, mark, download, transcribe)
                else listOfNotNull(next, later, notes, toShow, mark, download, transcribe)
            )
        }
    }

    // A show being browsed from search, held outside the library until added.
    var preview by remember { mutableStateOf<FeedFetch?>(null) }
    // Which tab the preview was opened from. It belongs to that tab: switching
    // away and back should find it where you left it, not on the other tab.
    var previewTab by remember { mutableStateOf(Tab.SEARCH) }
    var previewingUrl by remember { mutableStateOf<String?>(null) }
    var searchAutoFocus by remember { mutableStateOf(false) }
    // Words Library's search handed on to the Search tab.
    var searchFor by remember { mutableStateOf<String?>(null) }
    var tabAgain by remember { mutableIntStateOf(0) }
    val history by glassCastApp.history.entries.collectAsStateWithLifecycle()
    // Heard before (2.1): unplayed episodes that look like ones you've
    // played, worked out off the main thread whenever the library or History
    // changes, and handed to every episode row through LocalHeardBefore.
    val notHeardBefore by settings.notHeardBefore.collectAsStateWithLifecycle()
    val heardBefore by androidx.compose.runtime.produceState(emptyMap<String, Long>(), episodeMap, history, notHeardBefore) {
        // A beat first: while playing, the library changes every few seconds
        // (positions), and only the last change in a burst needs an answer.
        kotlinx.coroutines.delay(400)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { com.glasscast.app.data.HeardBefore.find(episodeMap, history, notHeardBefore) }.getOrDefault(emptyMap())
        }
    }
    var heardEpisode by remember { mutableStateOf<Episode?>(null) }
    var opmlOpen by remember { mutableStateOf(false) }

    // Everything the glass samples from. Only the scrolling page is tagged —
    // tagging the chrome too would have the panels blurring each other.
    val hazeState = remember { HazeState() }
    val scenery = remember { com.glasscast.app.ui.scenery.SceneryState() }
    val seaGround = remember { com.glasscast.app.ui.seaglass.SeaGround() }
    // Liquid Glass: the page, recorded for the chrome's glass to refract.
    val liquidLook = com.glasscast.app.ui.liquid.LocalLiquid.current
    val liquidBackdrop = remember { com.glasscast.app.ui.liquid.LiquidBackdrop() }
    liquidBackdrop.ground = MaterialTheme.colorScheme.background
    if (liquidLook != null) androidx.compose.runtime.SideEffect { liquidBackdrop.tones = liquidLook.tones }
    var addingUrl by remember { mutableStateOf<String?>(null) }
    // The welcome tour (2.3): once, for someone whose library is empty when
    // they first open this version; a library already there means an update,
    // and they're marked as having seen it. Settings › About replays it.
    var onboarding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        feedStore.awaitLoaded()
        if (!settings.onboarded.value) {
            if (feedStore.feeds.value.isEmpty()) onboarding = true else settings.setOnboarded(true)
        }
    }

    // Something new to tell, once after updating (2.7.5): GlassTV is out.
    var news by remember { mutableStateOf(false) }
    LaunchedEffect(opened) {
        if (!opened || settings.newsTold >= GLASSTV_NEWS) return@LaunchedEffect
        // Someone who installs GlassCast now has nothing to be told.
        if (!app.updated) {
            settings.markNewsTold(GLASSTV_NEWS)
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(1_100)
        // They're already into something: the next time they open it, then.
        if (playerOpen || onboarding || opmlOpen || updateSheetOpen || pendingOpenFeed != null || pendingOpml != null) return@LaunchedEffect
        settings.markNewsTold(GLASSTV_NEWS)
        news = true
    }

    // An episode found in Search being fetched to play ("feedUrl|guid", 2.3).
    var playingResult by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // A show from the shelf of shows like the one open (2.3): fetched and
    // shown over the page it came from, in whichever tab that is.
    var openingSimilar by remember { mutableStateOf<String?>(null) }
    fun openSimilar(result: com.glasscast.app.data.DirectoryResult) {
        if (openingSimilar != null) return
        openingSimilar = result.feedUrl
        scope.launch {
            val fetched = feedStore.preview(result.feedUrl)
            openingSimilar = null
            if (fetched != null) {
                previewTab = tab
                preview = fetched
            }
        }
    }


    /*
     * The playing show's page, opened from the player (2.7). The page is put
     * in place while the player is still in front of everything, and then the
     * player fades from over it: they have the same cover in the same place,
     * so what's seen is the player's words and buttons turning into the
     * page's. (The player and the page under it both changed at once, with the
     * one under it drawn back into the screen, and there were three of them
     * to look at, one through the other.)
     *
     * Back from it is the same thing backwards, into the player, and then the
     * pages under that are put back as they were.
     */
    fun openPlayingShow(show: Feed) {
        if (overShow) return
        underPlayer = UnderPlayer(show.url, tab, selectedFeedUrl, selectedFlight, openFolder, historyOpen, preview, previewTab)
        overShow = true
        swapping = true
        CoverBetween.begin(from = 0f)
        if (previewTab == Tab.LIBRARY) preview = null
        tab = Tab.LIBRARY
        selectedFlight = null
        selectedFeedUrl = show.url
        scope.launch {
            // Laid out and drawn once before there's anything to see of it.
            repeat(4) { androidx.compose.runtime.withFrameNanos {} }
            swapping = false
            playerOpen = false
            CoverBetween.go(1f)
            kotlinx.coroutines.delay(80)
            CoverBetween.on = false
            overShow = false
        }
    }
    playingShow.value = ::openPlayingShow

    fun leaveShow() {
        val from = underPlayer
        underPlayer = null
        if (from == null || from.show != selectedFeedUrl || currentEpisode == null || overShow) {
            selectedFeedUrl = null
            return
        }
        overShow = true
        CoverBetween.begin(from = 1f)
        playerOpen = true
        scope.launch {
            // (Laid out once first: until then nothing's known of where the player has the cover.)
            androidx.compose.runtime.withFrameNanos {}
            CoverBetween.go(0f)
            kotlinx.coroutines.delay(80)
            CoverBetween.on = false
            swapping = true
            tab = from.tab
            selectedFeedUrl = from.feed
            selectedFlight = from.flight
            openFolder = from.folder
            historyOpen = from.history
            preview = from.preview
            previewTab = from.previewTab
            repeat(3) { androidx.compose.runtime.withFrameNanos {} }
            swapping = false
            overShow = false
        }
    }

    val selectedFeed = feeds.firstOrNull { it.url == selectedFeedUrl }
    val bottomInset = glassBottomInset(miniPlayerVisible = currentEpisode != null)

    /*
     * The mini player contrasts with the page under it: dark
     * over a light page, pale over a dark one. The page is the one actually
     * showing: a show (or a preview) has its own ground from its cover, every
     * other tab the app's. [chromeMix] crossfades between the two versions when
     * the page changes. The tab bar stays dark unless Adaptive tab bar is on
     * (Settings > Appearance); then it moves with the card.
     */
    val pageArt = when {
        preview != null && tab == previewTab -> preview?.feed?.art
        tab == Tab.LIBRARY && selectedFeed != null -> selectedFeed.art
        else -> null
    }
    val (pageColors, _) = rememberArtworkColors(pageArt.orEmpty())
    val pageGround = if (pageArt != null) pageColors.background else MaterialTheme.colorScheme.background
    val chromeMix = animateFloatAsState(
        targetValue = if (pageGround.luminance() < 0.4f) 1f else 0f,
        animationSpec = tween(450),
        label = "chromeMix"
    )
    // Read as a yes or no, so the crossfade above doesn't recompose the app.
    val liquidPageDark by remember { derivedStateOf { chromeMix.value > 0.5f } }

    // Library's Continue listening: part way through, not the one playing.
    val playingGuidNow = currentEpisode?.guid
    val continueListening = remember(episodeMap, feeds, playingGuidNow, history) {
        val heard = history.associate { it.guid to it.at }
        feedStore.inProgress(13, heard).filter { it.guid != playingGuidNow }.take(12)
    }

    // Keep playing's line (2.3): what the show plays once Up Next runs out,
    // shown under it and played from its head by the service.
    // Up Next, scrolled up: what's been heard lately, oldest first, as far as what's playing.
    val heardLately = remember(history, episodeMap, currentEpisode?.guid) {
        history.asSequence()
            .filter { it.guid != currentEpisode?.guid }
            .mapNotNull { feedStore.episodeByGuid(it.guid) }
            .take(15)
            .toList()
            .asReversed()
    }
    val keepSkipped by settings.keepSkipped.collectAsStateWithLifecycle()
    val keepLine = remember(keepPlaying, shuffleShow, shuffleSeed, currentEpisode?.guid, upNext, episodeMap, keepSkipped) {
        val last = upNext.lastOrNull() ?: currentEpisode
        if (!keepPlaying || last == null) {
            emptyList()
        } else {
            val queued = upNext.mapTo(HashSet()) { it.guid }.apply {
                currentEpisode?.guid?.let(::add)
                addAll(keepSkipped)
            }
            com.glasscast.app.data.keepPlayingLine(
                episodes = feedStore.episodesFor(last.feedUrl),
                anchor = last,
                exclude = queued,
                shuffle = shuffleShow,
                seed = shuffleSeed
            ).take(KEEP_LINE_SHOWN)
        }
    }

    val orderedFeeds = remember(feeds, episodeMap, showSort) {
        when (showSort) {
            ShowSort.RECENTLY_UPDATED -> feeds.sortedByDescending { feedStore.latestEpisodeAt(it) }
            ShowSort.RECENTLY_PLAYED -> feeds.sortedByDescending { it.lastPlayedAt }
            ShowSort.A_TO_Z -> feeds.aToZ()
        }
    }

    // Folders' own covers (2.1).
    val folderCovers by glassCastApp.folderArt.covers.collectAsStateWithLifecycle()

    // The numbers on Library's covers, unless they're turned off (none: each
    // badge shrinks away as it does at zero).
    val unplayedCounts by settings.unplayedCounts.collectAsStateWithLifecycle()
    val unplayedByShow = remember(feeds, episodeMap, unplayedCounts) {
        if (!unplayedCounts) emptyMap()
        else feeds.associate { it.url to unplayedCount(it, episodeMap[it.url].orEmpty()) }
    }

    // Opening a folder; a different one from last time starts at its top.
    fun showFolder(name: String, origin: TransformOrigin) {
        if (name != folderName) pageState.removeState(Dest.Folder.key)
        folderName = name
        folderOrigin = origin
        openFolder = name
    }

    LaunchedEffect(openFolder, feeds) {
        val name = openFolder ?: return@LaunchedEffect
        if (feeds.any { it.folder == name }) {
            // A rename lands on the page the frame its shows carry the new
            // name, so the grid never draws a frame with nothing in it.
            folderName = name
        } else if (feedStore.feeds.value.none { it.folder == name }) {
            // Its last show moved out (or was unsubscribed): it closes itself.
            // Asked of the store, not this frame's list, which can lag a rename.
            openFolder = null
        }
    }

    // Which screen is up, for a crash report (CrashLog.noteState): a hang
    // report then says where it happened.
    val inPreviewNow = preview != null && tab == previewTab
    LaunchedEffect(tab, selectedFeedUrl != null, openFolder != null, historyOpen, inPreviewNow, playerOpen, isPlaying, splashDone) {
        CrashLog.noteState(
            context,
            buildString {
                append("phone ").append(tab.name.lowercase())
                if (openFolder != null && tab == Tab.LIBRARY) append(" folder")
                if (historyOpen && tab == Tab.LIBRARY) append(" history")
                if (selectedFeedUrl != null && tab == Tab.LIBRARY) append(" show")
                if (inPreviewNow) append(" preview")
                if (playerOpen) append(" player")
                if (isPlaying) append(" playing")
                if (!splashDone) append(" splash")
            }
        )
    }

    // A tab tapped, from either look's bar. Re-tapping Library leaves a show;
    // re-tapping Discover or Search leaves a show opened from it; and with
    // nothing to leave, the page goes back up to its top (OnTabAgain).
    fun selectTab(target: Tab) {
        underPlayer = null
        if (tab == target) {
            tabAgain++
            chromeCollapsed = false
        }
        when (target) {
            // All the way back to the grid, out of a show and its folder at once.
            Tab.LIBRARY -> if (tab == Tab.LIBRARY) {
                selectedFeedUrl = null
                openFolder = null
                historyOpen = false
                if (previewTab == Tab.LIBRARY) preview = null
            }
            Tab.DISCOVER -> if (tab == Tab.DISCOVER && previewTab == Tab.DISCOVER) preview = null
            Tab.SEARCH -> if (tab == Tab.SEARCH && previewTab == Tab.SEARCH) preview = null
            else -> Unit
        }
        tab = target
    }

    // Also provided above the theme in GlassCastActivity, for show-colors mode.
    // Providing it again here keeps this composable usable on its own.
    val heardTags = remember(heardBefore) { HeardBeforeTags(heardBefore) { heardEpisode = it } }
    CompositionLocalProvider(
        LocalImageStore provides imageStore,
        LocalToast provides toast,
        LocalHeardBefore provides heardTags,
        LocalEpisodeMenu provides episodeMenu,
        LocalPageItself provides hazeState,
        com.glasscast.app.ui.scenery.LocalClearCards provides true,
        LocalTabAgain provides tabAgain
    ) {
        Box(Modifier.fillMaxSize().noteTouches()) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!splashDone) {
                                Modifier.graphicsLayer {
                                    val k = launchAppScale(launchClock.value)
                                    scaleX = k
                                    scaleY = k
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    // One layout spanning every screen and the player, so a
                    // cover can leave one and land in another.
                    SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .liftsPlayer(lift, enabled = currentEpisode != null && !playerOpen, onPickUp = { playerOpen = true })
                    ) {
                        val dest: Dest = when {
                            // A show opened from a show's page (2.3, its shelf of
                            // shows like it) sits over that page, in Library too.
                            preview != null && tab == previewTab && tab == Tab.LIBRARY ->
                                Dest.Preview(preview!!, previewTab.ordinal)
                            tab == Tab.LIBRARY && selectedFeed != null ->
                                Dest.Show(
                                    selectedFeed.url,
                                    depth = if (openFolder != null || historyOpen) 2 else 1,
                                    // Only a key from this show's tile: one left over from another never pairs.
                                    flight = selectedFlight?.takeIf { it.startsWith("cover:${selectedFeed.url.lowercase()}@") }
                                )
                            tab == Tab.LIBRARY && historyOpen -> Dest.History
                            tab == Tab.LIBRARY && openFolder != null -> Dest.Folder
                            tab == Tab.LIBRARY -> Dest.Library
                            tab == Tab.LATEST -> Dest.Latest
                            preview != null && tab == previewTab ->
                                Dest.Preview(preview!!, previewTab.ordinal)
                            tab == Tab.DOWNLOADS -> Dest.Downloads
                            tab == Tab.DISCOVER -> Dest.Discover
                            tab == Tab.SETTINGS -> Dest.Settings
                            else -> Dest.Search
                        }

                        // Its own Transition (2.6), so the chrome can tell a page change is running.
                        val pageTransition = updateTransition(dest, label = "page")

                        Box(
                            Modifier
                                .fillMaxSize()
                                .behindPlayer(MaterialTheme.colorScheme.background)
                                .nestedScroll(collapseOnScroll)
                                .hazeSource(hazeState)
                                .liquidBackdrop(if (liquidLook != null) liquidBackdrop else null)
                        ) {

                        // Behind all of them, and the same one: only its layers move.
                        if (background != null) {
                            val motion by settings.backgroundMotion.collectAsStateWithLifecycle()
                            val covered by remember { derivedStateOf { PlayerDepth.floatValue > 0.995f } }
                            com.glasscast.app.ui.scenery.Scenery(
                                state = scenery,
                                wish = background,
                                tab = dest.tab,
                                bare = MaterialTheme.colorScheme.background,
                                moving = motion && !com.glasscast.app.ui.scenery.rememberCalm(),
                                still = covered
                            )
                        } else com.glasscast.app.ui.seaglass.SeaLight(dest.tab, under = seaGround)

                        /*
                         * Pages move now instead of swapping.
                         *
                         * Between tabs, the page slides a quarter-width in the
                         * direction of travel — left to right follows the bar,
                         * so the motion agrees with the pill. Into a show it's a
                         * push from the right, and back is the reverse with the
                         * outgoing page on top, the way a stack should behave.
                         *
                         * Everything inside renders from `d`, the destination
                         * that page was created for — never the live state.
                         * During a transition the outgoing page is still drawn,
                         * and on the way back from a show the live selection is
                         * already null; reading it would draw nothing, or crash.
                         *
                         * The state holder keeps each page's saveable state, so
                         * the library is still scrolled where you left it after
                         * a round trip into a show.
                         */
                        pageTransition.AnimatedContent(
                            contentKey = { it.key },
                            transitionSpec = {
                                // Behind the player, where nobody sees them go (openPlayingShow).
                                if (swapping) return@AnimatedContent EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                val from = initialState
                                val to = targetState
                                // Library to a folder or to History, or back.
                                val hop = listOf(from, to).firstOrNull { it == Dest.Folder || it == Dest.History }
                                    ?.takeIf { from == Dest.Library || to == Dest.Library }
                                if (hop != null) {
                                    /*
                                     * A folder opens out of its tile and closes
                                     * back into it, as on a home screen: the
                                     * folder grows from the tile's point while
                                     * the grid swells past you and fades, and
                                     * closing runs it backwards. Scale and fade
                                     * only, about one fixed point, so nothing
                                     * can be left mid-flight by a scroll.
                                     * History opens out of its clock, the same.
                                     */
                                    val o = if (hop == Dest.History) historyOrigin else folderOrigin
                                    if (to == hop) {
                                        (scaleIn(pageSpring(), initialScale = 0.84f, transformOrigin = o) +
                                            fadeIn(tween(200, delayMillis = 30))) togetherWith
                                            (scaleOut(pageSpring(), targetScale = 1.06f, transformOrigin = o) +
                                                fadeOut(tween(170)))
                                    } else {
                                        (scaleIn(pageSpring(), initialScale = 1.06f, transformOrigin = o) +
                                            fadeIn(tween(220, delayMillis = 40))) togetherWith
                                            (scaleOut(pageSpring(), targetScale = 0.84f, transformOrigin = o) +
                                                fadeOut(tween(160)))
                                    }
                                } else if (from.tab != to.tab) {
                                    val dir = if (to.tab > from.tab) 1 else -1
                                    (slideInHorizontally(pageSpring()) { w -> dir * w / 4 } +
                                        fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(pageSpring()) { w -> -dir * w / 4 } +
                                            fadeOut(tween(140)))
                                } else {
                                    // Into and out of a show, the flying cover is
                                    // the motion to watch — so the pages only drift
                                    // a sixth of the width and cross-fade, rather
                                    // than a full push competing with it.
                                    val push = to.depth > from.depth
                                    (slideInHorizontally(pageSpring()) { w -> if (push) w / 6 else -w / 6 } +
                                        fadeIn(tween(260, delayMillis = 60))) togetherWith
                                        (slideOutHorizontally(pageSpring()) { w -> if (push) -w / 6 else w / 6 } +
                                            fadeOut(tween(180)))
                                }.apply {
                                    targetContentZIndex = if (to.depth >= from.depth) 1f else -1f
                                }
                            },
                        ) { d ->
                        // The page's own enter/exit scope, for covers that fly
                        // between a tile and the show page it opens.
                        CompositionLocalProvider(
                            LocalNavScope provides this,
                            // A show's page has its cover's colors for a ground, and nothing shows through it.
                            com.glasscast.app.ui.scenery.LocalScenery provides scenery.takeIf { background != null && d !is Dest.Show && d !is Dest.Preview },
                            com.glasscast.app.ui.seaglass.LocalSeaGround provides
                                seaGround.takeIf { background == null && com.glasscast.app.ui.seaglass.LocalSea.current != null && d !is Dest.Show && d !is Dest.Preview },
                            // Every cover key carries its page (2.6), so only the tapped tile and the page it opens pair up.
                            LocalTabKey provides d.tab,
                            LocalPageDepth provides d.depth,
                            LocalPageFlight provides (d as? Dest.Show)?.flight
                        ) {
                        com.glasscast.app.ui.scenery.PictureInk {
                        pageState.SaveableStateProvider(d.key) {
                        when (d) {
                            is Dest.Show -> feeds.firstOrNull { it.url == d.url }?.let { shown -> ShowGlass(shown.art) { FeedScreen(
                                feed = shown,
                                episodes = episodeMap[shown.url].orEmpty(),
                                sort = orderFor(shown.url),
                                onToggleSort = { flipOrder(shown.url) },
                                store = feedStore,
                                refreshing = refreshing,
                                bottomInset = bottomInset,
                                hidePlayed = hidePlayedInShows,
                                onHidePlayedChange = settings::setHidePlayedInShows,
                                onBack = { leaveShow() },
                                onPlay = { episode ->
                                    haptics.play(Haptic.Resume)
                                    player.play(episode, feedStore.feedFor(episode))
                                    playerOpen = true
                                },
                                onDownload = { toggleDownload(it) },
                                onTogglePlayed = { togglePlayed(it) },
                                onMarkEarlier = { markThisAndEarlier(it) },
                                playingGuid = currentEpisode?.guid,
                                isPlaying = isPlaying,
                                downloads = downloads,
                                autoDownload = shown.url in autoDownloadShows,
                                onOpenShow = ::openSimilar,
                                openingUrl = openingSimilar,
                                hidden = discoverHidden,
                                onUnsubscribe = {
                                    // Back to the library first, so the page and its cover
                                    // leave whole; then the show goes from the grid.
                                    selectedFeedUrl = null
                                    scope.launch {
                                        kotlinx.coroutines.delay(450)
                                        feedStore.unsubscribe(shown)
                                        toast.show(tr("Removed from library"), shown.art, Icons.Outlined.DeleteOutline)
                                    }
                                },
                                onAutoDownloadChange = { on ->
                                    settings.setAutoDownload(shown.url, on)
                                    // An episode from the last half day starts now (on Wi-Fi).
                                    if (on) scope.launch { glassCastApp.autoDownload.run() }
                                }
                            ) } }

                            Dest.Library -> SubscriptionsScreen(
                                store = feedStore,
                                feeds = orderedFeeds,
                                refreshing = refreshing,
                                bottomInset = bottomInset,
                                onOpenFeed = {
                                    selectedFlight = CoverFlight.take(it.url)
                                    selectedFeedUrl = it.url
                                },
                                episodeMap = episodeMap,
                                downloads = downloads,
                                playingGuid = currentEpisode?.guid,
                                isPlaying = isPlaying,
                                onDownload = { toggleDownload(it) },
                                onTogglePlayed = { togglePlayed(it) },
                                onLookFurther = {
                                    searchFor = it
                                    selectTab(Tab.SEARCH)
                                },
                                continueListening = continueListening,
                                feedFor = { feedStore.feedFor(it) },
                                onResume = { episode ->
                                    haptics.play(Haptic.Resume)
                                    player.play(episode, feedStore.feedFor(episode))
                                    playerOpen = true
                                },
                                onOpenHistory = { origin ->
                                    pageState.removeState(Dest.History.key)
                                    historyOrigin = origin
                                    historyOpen = true
                                },
                                onFindShows = { selectTab(Tab.SEARCH) },
                                onImport = { opmlOpen = true },
                                unplayed = { unplayedByShow[it.url] ?: 0 },
                                gridSize = gridSize,
                                onGridSize = settings::setGridSize,
                                onShowActions = { libraryMenu = LibraryMenu.ShowActions(it) },
                                onFolderActions = { libraryMenu = LibraryMenu.FolderActions(it) },
                                onOpenFolder = { name, origin -> showFolder(name, origin) },
                                folderCover = { glassCastApp.folderArt.urlFor(it, folderCovers) }
                            )

                            Dest.Folder -> FolderScreen(
                                name = folderName,
                                feeds = orderedFeeds.filter { it.folder == folderName },
                                unplayed = { unplayedByShow[it.url] ?: 0 },
                                gridSize = gridSize,
                                onGridSize = settings::setGridSize,
                                bottomInset = bottomInset,
                                onBack = { openFolder = null },
                                onOpenFeed = {
                                    selectedFlight = CoverFlight.take(it.url)
                                    selectedFeedUrl = it.url
                                },
                                onShowActions = { libraryMenu = LibraryMenu.ShowActions(it) },
                                onFolderActions = { libraryMenu = LibraryMenu.FolderActions(folderName) }
                            )

                            Dest.History -> HistoryPage(
                                entries = history,
                                episodeMap = episodeMap,
                                feeds = feeds,
                                downloads = downloads,
                                stats = glassCastApp.stats,
                                playingGuid = currentEpisode?.guid,
                                isPlaying = isPlaying,
                                front = !playerOpen,
                                bottomInset = bottomInset,
                                onBack = { historyOpen = false },
                                onPlay = { episode ->
                                    haptics.play(Haptic.Resume)
                                    player.play(episode, feedStore.feedFor(episode))
                                    playerOpen = true
                                },
                                onOpenShow = {
                                    selectedFlight = CoverFlight.take(it.url)
                                    selectedFeedUrl = it.url
                                },
                                onDownload = { toggleDownload(it) },
                                onTogglePlayed = { togglePlayed(it) },
                                onClear = { glassCastApp.history.clear() }
                            )

                            Dest.Latest -> LatestScreen(
                                feeds = feeds,
                                episodeMap = episodeMap,
                                bottomInset = bottomInset,
                                hidePlayed = hidePlayed,
                                onHidePlayedChange = settings::setHidePlayedInLatest,
                                refreshing = refreshing,
                                onRefresh = { scope.launch { feedStore.refreshAll() } },
                                onPlay = { episode ->
                                    haptics.play(Haptic.Resume)
                                    player.play(episode, feedStore.feedFor(episode))
                                    playerOpen = true
                                },
                                onDownload = { toggleDownload(it) },
                                onTogglePlayed = { togglePlayed(it) },
                                playingGuid = currentEpisode?.guid,
                                isPlaying = isPlaying,
                                downloads = downloads
                            )

                            is Dest.Preview -> {
                                val previewed = d.fetch
                                val alreadyIn = feeds.any { it.url.equals(previewed.feed.url, true) }
                                ShowGlass(previewed.feed.art) { FeedScreen(
                                    feed = previewed.feed,
                                    episodes = previewed.episodes,
                                    sort = orderFor(previewed.feed.url),
                                    onToggleSort = { flipOrder(previewed.feed.url) },
                                    store = feedStore,
                                    refreshing = false,
                                    bottomInset = bottomInset,
                                    subscribed = alreadyIn,
                                    subscribing = addingUrl == previewed.feed.url,
                                    onSubscribe = {
                                        addingUrl = previewed.feed.url
                                        scope.launch {
                                            val reason = feedStore.subscribe(previewed.feed.url)
                                            addingUrl = null
                                            if (reason == null) toast.show(tr("Added to library"), previewed.feed.art, Icons.Outlined.LibraryAddCheck)
                                        }
                                    },
                                    onUnsubscribe = {
                                        feeds.firstOrNull { it.url.equals(previewed.feed.url, true) }?.let { had ->
                                            scope.launch {
                                                feedStore.unsubscribe(had)
                                                toast.show(tr("Removed from library"), had.art, Icons.Outlined.DeleteOutline)
                                            }
                                        }
                                    },
                                    onBack = { preview = null },
                                    onOpenShow = ::openSimilar,
                                    openingUrl = openingSimilar,
                                    hidden = discoverHidden,
                                    onPlay = { episode ->
                                        // Playing does commit — the queue and the
                                        // resume position need somewhere to live.
                                        haptics.play(Haptic.Resume)
                                        scope.launch {
                                            if (!alreadyIn && feedStore.subscribe(previewed.feed.url) == null) {
                                                toast.show(tr("Added to library"), previewed.feed.art, Icons.Outlined.LibraryAddCheck)
                                            }
                                            val stored = feedStore.episodeByGuid(episode.guid) ?: episode
                                            player.play(stored, feedStore.feedFor(stored))
                                            playerOpen = true
                                        }
                                    },
                                    playingGuid = currentEpisode?.guid,
                                    isPlaying = isPlaying
                                ) }
                            }

                            Dest.Downloads -> DownloadsScreen(
                                downloads = downloads,
                                episodeMap = episodeMap,
                                feeds = feeds,
                                bottomInset = bottomInset,
                                playingGuid = currentEpisode?.guid,
                                isPlaying = isPlaying,
                                onPlay = { episode ->
                                    haptics.play(Haptic.Resume)
                                    player.play(episode, feedStore.feedFor(episode))
                                    playerOpen = true
                                },
                                onRemove = { guid -> downloadStore.remove(guid) },
                                keepPlayed = keepPlayed,
                                onKeepPlayed = settings::setKeepPlayed,
                                keepDownloads = keepDownloads,
                                onKeepDownloads = settings::setKeepDownloads
                            )

                            Dest.Discover -> DiscoverScreen(
                                feeds = feeds,
                                store = feedStore,
                                bottomInset = bottomInset,
                                previewingUrl = previewingUrl,
                                dismissed = discoverHidden,
                                onNotInterested = { result ->
                                    settings.hideFromDiscover(result.feedUrl, result.title, result.artworkUrl)
                                    toast.show(
                                        text = tr("You won't see this in Discover again"),
                                        artUrl = result.artworkUrl,
                                        icon = Icons.Outlined.ThumbDown
                                    )
                                },
                                onPreview = { result ->
                                    previewingUrl = result.feedUrl
                                    scope.launch {
                                        val fetched = feedStore.preview(result.feedUrl)
                                        previewingUrl = null
                                        if (fetched != null) {
                                            previewTab = Tab.DISCOVER
                                            preview = fetched
                                        }
                                    }
                                }
                            )

                            Dest.Settings -> SettingsScreen(
                                settings = settings,
                                library = remember(orderedFeeds, unplayedByShow, gridSize, currentEpisode?.guid, currentFeed, isPlaying, waveLine, adaptiveTabBar, folderCovers) {
                                    val episode = currentEpisode
                                    LittleLibrary(
                                        items = libraryItems(orderedFeeds),
                                        unplayed = unplayedByShow,
                                        gridSize = gridSize,
                                        folderCover = { glassCastApp.folderArt.urlFor(it, folderCovers) },
                                        episode = episode,
                                        feed = currentFeed,
                                        isPlaying = isPlaying,
                                        // Where it is as the page opens. It isn't followed: the phones hold still.
                                        progress = if (episode == null || durationMs <= 0) 0.38f else (player.positionMs.value.toFloat() / durationMs).coerceIn(0f, 1f),
                                        waveLine = waveLine,
                                        adaptive = adaptiveTabBar
                                    )
                                },
                                appVersion = updater.currentVersion,
                                onCheckUpdates = {
                                    if (updater.state.value !is com.glasscast.app.update.UpdateState.Available) {
                                        updater.check(manual = true)
                                    }
                                    updateFrom = updateRowAnchor
                                    updateSheetOpen = true
                                },
                                updateAnchor = updateRowAnchor,
                                onOpenOpml = { opmlOpen = true },
                                onOpenSync = { syncOpen = true },
                                syncConnected = syncStatus.connected,
                                bottomInset = bottomInset,
                                onShowTour = { onboarding = true }
                            )

                            Dest.Search -> SearchScreen(
                                store = feedStore,
                                subscribed = feeds,
                                bottomInset = bottomInset,
                                // One spinner for both: from the row's point of
                                // view, fetching to browse and fetching to add
                                // look the same.
                                addingUrl = addingUrl ?: previewingUrl,
                                autoFocus = searchAutoFocus,
                                onAutoFocusHandled = { searchAutoFocus = false },
                                words = searchFor,
                                onWordsTaken = { searchFor = null },
                                onPreviewFeed = { result ->
                                    previewingUrl = result.feedUrl
                                    scope.launch {
                                        previewTab = Tab.SEARCH
                                        preview = feedStore.preview(result.feedUrl)
                                        previewingUrl = null
                                    }
                                },
                                onAdd = { result ->
                                    addingUrl = result.feedUrl
                                    scope.launch {
                                        val reason = feedStore.subscribe(result.feedUrl)
                                        addingUrl = null
                                        if (reason == null) toast.show(tr("Added to library"), result.artworkUrl, Icons.Outlined.LibraryAddCheck)
                                    }
                                },
                                playingResult = playingResult,
                                onPlayEpisode = { found ->
                                    // Playing commits, as it does from a show's page: the
                                    // show is added so the episode's place has a home.
                                    // Then the episode is found in the feed itself, by its
                                    // guid, its audio or, last, its title; if it can't be,
                                    // the show opens instead.
                                    if (playingResult == null) {
                                        playingResult = found.feedUrl + "|" + found.guid
                                        scope.launch {
                                            val known = feedStore.feeds.value.any { it.url.equals(found.feedUrl, true) }
                                            val added = !known && feedStore.subscribe(found.feedUrl) == null
                                            val all = feedStore.episodes.value.values.flatten()
                                            val match = all.firstOrNull { it.guid == found.guid }
                                                ?: all.firstOrNull { found.audioUrl.isNotBlank() && it.audioUrl == found.audioUrl }
                                                ?: all.firstOrNull { it.title.equals(found.title, true) && it.feedUrl.equals(found.feedUrl, true) }
                                            playingResult = null
                                            if (added) toast.show(tr("Added to library"), found.artworkUrl, Icons.Outlined.LibraryAddCheck)
                                            if (match != null) {
                                                player.play(match, feedStore.feedFor(match))
                                                playerOpen = true
                                            } else {
                                                previewTab = Tab.SEARCH
                                                preview = feedStore.preview(found.feedUrl)
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        }
                        }
                        }
                        }


                        }

                        // Chrome floats over the page, outside the haze source.
                        // The blur reaches exactly as high as the chrome: the
                        // bar's strip always, the card only while it's a card,
                        // shrinking with the collapse. It used to stay card-tall
                        // once the card had become the bubble, leaving a band of
                        // frosted page above the bar with nothing in front of it.
                        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val miniVisible = currentEpisode != null && !playerOpen
                        // A cover flying between pages goes under the bar, not across it
                        // (2.6, as GlassBook): the chrome is drawn in the flight's overlay,
                        // one layer up, while the page changes. Not during the player's own
                        // transition, which keeps the chrome under the player.
                        val sharedScope = LocalSharedTransitionScope.current
                        val aboveFlights = if (sharedScope == null) Modifier else with(sharedScope) {
                            Modifier.renderInSharedTransitionScopeOverlay(
                                renderInOverlay = { pageTransition.isRunning && !playerOpen && !overShow },
                                zIndexInOverlay = 1f
                            )
                        }
                        if (liquidLook != null) {
                            // The bar and the mini player are the opposite of what
                            // they're over: dark glass on a light page, pale on a
                            // dark one. Adaptive tab bar goes by the page under
                            // them (a show's dark cover turns them pale) rather
                            // than by the app's light or dark.
                            val liquidBarDark = !(if (adaptiveTabBar) liquidPageDark else liquidLook.dark)
                            LiquidChromeHost(
                                hazeState = hazeState,
                                backdrop = liquidBackdrop,
                                navInset = navInset,
                                hasAccessory = currentEpisode != null,
                                minimize = liquidMinimize,
                                minimized = chromeCollapsed && currentEpisode != null,
                                dark = liquidBarDark,
                                tab = tab,
                                onSelect = { selectTab(it) },
                                accessory = {
                                    currentEpisode?.let { episode ->
                                        AnimatedVisibility(
                                            visible = !playerOpen,
                                            enter = if (minimizing) fadeIn(tween(180), initialAlpha = 1f) else fadeIn(tween(180)),
                                            // (Pulled up, it stays until the card that comes up over it is all there.)
                                            exit = fadeOut(tween(140, delayMillis = if (lift.opening) 90 else 0))
                                        ) {
                                            CompositionLocalProvider(LocalPlayerScope provides this) {
                                                WithPosition(player) { positionMs ->
                                                    com.glasscast.app.ui.liquid.LiquidAccessory(
                                                        episode = episode,
                                                        feed = currentFeed,
                                                        isPlaying = isPlaying,
                                                        positionMs = positionMs,
                                                        durationMs = durationMs,
                                                        minimize = liquidMinimize,
                                                        dark = liquidBarDark,
                                                        onPlayPause = player::togglePlayPause,
                                                        waveLine = waveLine,
                                                        loading = buffering,
                                                        onOpen = { playerOpen = true }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter).then(aboveFlights)
                            )
                        } else {
                        BottomGlassFade(
                            hazeState = hazeState,
                            pageColor = MaterialTheme.colorScheme.background,
                            height = {
                                val card = if (miniVisible) MiniPlayerHeight * (1f - collapseAnim.value.coerceIn(0f, 1f)) else 0.dp
                                navInset + TabBarStripHeight + card
                            },
                            modifier = Modifier.align(Alignment.BottomCenter).chromeBehindPlayer(LocalConfiguration.current.screenHeightDp.dp)
                        )

                        // On a tablet the mini player and tab bar stop at 640dp,
                        // centered, rather than spanning the screen. The bubble
                        // is placed from the bar's bounds in root coordinates,
                        // so it follows.
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .then(aboveFlights)
                        ) {
                            val collapsed = chromeCollapsed && currentEpisode != null

                            // One element, card ⇄ bubble (see MiniPlayer). It only
                            // fades for the player opening and closing; the
                            // collapse itself is its own morph, not a transition.
                            currentEpisode?.let { episode ->
                                AnimatedVisibility(
                                    visible = !playerOpen,
                                    // Under the shrinking player, already in place (see minimizing).
                                    enter = if (minimizing) fadeIn(tween(180), initialAlpha = 1f) else fadeIn(tween(180)),
                                    // (Pulled up, it stays until the card that comes up over it is all there.)
                                    exit = fadeOut(tween(140, delayMillis = if (lift.opening) 90 else 0))
                                ) {
                                    CompositionLocalProvider(LocalPlayerScope provides this) {
                                    WithPosition(player) { positionMs ->
                                    MiniPlayer(
                                        episode = episode,
                                        feed = currentFeed,
                                        isPlaying = isPlaying,
                                        positionMs = positionMs,
                                        durationMs = durationMs,
                                        collapse = collapseAnim,
                                        collapsed = collapsed,
                                        pale = chromeMix,
                                        waveLine = waveLine,
                                        loading = buffering,
                                        barBounds = { barBounds },
                                        onPlayPause = player::togglePlayPause,
                                        onOpen = { playerOpen = true },
                                        // The card takes every touch that lands on
                                        // it, gaps included, so nothing behind it
                                        // opens. As the bubble it takes none: the
                                        // page above the bar is there to be touched.
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (!collapsed) Modifier.pointerInput(Unit) {} else Modifier)
                                    )
                                    }
                                    }
                                }
                            }

                            // The bar's whole strip takes its own touches, the
                            // gutters and the gesture area below it included: a
                            // tap just beside the pill used to open whatever tile
                            // was behind it. A node with pointer input stops the
                            // siblings under it from being hit at all.
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {}
                                    .navigationBarsPadding(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassTabBar(
                                compact = collapsed,
                                modifier = Modifier
                                    .weight(1f)
                                    .onGloballyPositioned { coordinates ->
                                        val bounds = coordinates.boundsInRoot()
                                        // Left too: rotating or resizing a tablet window moves
                                        // the bar sideways. (Never width — the bar animates its
                                        // width while collapsing, and must not write state per
                                        // frame.)
                                        if (bounds.top != barBounds?.top || bounds.height != barBounds?.height || bounds.left != barBounds?.left) {
                                            barBounds = bounds
                                        }
                                    },
                                // The 2.0 glyphs, in every look (see LiquidIcons).
                                tabs = listOf(
                                    GlassTab(tr("Library"), com.glasscast.app.ui.liquid.LiquidIcons.Library),
                                    GlassTab(tr("Latest"), com.glasscast.app.ui.liquid.LiquidIcons.Latest),
                                    GlassTab(tr("Downloads"), com.glasscast.app.ui.liquid.LiquidIcons.Downloads),
                                    GlassTab(tr("Discover"), com.glasscast.app.ui.liquid.LiquidIcons.Discover),
                                    GlassTab(tr("Search"), com.glasscast.app.ui.liquid.LiquidIcons.Search),
                                    GlassTab(tr("Settings"), com.glasscast.app.ui.liquid.LiquidIcons.Settings)
                                ),
                                selectedIndex = tab.ordinal,
                                // Dark. With Adaptive tab bar on
                                // (Settings > Appearance) it follows the mini
                                // player to its pale version over a dark page.
                                tint = {
                                    if (adaptiveTabBar) androidx.compose.ui.graphics.lerp(chromeTint.value, chromeTintPale.value, chromeMix.value)
                                    else chromeTint.value
                                },
                                content = {
                                    if (adaptiveTabBar) androidx.compose.ui.graphics.lerp(BarContentLight, ChromeInk, chromeMix.value)
                                    else BarContentLight
                                },
                                hazeState = hazeState,
                                onTabSelected = { index -> selectTab(Tab.entries[index]) }
                            )

                                // The room the bar gives up for the bubble: its width
                                // follows the collapse, measured each frame — the
                                // bar narrows with it, nothing recomposes. The
                                // bubble itself is drawn by MiniPlayer; this is
                                // what you tap.
                                if (currentEpisode != null) {
                                    val slotWidth = with(androidx.compose.ui.platform.LocalDensity.current) {
                                        (58.dp + GlassGutter).toPx()
                                    }
                                    val slotHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
                                        58.dp.roundToPx()
                                    }
                                    Box(
                                        Modifier
                                            .layout { measurable, _ ->
                                                val w = (slotWidth * collapseAnim.value.coerceIn(0f, 1f))
                                                    .roundToInt().coerceAtLeast(0)
                                                val placeable = measurable.measure(
                                                    androidx.compose.ui.unit.Constraints.fixed(w, slotHeight)
                                                )
                                                layout(w, slotHeight) { placeable.place(0, 0) }
                                            }
                                            .then(
                                                if (collapsed && !playerOpen) {
                                                    Modifier.clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) {
                                                        haptics.play(Haptic.Expand)
                                                        playerOpen = true
                                                    }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                }
                            }
                        }
                        }

                        UpdateBanner(
                            release = updateBanner,
                            visible = !playerOpen && !updateSheetOpen,
                            onOpen = {
                                updateFrom = updateBannerAnchor
                                updateSheetOpen = true
                            },
                            anchor = updateBannerAnchor,
                            onDismiss = { updater.dismissBanner() },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 10.dp)
                        )
                    }

                    /*
                     * Upright, the player grows out of the mini player and
                     * closes back on it as a card, its cover inside it (see
                     * PlayerScreen's Minimize), so it's there at once and the
                     * card does the rest. Beside the controls it fades in
                     * behind a cover that flies: the mini player's artwork and
                     * the full player's share a key there.
                     */
                    val playerMorphs = LocalConfiguration.current.let {
                        !playerSideBySide(it.screenWidthDp.toFloat(), it.screenHeightDp.toFloat())
                    }
                    AnimatedVisibility(
                        visible = playerOpen && currentEpisode != null,
                        enter = if (overShow) fadeIn(tween(SHOW_FADE_MS)) else if (playerMorphs) EnterTransition.None else fadeIn(tween(240)),
                        // Shrinking into the mini player, it holds until it
                        // has all but landed, then fades away over it.
                        exit = if (minimizing) fadeOut(tween(440, easing = MinimizeFade)) else fadeOut(tween(if (overShow) SHOW_FADE_MS else 200))
                    ) {
                        CompositionLocalProvider(LocalPlayerScope provides this) {
                        currentEpisode?.let { episode ->
                            WithPosition(player) { positionMs ->
                            PlayerGlass(episode.art(currentFeed)) {
                            PlayerScreen(
                                artKey = MiniArtKey,
                                episode = episode,
                                feed = currentFeed,
                                isPlaying = isPlaying,
                                buffering = buffering,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                speed = speed,
                                onPlayPause = player::togglePlayPause,
                                onSeekTo = player::seekTo,
                                onSeekBy = player::seekBy,
                                skipSeconds = skipSeconds,
                                onSpeedChange = player::setSpeed,
                                upNextCount = upNext.size + keepLine.size,
                                upNext = upNext,
                                keepLine = keepLine,
                                onPlayEpisode = { player.play(it, feedStore.feedFor(it)) },
                                feedFor = { feedStore.feedFor(it) },
                                onPlayFromUpNext = player::playFromUpNext,
                                onRemoveFromQueue = { player.removeFromQueue(it.guid) },
                                onClearQueue = player::clearUpNext,
                                onRestartEpisode = player::restartEpisode,
                                onSkipNext = {
                                    // Past the last queued episode, Next goes where keep playing would.
                                    val then = keepLine.firstOrNull()
                                    if (upNext.isEmpty() && then != null) player.play(then, feedStore.feedFor(then))
                                    else player.skipToNext()
                                },
                                onHoldFast = player::holdFast,
                                onMoveInQueue = player::moveInUpNext,
                                onDropFromLine = { settings.skipInKeepPlaying(it.guid) },
                                onQueue = { player.addToQueue(it, feedStore.feedFor(it)) },
                                heard = heardLately,
                                shakeToRestart = shakeToRestart,
                                skipSilence = skipSilence,
                                voiceBoost = voiceBoost,
                                onSkipSilenceChange = settings::setSkipSilence,
                                onVoiceBoostChange = settings::setVoiceBoost,
                                skipAds = skipAds,
                                onSkipAdsChange = settings::setSkipAds,
                                skipIntros = skipIntros,
                                onSkipIntrosChange = settings::setSkipIntros,
                                onShakeToggle = settings::setShakeToRestart,
                                onCollapse = { playerOpen = false },
                                onMinimize = {
                                    minimizing = true
                                    playerOpen = false
                                },
                                lift = lift,
                                fading = overShow,
                                bookmarks = remember(allBookmarks, episode.guid) {
                                    allBookmarks.filter { it.guid == episode.guid }.sortedBy { it.positionMs }
                                },
                                onAddBookmark = { bookmarkStore.add(episode.guid, player.positionMs.value).id },
                                onBookmarkMemo = bookmarkStore::setMemo,
                                onRemoveBookmark = bookmarkStore::remove,
                                onOpenShow = {
                                    feedStore.feedFor(episode)?.let { openPlayingShow(it) }
                                },
                                download = downloads[episode.guid],
                                downloads = downloads,
                                onDownload = { ep ->
                                    // Up Next, swiped right (2.6): the episode menu's Download, and its toast.
                                    val show = feedStore.feedFor(ep)
                                    downloadStore.start(ep, show)
                                    toast.show(
                                        text = tr("Downloading"),
                                        artUrl = ep.art(show),
                                        icon = com.glasscast.app.ui.liquid.LiquidIcons.Downloads
                                    )
                                },
                                waveLine = waveLine,
                                simplePlayer = simplePlayer,
                                fullCover = fullCover,
                                keepPlaying = keepPlaying,
                                onKeepPlaying = settings::setKeepPlaying,
                                shuffleShow = shuffleShow,
                                onShuffleShow = settings::setShuffleShow
                            )
                            }
                            }
                        }
                        }
                    }
                                    }
                    }
                }

            // At the top, clear of the mini player: a confirmation about the
            // queue shouldn't cover the thing it's about. Over the player too
            // (2.3): it was drawn under it, so "Ad skipped", which mostly
            // happens while the player is open, was never seen there.
            ToastHost(
                state = toast,
                // The page's glass only where the page is what's behind it.
                backdrop = if (liquidLook != null && !playerOpen) liquidBackdrop else null,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // The welcome tour, over the app and under the splash, so the splash
            // fades away onto it.
            AnimatedVisibility(
                visible = onboarding,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(260))
            ) {
                Onboarding(
                    onDone = {
                        onboarding = false
                        settings.setOnboarded(true)
                    },
                    onFindShows = {
                        onboarding = false
                        settings.setOnboarded(true)
                        tab = Tab.SEARCH
                        searchAutoFocus = true
                    },
                    // The import sheet opens over the tour, which waits under it.
                    onImport = { opmlOpen = true }
                )
            }

            // Last, so it's drawn over the app that's already composed under it.
            if (!splashDone) {
                SplashScreen(
                    clock = launchClock,
                    onOpening = { opened = true },
                    onFinished = { splashDone = true }
                )
                LaunchedEffect(Unit) { app.splashPlayed = true }
            }
        }

        if (syncOpen) {
            SyncSheet(sync = gpodder, onDismiss = { syncOpen = false })
        }

        UpdateTray(
            updater = updater,
            expanded = updateSheetOpen,
            anchor = updateFrom,
            onDismiss = { updateSheetOpen = false }
        )

        if (news) GlassTvNews(onDismiss = { news = false })

        // A shared OPML opens this by itself — arriving from another app's share
        // sheet should land on the import, not on the library.
        if (opmlOpen || (pendingOpml != null && opened)) {
            OpmlSheet(
                store = feedStore,
                pendingUri = pendingOpml,
                onDismiss = {
                    opmlOpen = false
                    onOpmlHandled()
                }
            )
        }

        LibraryMenuSheet(
            menu = libraryMenu,
            onMenu = { libraryMenu = it },
            store = feedStore,
            feeds = feeds,
            onRenamed = { from, to -> if (openFolder == from) openFolder = to },
            onUngrouped = { name -> if (openFolder == name) openFolder = null },
            art = glassCastApp.folderArt
        )

        heardEpisode?.let { episode ->
            val feed = feedStore.feedFor(episode)
            HeardBeforeSheet(
                episode = episode,
                artUrl = episode.art(feed),
                showTitle = feed?.title.orEmpty(),
                heardAt = heardBefore[episode.guid] ?: 0L,
                onMarkPlayed = {
                    feedStore.setPlayed(episode, true)
                    toast.show(
                        text = tr("Marked as played"),
                        artUrl = episode.art(feed),
                        icon = Icons.Filled.Done
                    )
                },
                onNotSame = { settings.markNotHeardBefore(episode.guid) },
                onDismiss = { heardEpisode = null }
            )
        }
    }

    BackHandler(enabled = playerOpen) { playerOpen = false }
    BackHandler(enabled = !playerOpen && selectedFeedUrl == null && openFolder != null && tab == Tab.LIBRARY) {
        openFolder = null
    }
    BackHandler(enabled = !playerOpen && selectedFeedUrl == null && historyOpen && tab == Tab.LIBRARY) { historyOpen = false }
    BackHandler(enabled = !playerOpen && selectedFeedUrl != null && tab == Tab.LIBRARY) { leaveShow() }
    val inPreview = preview != null && tab == previewTab
    BackHandler(enabled = !playerOpen && inPreview) { preview = null }
    BackHandler(
        enabled = !playerOpen && !inPreview && tab != Tab.LIBRARY
    ) { tab = Tab.LIBRARY }
}

/**
 * A recomposition boundary around the playback position. Whatever is inside
 * the lambda re-runs on each position tick; the caller does not.
 */
@Composable
private fun WithPosition(
    player: com.glasscast.app.player.PlayerConnection,
    content: @Composable (Long) -> Unit
) {
    val position by player.positionMs.collectAsStateWithLifecycle()
    content(position)
}

/**
 * Liquid Glass's chrome over the page (see LiquidChrome): the tab capsule
 * with every tab in it, Search included, and the mini player riding above it,
 * all glass that refracts the page ([backdrop]). Under them the same
 * progressive blur as the other looks, reaching as high as the chrome does
 * as it minimizes, so the page softens on its way under it.
 */
@Composable
private fun LiquidChromeHost(
    hazeState: HazeState,
    backdrop: com.glasscast.app.ui.liquid.LiquidBackdrop,
    navInset: androidx.compose.ui.unit.Dp,
    hasAccessory: Boolean,
    minimize: androidx.compose.runtime.State<Float>,
    minimized: Boolean,
    dark: Boolean,
    tab: Tab,
    onSelect: (Tab) -> Unit,
    accessory: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth().chromeBehindPlayer(LocalConfiguration.current.screenHeightDp.dp)) {
        BottomGlassFade(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            height = {
                val m = minimize.value.coerceIn(0f, 1f)
                val full = com.glasscast.app.ui.liquid.liquidChromeHeight(hasAccessory)
                val low = com.glasscast.app.ui.liquid.LiquidChromeMinimizedHeight
                navInset + 8.dp + full + (low - full) * m + 12.dp
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        CompositionLocalProvider(com.glasscast.app.ui.liquid.LocalLiquidBackdrop provides backdrop) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                // Tab order matches Tab's, so a tab's index is its ordinal.
                com.glasscast.app.ui.liquid.LiquidChrome(
                    tabs = listOf(
                        GlassTab(tr("Library"), com.glasscast.app.ui.liquid.LiquidIcons.Library),
                        GlassTab(tr("Latest"), com.glasscast.app.ui.liquid.LiquidIcons.Latest),
                        GlassTab(tr("Downloads"), com.glasscast.app.ui.liquid.LiquidIcons.Downloads),
                        GlassTab(tr("Discover"), com.glasscast.app.ui.liquid.LiquidIcons.Discover),
                        GlassTab(tr("Search"), com.glasscast.app.ui.liquid.LiquidIcons.Search),
                        GlassTab(tr("Settings"), com.glasscast.app.ui.liquid.LiquidIcons.Settings)
                    ),
                    selected = tab.ordinal,
                    onSelect = { onSelect(Tab.entries[it]) },
                    minimize = minimize,
                    minimized = minimized,
                    dark = dark,
                    hasAccessory = hasAccessory,
                    accessory = accessory
                )
                // The gesture area and the margin under the chrome are its
                // too (see the Original bar).
                Box(
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {}
                        .navigationBarsPadding()
                        .height(8.dp)
                )
            }
        }
    }
}

/**
 * Material Glass on a show's page is the show's: the same tones the player
 * takes from a cover, so the bar buttons, pills and cards belong to the page
 * they're on rather than to whatever is playing.
 */
@Composable
private fun ShowGlass(artUrl: String, content: @Composable () -> Unit) {
    val look = com.glasscast.app.ui.liquid.LocalLiquid.current
    if (look == null || artUrl.isBlank()) {
        content()
        return
    }
    val cover = rememberArtworkColors(artUrl).first
    val own = remember(look.dark, cover.meshAccent, cover.foot) {
        com.glasscast.app.ui.liquid.coverTokens(look.dark, cover.meshAccent, cover.foot)
    }
    CompositionLocalProvider(com.glasscast.app.ui.liquid.LocalLiquid provides own, content = content)
}

/** The pages as they were under the player, when [show]'s page was opened from it. */
private class UnderPlayer(
    val show: String,
    val tab: Tab,
    val feed: String?,
    val flight: String?,
    val folder: String?,
    val history: Boolean,
    val preview: FeedFetch?,
    val previewTab: Tab
)

/** How long the player takes to turn into its show's page, and back. */
private const val SHOW_FADE_MS = 360

/** The cover goes to [to] while the player fades. */
private suspend fun CoverBetween.go(to: Float) =
    androidx.compose.animation.core.animate(at.floatValue, to, animationSpec = tween(SHOW_FADE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> at.floatValue = v }

/** The bubble taking what's landed in it: it gives with a push, and comes back. */
private suspend fun Animatable<Float, androidx.compose.animation.core.AnimationVector1D>.bounce() {
    animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 420f, visibilityThreshold = Motion.FINE), initialVelocity = 2.4f)
}

/** How long the player takes to be small enough for the bubble to feel it. */
private const val BUBBLE_CATCH_MS = 230L

/** How much of keep playing's line Up Next shows. */
private const val KEEP_LINE_SHOWN = 40

/**
 * The player in Material Glass is its cover's all through, whatever the rest
 * of the app is colored by: its buttons, its menu, the pages in its panel and
 * the sheets it opens. (With Dynamic Color off they were the app's own color
 * inside a player that wasn't.)
 */
@Composable
internal fun PlayerGlass(artUrl: String, content: @Composable () -> Unit) {
    val look = com.glasscast.app.ui.liquid.LocalLiquid.current
    if (look == null) {
        content()
        return
    }
    val cover = rememberArtworkColors(artUrl).first
    val own = remember(look.dark, cover.meshAccent, cover.foot) {
        com.glasscast.app.ui.liquid.coverTokens(look.dark, cover.meshAccent, cover.foot, player = true)
    }
    CompositionLocalProvider(com.glasscast.app.ui.liquid.LocalLiquid provides own) {
        FeltTheme(
            colorScheme = remember(own) { com.glasscast.app.ui.liquid.liquidScheme(own) },
            content = content
        )
    }
}
