package com.glasscast.app.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One episode in the history, and when it was last listened to. [title] and
 * [durationMs] (2.1) let Heard before recognize it after its show has dropped
 * it from the feed; entries from before 2.1 have neither.
 */
data class HistoryEntry(
    val guid: String,
    val feedUrl: String,
    val at: Long,
    val title: String = "",
    val durationMs: Long = 0L
)

/**
 * What you've listened to, most recent first (2.0; asked for by a listener).
 * One entry per episode, moved to the top whenever it plays again, the last
 * [LIMIT] kept. Stamped by the playback service as it saves the place, at
 * most once a minute per episode, so a long listen costs a handful of writes.
 *
 * Kept by guid, as bookmarks are: an episode refreshed under it keeps its
 * entry. In one small JSON file, read at start-up, written behind.
 *
 * 2.3: it follows Sign in with Google to your other phones and the TV
 * ([syncedJson], [mergeSynced]). Lists join by guid, each episode at the
 * latest time any device played it. Clear history is kept as a time
 * ([clearedAt]), so a clear on one device clears every device's entries
 * from before it, and a device that hasn't heard of the clear yet can't
 * bring them back.
 */
class ListenHistory(context: Context) {

    private val file = File(context.filesDir, "history.json")
    private val prefs = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    /** When history was last cleared, here or on another device; 0 for never. */
    private var clearedAt: Long
        get() = prefs.getLong(KEY_CLEARED, 0L)
        set(value) { prefs.edit().putLong(KEY_CLEARED, value).apply() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writing = Mutex()
    private val loaded = CompletableDeferred<Boolean>()

    private val _entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val entries: StateFlow<List<HistoryEntry>> = _entries.asStateFlow()

    init {
        scope.launch {
            val existed = file.exists()
            val read = runCatching { read() }.getOrDefault(emptyList())
            // Anything stamped before the file was read goes on top of it.
            _entries.update { stamped -> (stamped + read).distinctBy { it.guid }.take(LIMIT) }
            loaded.complete(existed)
        }
    }

    /** [guid] is playing now. The episode is looked up ([episode]) only when there's something to write. */
    fun stamp(guid: String, episode: () -> Episode?) {
        val now = System.currentTimeMillis()
        val top = _entries.value.firstOrNull()
        if (top != null && top.guid == guid && now - top.at < 60_000L) return
        val ep = episode()
        _entries.update { list ->
            val entry = HistoryEntry(guid, ep?.feedUrl.orEmpty(), now, ep?.title.orEmpty(), ep?.durationMs ?: 0L)
            (listOf(entry) + list.filterNot { it.guid == guid }).take(LIMIT)
        }
        save()
    }

    fun clear() {
        clearedAt = System.currentTimeMillis()
        _entries.value = emptyList()
        save()
    }

    /** For the account's library file: the whole list and when it was last cleared. */
    suspend fun syncedJson(): JSONObject {
        loaded.await()
        return JSONObject().apply {
            put("clearedAt", clearedAt)
            put("entries", toJson(_entries.value))
        }
    }

    /**
     * Another device's history, from the account's library file: joined with
     * this one by guid, the later play winning, and anything from before the
     * latest clear dropped. A file from before 2.3 has none, and changes nothing.
     */
    suspend fun mergeSynced(o: JSONObject?) {
        if (o == null) return
        loaded.await()
        val cleared = maxOf(clearedAt, o.optLong("clearedAt"))
        if (cleared != clearedAt) clearedAt = cleared
        val theirs = fromJson(o.optJSONArray("entries") ?: JSONArray())
        val before = _entries.value
        _entries.update { mine ->
            val byGuid = LinkedHashMap<String, HistoryEntry>()
            (mine + theirs).forEach { e ->
                val have = byGuid[e.guid]
                byGuid[e.guid] = when {
                    have == null -> e
                    e.at > have.at -> e.copy(
                        title = e.title.ifBlank { have.title },
                        durationMs = if (e.durationMs > 0) e.durationMs else have.durationMs,
                        feedUrl = e.feedUrl.ifBlank { have.feedUrl }
                    )
                    else -> have.copy(
                        title = have.title.ifBlank { e.title },
                        durationMs = if (have.durationMs > 0) have.durationMs else e.durationMs,
                        feedUrl = have.feedUrl.ifBlank { e.feedUrl }
                    )
                }
            }
            byGuid.values.filter { it.at > cleared }.sortedByDescending { it.at }.take(LIMIT)
        }
        if (_entries.value != before) save()
    }

    /**
     * The first run with history: start it from the episodes already part
     * way through, dated by when their show was last played, rather than
     * empty. Only when there was no history file before.
     */
    fun seedIfNew(started: () -> List<HistoryEntry>) {
        scope.launch {
            val existed = loaded.await()
            if (existed) return@launch
            val seed = started()
            if (seed.isEmpty()) return@launch
            _entries.update { list -> (list + seed.sortedByDescending { it.at }).distinctBy { it.guid }.take(LIMIT) }
            save()
        }
    }

    private fun save() {
        scope.launch {
            writing.withLock {
                // Always the latest list: a burst of changes writes the end state.
                runCatching { write(_entries.value) }
            }
        }
    }

    private fun read(): List<HistoryEntry> {
        if (!file.exists()) return emptyList()
        return fromJson(JSONArray(file.readText()))
    }

    private fun fromJson(arr: JSONArray): List<HistoryEntry> = (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val guid = o.optString("guid")
        if (guid.isBlank()) null
        else HistoryEntry(guid, o.optString("feed"), o.optLong("at"), o.optString("title"), o.optLong("duration"))
    }

    private fun toJson(list: List<HistoryEntry>): JSONArray {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("guid", e.guid)
                put("feed", e.feedUrl)
                put("at", e.at)
                if (e.title.isNotBlank()) put("title", e.title)
                if (e.durationMs > 0) put("duration", e.durationMs)
            })
        }
        return arr
    }

    private fun write(list: List<HistoryEntry>) {
        val arr = toJson(list)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(arr.toString())
            tmp.delete()
        }
    }

    private companion object {
        const val LIMIT = 300
        const val KEY_CLEARED = "cleared_at"
    }
}
