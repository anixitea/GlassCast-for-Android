package com.glasscast.app.data

import com.glasscast.app.ui.tr
import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Subscriptions and episodes.
 *
 * **Storage: one file per show, written only when that show changes.**
 *
 * This used to be a single JSON blob in SharedPreferences, and it crashed the
 * app out of memory. Three things compounded:
 *
 *  - every save serialized the *whole library* — every episode's full HTML
 *    show notes — into one string of tens of megabytes;
 *  - SharedPreferences keeps its entire contents in memory for the life of the
 *    process, so a second full copy sat on the heap permanently;
 *  - position saves fire every few seconds during playback, each launched
 *    separately, so two or three of those giant strings could be building at
 *    once. A full refresh saved the whole library once per show.
 *
 * Now each show's episodes live in their own file, plus one small file listing
 * the shows. A change marks only what it touched as dirty; a burst of changes
 * is coalesced into one write about a second later, under a lock, so writes
 * never overlap. Files are streamed out an episode at a time — no giant string
 * is ever built — and written through AtomicFile, so a process killed mid-save
 * leaves the previous copy intact rather than a truncated one.
 *
 * The interface is unchanged: everything the UI needs is a StateFlow or a
 * suspend function, and nothing leaks the storage shape. Room remains the
 * eventual home; this fixes the crash without that rewrite.
 */
class FeedStore(context: Context) {

