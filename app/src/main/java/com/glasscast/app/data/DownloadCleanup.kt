package com.glasscast.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Deleting downloads by themselves (2.3), as Settings › Downloads chooses:
 *
 * - Played: once an episode is played, its download goes right away, or a
 *   day or a week later ([KeepPlayed]). "Played" is when History last heard
 *   it; an episode marked played without being listened to counts from when
 *   this first saw it played, kept in a small file of its own, so marking an
 *   episode downloaded a month ago doesn't delete it in the same instant
 *   under After a day.
 * - Any: a download older than a week, two weeks or a month goes whether
 *   it's played or not ([KeepDownloads]), unless it's waiting in Up Next.
 *
 * Never the episode that's playing, and never a download still coming in.
 * Run whenever something it depends on changes (GlassCastApp watches), as
 * the app opens and closes, and after the background refresh, so the time
 * limits are kept even when nothing else happens.
 */
class DownloadCleanup(
    context: Context,
    private val downloads: Downloads,
    private val store: FeedStore,
    private val history: ListenHistory,
    private val settings: Settings,
    private val queue: QueueStore,
    /** The episode playing now, by guid. */
    private val playing: () -> String?
) {
    private val prefs = context.getSharedPreferences("download_cleanup", Context.MODE_PRIVATE)
    private val running = Mutex()

    /** Deletes what's due; returns how many went. */
    suspend fun run(now: Long = System.currentTimeMillis()): Int = running.withLock {
        val keepPlayed = settings.keepPlayed.value
        val keepAny = settings.keepDownloads.value
        if (keepPlayed == KeepPlayed.FOREVER && keepAny == KeepDownloads.FOREVER) {
            if (prefs.contains(KEY_SEEN)) prefs.edit().remove(KEY_SEEN).apply()
            return@withLock 0
        }
        store.awaitLoaded()
        val done = downloads.entries.value.values.filter { it.state == DownloadState.DONE }
        val current = playing()
        val queued = runCatching { queue.load().first.toSet() }.getOrDefault(emptySet())
        val heard = history.entries.value.associate { it.guid to it.at }
        val seen = readSeen()
        val nextSeen = HashMap<String, Long>()
        val due = done.filter { entry ->
            if (entry.guid == current) return@filter false
            val episode = store.episodeByGuid(entry.guid)
            val played = episode?.effectivelyPlayed == true
            if (played) nextSeen[entry.guid] = seen[entry.guid] ?: now
            val playedDue = played && keepPlayed != KeepPlayed.FOREVER && run {
                val at = heard[entry.guid] ?: nextSeen.getValue(entry.guid)
                now - at >= keepPlayed.hours * HOUR_MS
            }
            val oldDue = keepAny != KeepDownloads.FOREVER && entry.guid !in queued &&
                entry.addedAt > 0 && now - entry.addedAt >= keepAny.days * DAY_MS
            playedDue || oldDue
        }
        writeSeen(nextSeen - due.map { it.guid }.toSet())
        if (due.isNotEmpty()) withContext(Dispatchers.Main) { due.forEach { downloads.remove(it.guid) } }
        due.size
    }

    private fun readSeen(): Map<String, Long> = runCatching {
        val o = JSONObject(prefs.getString(KEY_SEEN, null) ?: return@runCatching emptyMap())
        o.keys().asSequence().associateWith { o.optLong(it) }
    }.getOrDefault(emptyMap())

    private fun writeSeen(seen: Map<String, Long>) {
        val o = JSONObject()
        seen.forEach { (guid, at) -> o.put(guid, at) }
        prefs.edit().putString(KEY_SEEN, o.toString()).apply()
    }

    private companion object {
        const val KEY_SEEN = "seen_played"
        const val HOUR_MS = 60L * 60 * 1000
        const val DAY_MS = 24 * HOUR_MS
    }
}
