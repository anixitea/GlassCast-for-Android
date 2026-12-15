package com.glasscast.app.player

import com.glasscast.app.data.AdBreak
import com.glasscast.app.data.AdFinder
import com.glasscast.app.data.Episode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Skip ads — shared between the playback service, which finds the breaks and
 * skips them, and the players, which color them on the progress line and
 * show a toast when one is skipped. Same process, so a plain object, like
 * SleepTimer.
 *
 * Only runs while Skip ads is on: nothing is fetched otherwise.
 */
object AdSkipper {

    private val _breaks = MutableStateFlow<Pair<String, List<AdBreak>>>("" to emptyList())
    /** The episode's guid and the breaks found in it. */
    val breaks: StateFlow<Pair<String, List<AdBreak>>> = _breaks.asStateFlow()

    /** What was skipped: an ad, or (2.6) the show's intro or outro. */
    enum class Kind { AD, INTRO, OUTRO }

    /** An ad skipped: the episode, and where the break began (for Undo). */
    data class Skip(val guid: String, val startMs: Long, val kind: Kind = Kind.AD)

    private val _edges = MutableStateFlow<Pair<String, List<AdBreak>>>("" to emptyList())
    /** The episode's guid and its intro and outro (2.6), from AdPrints. */
    val edges: StateFlow<Pair<String, List<AdBreak>>> = _edges.asStateFlow()

    internal fun setEdges(guid: String, found: List<AdBreak>) {
        _edges.value = guid to found
    }

    private val _skipped = MutableSharedFlow<Skip>(extraBufferCapacity = 4)
    /** An ad just skipped. No replay: a toast is for now or never. */
    val skipped: SharedFlow<Skip> = _skipped.asSharedFlow()

    // Breaks someone chose to hear (Undo), by episode and start. Main thread.
    private val allowed = HashSet<Pair<String, Long>>()

    /** Undo: this break plays from now on (until the app is closed). */
    fun allow(guid: String, startMs: Long) {
        allowed += guid to startMs
    }

    internal fun isAllowed(guid: String, startMs: Long): Boolean = (guid to startMs) in allowed

    // Main thread only (the service's effects scope).
    private val cache = object : LinkedHashMap<String, List<AdBreak>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<AdBreak>>?) = size > 24
    }
    private var requested = ""

    /**
     * The episode's breaks: what its chapters and transcript say (AdFinder,
     * fetched once and kept), plus [printed], the ones heard again in other
     * episodes (AdPrints, 2.2), which can arrive while it plays.
     */
    internal suspend fun load(
        episode: Episode,
        printed: List<AdBreak> = emptyList(),
        transcript: (suspend (Episode) -> com.glasscast.app.data.Transcript?)? = null
    ) {
        requested = episode.guid
        val key = episode.guid
        val found = cache[key] ?: run {
            _breaks.value = episode.guid to printed
            val read = withContext(Dispatchers.IO) { AdFinder.find(episode, transcript) }
            cache[key] = read
            read
        }
        // Another episode may have started while this one was being read.
        if (requested == episode.guid) _breaks.value = episode.guid to (found + printed)
    }

    /** Reads the episode's chapters and transcript again next time (a transcript was just made). */
    internal fun forget(guid: String) {
        cache.remove(guid)
    }

    internal fun announceSkip(guid: String, startMs: Long, kind: Kind = Kind.AD) {
        _skipped.tryEmit(Skip(guid, startMs, kind))
    }
}