    private val prefs = context.getSharedPreferences("glasscast_feeds", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _feeds = MutableStateFlow<List<Feed>>(emptyList())
    val feeds: StateFlow<List<Feed>> = _feeds.asStateFlow()

    /** Keyed by feed URL. */
    private val _episodes = MutableStateFlow<Map<String, List<Episode>>>(emptyMap())
    val episodes: StateFlow<Map<String, List<Episode>>> = _episodes.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()

    private val libraryDir = File(context.filesDir, "library").apply { mkdirs() }
    private val episodeDir = File(libraryDir, "episodes").apply { mkdirs() }
    private val feedsFile = AtomicFile(File(libraryDir, "feeds.json"))

    private val writeLock = Mutex()
    private val dirtyEpisodes: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val removedFeeds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile private var feedsDirty = false
    /** Conflated: any number of changes before the writer wakes become one write. */
    private val writeRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            load()
            loaded.complete(Unit)
        }
        scope.launch {
            for (request in writeRequests) {
                delay(900)
                runCatching { writeDirty() }
            }
        }
    }

    private fun markFeedsDirty() {
        feedsDirty = true
        writeRequests.trySend(Unit)
    }

    private fun markEpisodesDirty(feedUrl: String) {
        dirtyEpisodes += feedUrl
        writeRequests.trySend(Unit)
    }

    private fun markRemoved(feedUrl: String) {
        dirtyEpisodes -= feedUrl
        removedFeeds += feedUrl
        markFeedsDirty()
    }

    /**
     * Suspends until the library has been read from disk.
     *
     * The load is asynchronous, and a background job can start the process
     * cold: without waiting, it would refresh an empty library, find nothing,
     * and notify about nothing.
     */
    suspend fun awaitLoaded() = loaded.await()

    /**
     * Write anything pending now, rather than after the coalescing delay.
     *
     * For the background job: its process can be killed the moment it reports
     * success, so it can't rely on a write scheduled for a second later.
     */
    suspend fun flushNow() = writeDirty()

    private suspend fun writeDirty() = writeLock.withLock {
        if (feedsDirty) {
            feedsDirty = false
            writeArray(feedsFile, _feeds.value) { it.toJson() }
        }
        val urls = dirtyEpisodes.toList()
        dirtyEpisodes.removeAll(urls.toSet())
        urls.forEach { url ->
            _episodes.value[url]?.let { list -> writeArray(episodesFile(url), list) { it.toJson() } }
        }
        val gone = removedFeeds.toList()
        removedFeeds.removeAll(gone.toSet())
        gone.forEach { url -> runCatching { episodesFile(url).delete() } }
    }

    /**
     * Streamed: one item's JSON at a time into a buffered writer. The largest
     * string ever built is a single episode, not the whole show.
     */
    private fun <T> writeArray(file: AtomicFile, items: List<T>, toJson: (T) -> JSONObject) {
        val out = runCatching { file.startWrite() }.getOrNull() ?: return
        try {
            val writer = OutputStreamWriter(out, Charsets.UTF_8).buffered()
            writer.write("[")
            items.forEachIndexed { i, item ->
                if (i > 0) writer.write(",")
                writer.write(toJson(item).toString())
            }
            writer.write("]")
            writer.flush()
            file.finishWrite(out)
        } catch (t: Throwable) {
            file.failWrite(out)
        }
    }

    private fun readArray(file: AtomicFile): JSONArray? =
        runCatching { JSONArray(String(file.readFully(), Charsets.UTF_8)) }.getOrNull()

    private fun episodesFile(feedUrl: String): AtomicFile {
        val hash = MessageDigest.getInstance("SHA-1")
            .digest(feedUrl.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return AtomicFile(File(episodeDir, "$hash.json"))
    }

    private fun load() {
        migrateFromPreferences()

        val feedList = readArray(feedsFile)?.let { arr ->
            List(arr.length()) { Feed.fromJson(arr.getJSONObject(it)) }
        }.orEmpty()

        val map = HashMap<String, List<Episode>>(feedList.size)
        feedList.forEach { feed ->
            readArray(episodesFile(feed.url))?.let { arr ->
                map[feed.url] = List(arr.length()) { Episode.fromJson(arr.getJSONObject(it)) }
            }
        }
        _feeds.value = feedList
        _episodes.value = map
    }

    /**
     * One-time move from the old SharedPreferences blob to per-show files.
     *
     * Reads the blob one last time, writes it out show by show, then removes it
     * with commit() so the file shrinks and the in-memory copy can be collected.
     * If anything fails before the new files are written, the blob is left
     * alone and the move is tried again next launch.
     */
    private fun migrateFromPreferences() {
        if (!prefs.contains(KEY_FEEDS) && !prefs.contains(KEY_EPISODES)) return
        val feeds = runCatching { JSONArray(prefs.getString(KEY_FEEDS, "[]")) }.getOrNull() ?: return
        val episodes = runCatching { JSONObject(prefs.getString(KEY_EPISODES, "{}")) }.getOrNull() ?: return

        writeArray(feedsFile, List(feeds.length()) { feeds.getJSONObject(it) }) { it }
        for (url in episodes.keys()) {
            val arr = episodes.optJSONArray(url) ?: continue
            writeArray(episodesFile(url), List(arr.length()) { arr.getJSONObject(it) }) { it }
        }
        prefs.edit().remove(KEY_FEEDS).remove(KEY_EPISODES).commit()
    }

    fun episodesFor(feedUrl: String): List<Episode> = _episodes.value[feedUrl].orEmpty()

    fun episodeByGuid(guid: String): Episode? =
        _episodes.value.values.firstOrNull { list -> list.any { it.guid == guid } }
            ?.firstOrNull { it.guid == guid }

    fun feedFor(episode: Episode): Feed? = _feeds.value.firstOrNull { it.url == episode.feedUrl }

    /** Returns null on success, or a human-readable reason on failure. */
    /** Told of every follow (true) and unfollow (false) — gPodder sync's outbox. */
    var onSubscriptionChanged: ((feedUrl: String, added: Boolean) -> Unit)? = null
    /** Told when an episode is marked played or unplayed by hand. */
    var onMarkedPlayed: ((Episode, Boolean) -> Unit)? = null

    suspend fun subscribe(rawUrl: String): String? = withContext(Dispatchers.IO) {
        val url = normalize(rawUrl)
        if (_feeds.value.any { it.url.equals(url, ignoreCase = true) }) return@withContext tr("Already subscribed")
        _refreshing.value = true
        try {
            val result = RssParser.fetch(url) ?: return@withContext tr("Couldn't read that feed")
            if (result.episodes.isEmpty() && result.feed.title.isBlank()) return@withContext tr("No episodes found")
            _feeds.value = _feeds.value + result.feed
            _episodes.value = _episodes.value + (url to result.episodes)
            markFeedsDirty()
            markEpisodesDirty(url)
            onSubscriptionChanged?.invoke(url, true)
            null
        } finally {
            _refreshing.value = false
        }
    }

    suspend fun unsubscribe(feed: Feed) = withContext(Dispatchers.IO) {
        _feeds.value = _feeds.value.filterNot { it.url == feed.url }
        _episodes.value = _episodes.value - feed.url
        markRemoved(feed.url)
        onSubscriptionChanged?.invoke(feed.url, false)
    }

    /** Told after every refresh, one show or all: auto-download looks for new episodes then. */
    var onRefreshed: (() -> Unit)? = null

    suspend fun refresh(feed: Feed) = withContext(Dispatchers.IO) {
        _refreshing.value = true
        try {
            val result = RssParser.fetch(feed.url, feed.etag, feed.lastModified) ?: return@withContext
            if (result.notModified) return@withContext
            merge(feed.url, result)
        } finally {
            _refreshing.value = false
            onRefreshed?.invoke()
        }
    }

    @Volatile
    private var lastRefreshAt = 0L

    /**
     * Refreshes the library if it hasn't been in the last [maxAgeMs]. Called
     * as the app comes to the front (2.0): until then nothing checked for new
     * episodes on opening, so they waited for a pull to refresh or the
     * background check, which only runs for notifications and auto-download.
     */
    suspend fun refreshIfStale(maxAgeMs: Long = 15 * 60_000L) {
        awaitLoaded()
        if (_refreshing.value || System.currentTimeMillis() - lastRefreshAt < maxAgeMs) return
        // Quietly: no spinner over the library every time the app opens.
        refreshAll(quiet = true)
    }

    /*
     * Every show at once, six at a time. This went one show after another,
     * so a library of twenty waited out twenty round trips in a row, and a
     * slow server held up everything behind it. Each show's new episodes
     * appear as soon as its own feed is in; the spinner stops when the last
     * one is. Six keeps a big library from opening dozens of connections.
     */
    suspend fun refreshAll(quiet: Boolean = false) = withContext(Dispatchers.IO) {
        if (!quiet) _refreshing.value = true
        lastRefreshAt = System.currentTimeMillis()
        try {
            val gate = kotlinx.coroutines.sync.Semaphore(REFRESH_AT_ONCE)
            kotlinx.coroutines.coroutineScope {
                _feeds.value.forEach { feed ->
                    launch {
                        val result = gate.withPermit {
                            RssParser.fetch(feed.url, feed.etag, feed.lastModified)
                        } ?: return@launch
                        if (!result.notModified) merge(feed.url, result)
                    }
                }
            }
        } finally {
            if (!quiet) _refreshing.value = false
            onRefreshed?.invoke()
        }
    }

    /**
     * Fetch, unconditionally, the feeds that have no categories yet.
     *
     * Needed once for libraries that predate category parsing. Refreshes are
     * conditional — an unchanged feed answers 304 and is never re-parsed — so
     * without this every existing show would stay category-less until it next
     * published, and Discover would have nothing to recommend from.
     */
    suspend fun backfillCategories() = withContext(Dispatchers.IO) {
        _feeds.value.filter { it.categories.isEmpty() }.forEach { feed ->
            val result = RssParser.fetch(feed.url) ?: return@forEach
            if (!result.notModified) merge(feed.url, result)
        }
    }

    /**
     * New episodes get added; existing ones keep their position and played
     * state. Several shows' feeds can arrive at once now (refreshAll), so
     * each change is made with update {}, which retries if another got in
     * first, rather than a read and a write that could lose one of them.
     */
    private fun merge(feedUrl: String, result: FeedFetch) {
        _episodes.update { all ->
            val existing = all[feedUrl].orEmpty().associateBy { it.guid }
            val merged = result.episodes.map { fresh ->
                val old = existing[fresh.guid]
                if (old == null) fresh
                else fresh.copy(
                    positionMs = old.positionMs,
                    played = old.played,
                    // Trust a reconciled duration over the feed's claim (lesson 4).
                    durationMs = if (old.durationMs > 0) old.durationMs else fresh.durationMs
                )
            }
            all + (feedUrl to merged)
        }
        _feeds.update { list ->
            list.map {
                if (it.url == feedUrl) {
                    // The feed knows nothing of folders: the show keeps its own.
                    result.feed.copy(
                        addedAt = it.addedAt,
                        lastPlayedAt = it.lastPlayedAt,
                        folder = it.folder,
                        folderAt = it.folderAt
                    )
                } else {
                    it
                }
            }
        }
        markFeedsDirty()
        markEpisodesDirty(feedUrl)
    }

    /**
     * Played marks and places from a backup, by episode guid. Whichever is
     * further along wins: played beats unplayed, and a later place beats an
     * earlier one, so restoring onto a phone that's been used loses nothing.
     * One write per show touched.
     */
    fun applyProgress(saved: Map<String, SavedProgress>) {
        if (saved.isEmpty()) return
        val touched = mutableSetOf<String>()
        _episodes.value = _episodes.value.mapValues { (url, list) ->
            list.map { ep ->
                val s = saved[ep.guid] ?: return@map ep
                val played = ep.played || s.played
                val position = if (played) 0L else maxOf(ep.positionMs, s.positionMs)
                val duration = if (ep.durationMs > 0) ep.durationMs else s.durationMs
                if (played == ep.played && position == ep.positionMs && duration == ep.durationMs) ep
                else {
                    touched += url
                    ep.copy(played = played, positionMs = position, durationMs = duration)
                }
            }
        }
        touched.forEach { markEpisodesDirty(it) }
    }

    /** When each show was followed and last played, from a backup (keeps the library's order). */
    fun restoreShowDates(dates: Map<String, Pair<Long, Long>>) {
        if (dates.isEmpty()) return
        var changed = false
        _feeds.value = _feeds.value.map { feed ->
            val (added, played) = dates[feed.url] ?: return@map feed
            val next = feed.copy(
                addedAt = if (added > 0) minOf(feed.addedAt, added) else feed.addedAt,
                lastPlayedAt = maxOf(feed.lastPlayedAt, played)
            )
            if (next != feed) changed = true
            next
        }
        if (changed) markFeedsDirty()
    }

    // ------------------------------------------------------------- folders (2.1)

    /** Puts a show in [folder] (trimmed), or back in the main grid when it's blank. */
    fun moveToFolder(feedUrl: String, folder: String) {
        val name = folder.trim()
        val now = System.currentTimeMillis()
        var changed = false
        _feeds.update { list ->
            list.map {
                if (it.url == feedUrl && it.folder != name) {
                    changed = true
                    it.copy(folder = name, folderAt = now)
                } else {
                    it
                }
            }
        }
        if (changed) markFeedsDirty()
    }

    /**
     * Every show in [from] moves to [to]. Renaming onto a folder that already
     * exists joins the two, which is what a person typing that name means.
     * A blank [to] ungroups them.
     */
    fun renameFolder(from: String, to: String) {
        val name = to.trim()
        if (from == name) return
        val now = System.currentTimeMillis()
        var changed = false
        _feeds.update { list ->
            list.map {
                if (it.folder == from) {
                    changed = true
                    it.copy(folder = name, folderAt = now)
                } else {
                    it
                }
            }
        }
        if (changed) markFeedsDirty()
    }

    /** Folders from a backup or the account, by show: the most recent choice wins. */
    fun restoreFolders(saved: Map<String, Pair<String, Long>>) {
        if (saved.isEmpty()) return
        var changed = false
        _feeds.update { list ->
            list.map { feed ->
                val (folder, at) = saved[feed.url] ?: return@map feed
                if (at > feed.folderAt && folder != feed.folder) {
                    changed = true
                    feed.copy(folder = folder, folderAt = at)
                } else {
                    feed
                }
            }
        }
        if (changed) markFeedsDirty()
    }

    // ------------------------------------------------------- marking played (2.1)

    /**
     * [episode] and every older episode of its show, played. For catching up
     * on a show you've followed late, or coming over from another app. Returns
     * the ones that changed, as they were, for [putBack].
     */
    fun markThisAndOlderPlayed(episode: Episode): List<Episode> {
        val list = _episodes.value[episode.feedUrl] ?: return emptyList()
        val cutoff = episode.pubDate
        val changed = list.filter { (it.guid == episode.guid || it.pubDate <= cutoff) && !it.played }
        if (changed.isEmpty()) return emptyList()
        val guids = changed.mapTo(HashSet()) { it.guid }
        _episodes.update { all ->
            val current = all[episode.feedUrl] ?: return@update all
            all + (episode.feedUrl to current.map { if (it.guid in guids) it.copy(played = true, positionMs = 0L) else it })
        }
        markEpisodesDirty(episode.feedUrl)
        changed.forEach { onMarkedPlayed?.invoke(it, true) }
        return changed
    }

    /** Undoes a [markThisAndOlderPlayed]: each of [before] unplayed again, and where it was in it. */
    fun putBack(before: List<Episode>) {
        val feedUrl = before.firstOrNull()?.feedUrl ?: return
        val was = before.associateBy { it.guid }
        _episodes.update { all ->
            val current = all[feedUrl] ?: return@update all
            all + (feedUrl to current.map { ep -> was[ep.guid]?.let { ep.copy(played = it.played, positionMs = it.positionMs) } ?: ep })
        }
        markEpisodesDirty(feedUrl)
        before.forEach { onMarkedPlayed?.invoke(it, false) }
    }

    /** How many episodes [markThisAndOlderPlayed] would mark: this one and the older unplayed. */
    fun olderUnplayedCount(episode: Episode): Int =
        _episodes.value[episode.feedUrl].orEmpty().count {
            (it.guid == episode.guid || it.pubDate <= episode.pubDate) && !it.effectivelyPlayed
        }

    /** An imported group's name, as an existing folder's when only the case differs. */
    private fun resolveFolder(name: String): String =
        _feeds.value.map { it.folder }.firstOrNull { it.isNotBlank() && it.equals(name.trim(), ignoreCase = true) }
            ?: name.trim()

    /** Everything a show has published so far, played (an OPML import's "start fresh"). */
    private fun markEverythingPlayed(feedUrl: String) {
        _episodes.update { all ->
            val current = all[feedUrl] ?: return@update all
            all + (feedUrl to current.map { if (it.played) it else it.copy(played = true, positionMs = 0L) })
        }
        markEpisodesDirty(feedUrl)
    }

    /**
     * [persist] false changes only what's in memory (and on screen); the
     * show's file catches up the next time anything in it is written.
     */
    fun updateEpisode(updated: Episode, persist: Boolean = true) {
        if (_episodes.value[updated.feedUrl] == null) return
        // update {}, as merge does: a refresh may be landing at the same moment.
        _episodes.update { all ->
            val list = all[updated.feedUrl] ?: return@update all
            all + (updated.feedUrl to list.map { if (it.guid == updated.guid) updated else it })
        }
        // Only this show's file — a position save used to rewrite the library.
        if (persist) markEpisodesDirty(updated.feedUrl)
    }

    /**
     * Where playback is. [persist] false while it's simply playing on (see
     * PlaybackService.savePosition): the place moves in memory every few
     * seconds, but the show's file, every episode's notes and all, is only
     * rewritten when it's asked for. Finishing an episode is always written.
     */
    fun savePosition(guid: String, positionMs: Long, durationMs: Long, persist: Boolean = true) {
        val ep = episodeByGuid(guid) ?: return
        val markPlayed = durationMs > 0 && positionMs.toFloat() / durationMs >= 0.95f
        val updated = ep.copy(
            positionMs = positionMs,
            durationMs = if (durationMs > 0) durationMs else ep.durationMs,
            played = ep.played || markPlayed
        )
        updateEpisode(updated, persist = persist || (updated.played && !ep.played))
    }

    /** Stamps the show so the recently-played sort has something to sort on. */
    fun markShowPlayed(feedUrl: String) {
        val now = System.currentTimeMillis()
        val feed = _feeds.value.firstOrNull { it.url == feedUrl } ?: return
        // A minute of granularity is plenty and keeps this off the hot path —
        // position saves fire every few seconds during playback.
        if (now - feed.lastPlayedAt < 60_000L) return
        _feeds.value = _feeds.value.map {
            if (it.url == feedUrl) it.copy(lastPlayedAt = now) else it
        }
        markFeedsDirty()
    }

    /**
     * Started and not finished, for Continue listening (Library, the car, the
     * TV): the episode heard most recently first, by [heard] (History's guid
     * to when). What History doesn't know (from before it, or synced from
     * elsewhere) follows, shows played most recently first, newer episodes
     * first within a show. Half a minute in counts as started, so a tap that
     * played a few seconds doesn't.
     *
     * 2.3: it went by show alone, so playing one episode brought every
     * half-heard episode of that show to the front.
     */
    fun inProgress(limit: Int = 30, heard: Map<String, Long> = emptyMap()): List<Episode> {
        val feeds = _feeds.value.associateBy { it.url }
        return _episodes.value.values.asSequence().flatten()
            .filter { it.positionMs > 30_000 && !it.effectivelyPlayed && it.durationMs > 0 }
            .sortedWith(
                compareByDescending<Episode> { heard[it.guid] ?: 0L }
                    .thenByDescending { feeds[it.feedUrl]?.lastPlayedAt ?: 0L }
                    .thenByDescending { it.pubDate }
            )
            .take(limit)
            .toList()
    }

    /** Newest episode date, for the recently-updated sort. Falls back to when it was added. */
    fun latestEpisodeAt(feed: Feed): Long =
        _episodes.value[feed.url]?.maxOfOrNull { it.pubDate }?.takeIf { it > 0 } ?: feed.addedAt

    /**
     * Fetches a feed without subscribing to it, so a show can be browsed from
     * search before committing to it.
     */
    suspend fun preview(rawUrl: String): FeedFetch? = withContext(Dispatchers.IO) {
        RssParser.fetch(normalize(rawUrl))
    }

    private val _importProgress = MutableStateFlow(ImportProgress())
    val importProgress: StateFlow<ImportProgress> = _importProgress.asStateFlow()

    /**
     * Subscribes to every feed in an OPML file, one at a time.
     *
     * Sequential on purpose. Firing a few hundred feed fetches in parallel from
     * a phone gets you rate-limited by the bigger hosts and starves the rest of
     * the app's network; a migration is a thing you do once and can wait thirty
     * seconds for. Progress is reported so the wait doesn't look like a hang.
     */
    suspend fun importOpml(entries: List<OpmlEntry>, markExistingPlayed: Boolean = false) = withContext(Dispatchers.IO) {
        _importProgress.value = ImportProgress(total = entries.size, running = true)
        entries.forEach { entry ->
            val already = _feeds.value.any { it.url.equals(entry.url, ignoreCase = true) }
            val reason = if (already) tr("Already subscribed") else subscribe(entry.url)
            // Coming over from another app: what's out already counts as heard,
            // so the unplayed counts start from what's new.
            // subscribe() adds the show last; imports run one at a time.
            val added = if (reason == null) _feeds.value.lastOrNull() else null
            if (added != null && markExistingPlayed) markEverythingPlayed(added.url)
            // A group in the file (2.1) is a folder here.
            if (added != null && entry.folder.isNotBlank()) {
                moveToFolder(added.url, resolveFolder(entry.folder))
            }
            _importProgress.value = _importProgress.value.let {
                it.copy(
                    done = it.done + 1,
                    added = it.added + if (reason == null) 1 else 0,
                    skipped = it.skipped + if (already) 1 else 0,
                    failed = it.failed + if (reason != null && !already) 1 else 0
                )
            }
        }
        _importProgress.value = _importProgress.value.copy(running = false)
    }

    fun clearImportProgress() {
        _importProgress.value = ImportProgress()
    }

    fun exportOpml(): String = Opml.build(_feeds.value)

    fun setPlayed(episode: Episode, played: Boolean) {
        // Marked unplayed after being heard to the end, it starts over: kept
        // at the end, its place alone still counted it as played (2.4).
        val position = when {
            played -> 0L
            episode.durationMs > 0 && episode.progress >= 0.95f -> 0L
            else -> episode.positionMs
        }
        updateEpisode(episode.copy(played = played, positionMs = position))
        onMarkedPlayed?.invoke(episode, played)
    }

    private fun normalize(raw: String): String {
        var u = raw.trim()
        if (u.startsWith("feed://", true)) u = "https://" + u.substring(7)
        if (u.startsWith("pcast://", true)) u = "https://" + u.substring(8)
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) u = "https://$u"
        return u
    }

    private companion object {
        /** Feeds fetched at once in a refresh. */
        const val REFRESH_AT_ONCE = 6
        const val KEY_FEEDS = "feeds"
        const val KEY_EPISODES = "episodes"
    }
}
