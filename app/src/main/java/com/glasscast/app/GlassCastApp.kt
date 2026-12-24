package com.glasscast.app

import kotlinx.coroutines.launch

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.StrictMode
import android.util.Log
import com.glasscast.app.data.CrashLog
import com.glasscast.app.data.FeedStore
import com.glasscast.app.data.GOOGLE_SIGN_IN
import com.glasscast.app.data.ImageStore
import com.glasscast.app.data.QueueStore
import com.glasscast.app.data.Settings
import com.glasscast.app.player.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Owns the stores. No Hilt — with four singletons a constructed graph costs
 * more than it saves.
 */
class GlassCastApp : Application() {

    lateinit var feedStore: FeedStore
        private set
    lateinit var imageStore: ImageStore
        private set
    lateinit var settings: Settings
        private set
    lateinit var queueStore: QueueStore
        private set
    lateinit var player: PlayerConnection
        private set
    lateinit var updates: com.glasscast.app.update.AppUpdater
        private set
    lateinit var downloads: com.glasscast.app.data.Downloads
        private set
    lateinit var gpodder: com.glasscast.app.data.GPodderSync
        private set
    lateinit var bookmarks: com.glasscast.app.data.BookmarkStore
        private set
    /** What's been listened to, most recent first (Library > History). */
    lateinit var history: com.glasscast.app.data.ListenHistory
        private set

    /** Listening time by day, for History's card (2.1). */
    lateinit var stats: com.glasscast.app.data.ListenStats
        private set
    lateinit var autoDownload: com.glasscast.app.data.AutoDownload

    /** Deletes downloads by themselves, as Settings › Downloads chooses (2.3). */
    lateinit var downloadCleanup: com.glasscast.app.data.DownloadCleanup
        private set

    /** Folders' own covers (2.1), kept by folder name and carried in the library document. */
    val folderArt by lazy { com.glasscast.app.data.FolderArt(this) }

    /** Covers chosen for shows in place of their own (2.7.5). They follow the Google account: a change here is sent along soon. */
    val showArt by lazy { com.glasscast.app.data.ShowArt(this).also { it.onChanged = { account.syncChanged() } } }

    /** Skip ads (2.2): downloaded episodes' fingerprints and the ads found in them. */
    val adPrints by lazy { com.glasscast.app.data.AdPrints(this) }

    /** Transcription API keys, encrypted with a Keystore key that stays on this phone (2.5). */
    // Keys follow the Google account (2.5): a change here is sent along soon.
    val secrets by lazy { com.glasscast.app.data.SecretStore(this).also { it.onChanged = { account.syncForKeys(changed = true) } } }

    /** Transcripts (2.5): the feed's own, kept ones, and ones made with the listener's key. */
    val transcripts by lazy { com.glasscast.app.data.Transcripts(this) }

    /** The weather, for the background that follows it (2.7). Asks for nothing until that's the one on. */
    val weather by lazy { com.glasscast.app.data.WeatherStore(this, settings) }

    /** Backups: the document, files, restoring (data/Backup.kt). */
    val backup by lazy { com.glasscast.app.data.BackupManager(this) }

    /** Sign in with Google, and the library sync that comes with it (data/GoogleAccount.kt). */
    val account by lazy { com.glasscast.app.data.GoogleAccount(this) }

    /** Set when the app is opened by a shared or opened OPML file. */
    val pendingOpml = MutableStateFlow<android.net.Uri?>(null)

    /** A show to open, from tapping a new-episode notification. */
    val pendingOpenFeed = MutableStateFlow<String?>(null)

    /** A launcher shortcut or the widget's card, to act on (see Shortcuts). */
    val pendingShortcut = MutableStateFlow<String?>(null)

    /**
     * The launch animation plays once per process. Without this it lived in
     * the activity's composition, so every recreation (a split-screen resize,
     * a display-size change) played it again from the start.
     */
    var splashPlayed = false

    /** Put over an older GlassCast, rather than installed for the first time. */
    val updated: Boolean by lazy {
        runCatching { packageManager.getPackageInfo(packageName, 0).let { it.lastUpdateTime > it.firstInstallTime } }.getOrDefault(false)
    }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /*
     * The crash log goes in here rather than in onCreate: the app's content
     * providers (WorkManager's start-up, the profile installer, the artwork
     * provider) are created between the two, and a failure there would
     * otherwise go unrecorded.
     */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        CrashLog.install(this)
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) watchMainThread()
    }

    override fun onCreate() {
        super.onCreate()
        feedStore = FeedStore(this)
        imageStore = ImageStore(this)
        settings = Settings(this)
        com.glasscast.app.data.StoreRegion.attach(this, settings)
        followGlassFinish()
        queueStore = QueueStore(this)
        downloads = com.glasscast.app.data.Downloads(this)
        player = PlayerConnection(this, feedStore, queueStore, downloads)
        updates = com.glasscast.app.update.AppUpdater(this)
        gpodder = com.glasscast.app.data.GPodderSync(this, feedStore)
        bookmarks = com.glasscast.app.data.BookmarkStore(this)
        history = com.glasscast.app.data.ListenHistory(this)
        stats = com.glasscast.app.data.ListenStats(this)
        // Its index is read off the main thread now, before Library asks for it.
        folderArt.covers
        showArt.covers
        // The first run with history starts it from what's part way through.
        background.launch {
            feedStore.awaitLoaded()
            history.seedIfNew {
                val shows = feedStore.feeds.value.associateBy { it.url }
                feedStore.inProgress(60).map {
                    com.glasscast.app.data.HistoryEntry(it.guid, it.feedUrl, shows[it.feedUrl]?.lastPlayedAt ?: 0L, it.title, it.durationMs)
                }
            }
        }
        autoDownload = com.glasscast.app.data.AutoDownload(this, feedStore, downloads, settings)
        settings.alsoWantsBackground = { GOOGLE_SIGN_IN && account.state.value.signedIn }
        downloadCleanup = com.glasscast.app.data.DownloadCleanup(this, downloads, feedStore, history, settings, queueStore) {
            player.currentEpisode.value?.guid
        }
        feedStore.onRefreshed = {
            background.launch {
                autoDownload.run()
                runCatching { downloadCleanup.run() }
            }
        }
        // Run again whenever what it goes by changes: an episode downloaded
        // becomes played, the downloads or the setting change, or the episode
        // playing moves on (a finished one can go once it isn't playing).
        background.launch {
            feedStore.awaitLoaded()
            kotlinx.coroutines.flow.combine(
                feedStore.episodes,
                downloads.entries,
                settings.keepPlayed,
                settings.keepDownloads,
                player.currentEpisode
            ) { _, entries, keepPlayed, keepAny, current ->
                val playedHere = entries.values
                    .filter { it.state == com.glasscast.app.data.DownloadState.DONE && feedStore.episodeByGuid(it.guid)?.effectivelyPlayed == true }
                    .mapTo(HashSet()) { it.guid }
                listOf(playedHere, entries.keys, keepPlayed, keepAny, current?.guid)
            }
                .distinctUntilChanged()
                .collect { runCatching { downloadCleanup.run() } }
        }
        wireSync()
        wireSkipAds()
        // Transcripts made here that the shared pool doesn't have yet (2.5) go to it once.
        background.launch {
            feedStore.awaitLoaded()
            runCatching { transcripts.shareBacklog() }
        }

        // The channel exists from the start so it appears in system settings
        // even before the first notification.
        com.glasscast.app.background.NewEpisodeNotifier.ensureChannel(this)

        background.launch {
            CrashLog.load(this@GlassCastApp)
            com.glasscast.app.ui.Haptics.warm(this@GlassCastApp)
            // (Re)scheduled on every launch, which is idempotent and survives
            // app updates. Off the main thread: WorkManager opens its database.
            com.glasscast.app.background.BackgroundRefresh.apply(
                this@GlassCastApp, settings.backgroundRefreshWanted
            )
        }
        // Cast starts with the playback service, off the main thread
        // (player/CastSupport).
    }

    /**
     * Skip ads (2.2): downloaded episodes are fingerprinted in the background
     * while it's on: all of them when it's turned on, and each new one as its
     * download finishes. Turning it off stops a pass that's running; what's
     * been learned stays for next time.
     */
    private fun wireSkipAds() {
        background.launch {
            kotlinx.coroutines.flow.combine(
                settings.skipAds,
                // Intros and outros (2.6) come from the same fingerprints.
                settings.skipIntros,
                downloads.entries.map { all ->
                    all.values.filter { it.state == com.glasscast.app.data.DownloadState.DONE }.map { it.guid }.toSet()
                }.distinctUntilChanged()
            ) { ads, intros, done -> (ads || intros) to done }.collect { (on, done) ->
                if (!on) {
                    com.glasscast.app.background.AdPrintWorker.cancel(this@GlassCastApp)
                } else if (done.isNotEmpty()) {
                    // A pass with nothing new to read only reads its index.
                    com.glasscast.app.background.AdPrintWorker.enqueue(this@GlassCastApp)
                }
            }
        }
    }

    /**
     * The Glass look's finish (Frosted or Liquid) for every piece of glass
     * (GlassFinish), on the phone and the TV: set before the first frame,
     * then kept in step with the setting.
     *
     * It used to be set by a SideEffect in each activity that read the
     * setting only inside the effect. An effect's reads aren't watched, so
     * changing the setting never re-ran it: the finish stayed as it was when
     * the app opened, and switching Frosted and Liquid changed nothing until
     * the app was restarted (2.0's fifth and sixth rounds).
     */
    private fun followGlassFinish() {
        com.glasscast.app.ui.liquid.GlassFinish.liquid = settings.glassLiquid.value
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            settings.glassLiquid.collect { com.glasscast.app.ui.liquid.GlassFinish.liquid = it }
        }
    }

    /**
     * gPodder sync's hooks: follows and unfollows, episodes marked played, and
     * pauses go into its outbox; it syncs once at launch (and again from the
     * background refresh). With no account set up, every hook is a no-op.
     */
    private fun wireSync() {
        val sync = gpodder
        feedStore.onSubscriptionChanged = { url, added ->
            sync.recordSubscription(url, added)
            // An unfollowed show stops downloading; following it again starts fresh.
            if (!added) settings.setAutoDownload(url, false)
            // When, for the Google account's sync: the latest of following and
            // unfollowing wins across phones.
            account.recordFollow(url, added)
        }
        bookmarks.onRemoved = { id -> account.recordBookmarkDeleted(id) }
        feedStore.onMarkedPlayed = { ep, played ->
            val total = ep.durationMs.coerceAtLeast(1_000L)
            sync.recordPlay(ep, 0L, if (played) total else 0L, total)
        }
        player.onPaused = { ep, started, position, duration -> sync.recordPlay(ep, started, position, duration) }
        sync.playingGuid = { player.currentEpisode.value?.guid }
        background.launch {
            sync.sync()
        }
    }

    /**
     * Debug builds only: log every disk read, disk write, network call and
     * custom slow call made on the main thread, under "GlassCastStrict".
     * `adb logcat -s GlassCastStrict` during a cold start lists exactly what
     * the main thread did before the first frame.
     */
    private fun watchMainThread() {
        val policy = StrictMode.ThreadPolicy.Builder()
            .detectDiskReads()
            .detectDiskWrites()
            .detectNetwork()
            .detectCustomSlowCalls()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            policy.penaltyListener(java.util.concurrent.Executors.newSingleThreadExecutor()) { violation ->
                Log.w(STRICT_TAG, violation.javaClass.simpleName, violation)
            }
        } else {
            policy.penaltyLog()
        }
        StrictMode.setThreadPolicy(policy.build())
    }

    private companion object {
        const val STRICT_TAG = "GlassCastStrict"
    }
}
