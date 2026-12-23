package com.glasscast.app.data

import com.glasscast.app.GlassCastApp
import com.glasscast.app.background.ShareTranscriptWorker
import com.glasscast.app.background.TranscribeWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Where a transcript came from, most trustworthy first. */
enum class TranscriptSource(val tag: String) {
    /** The show's own, from <podcast:transcript>. */
    PUBLISHER("publisher"),
    /** Made by another listener and shared. */
    COMMUNITY("community"),
    GROQ("groq"),
    DEEPGRAM("deepgram"),
    ON_DEVICE("on-device");

    companion object {
        fun of(tag: String): TranscriptSource? = entries.firstOrNull { it.tag == tag.trim().lowercase(Locale.ROOT) }
    }
}

data class Transcript(
    val cues: List<TranscriptCue>,
    val source: TranscriptSource,
    val model: String = "",
    val language: String = "",
    val createdAt: Long = 0L,
    /**
     * How long the audio it was made from was, when known. Another listener's
     * copy of an episode can have different ads stitched in, so a shared
     * transcript's times only fit audio of the same length.
     */
    val audioMs: Long = 0L,
    /** For one from the shared pool: which version it was, for a report to name. */
    val version: String = "",
    /** Chapters made from it (ChapterMaker, 2.6), for an episode whose show has none. */
    val chapters: List<Chapter> = emptyList()
) {
    /** Made with a transcription service, so it goes to the shared pool. */
    val shareable: Boolean get() = source in SHAREABLE

    companion object {
        val SHAREABLE = setOf(TranscriptSource.GROQ, TranscriptSource.DEEPGRAM, TranscriptSource.ON_DEVICE)
    }
}

/** A transcription asked for and not yet in the cache. */
sealed interface TranscriptJob {
    data object Working : TranscriptJob
    data class Failed(val reason: TranscriptionFailure.Reason) : TranscriptJob
}

/**
 * GlassCast's transcript file: plain WebVTT, so anything can read it, with a
 * NOTE block at the top saying where it came from. The same file is what's
 * kept on the phone and what's shared with other listeners.
 *
 *     WEBVTT
 *
 *     NOTE
 *     GlassCast
 *     source: groq
 *     model: whisper-large-v3-turbo
 *     language: en
 *     created: 1764900000000
 *     audio: 3712000
 *     chapter: 00:00:00.000 Her in-laws come to dinner
 *     chapter: 00:07:41.250 What she should have said
 *
 *     00:00:00.000 --> 00:00:04.200
 *     <v Speaker 1>Hello <00:00:00.420>and <00:00:00.610>welcome <00:00:01.050>back.
 *
 * The times inside a line are when each word is said, where that's known.
 * Chapters (2.6) sit in the NOTE block, one a line, so they go wherever the
 * transcript goes, and any other WebVTT reader passes over them.
 */
object TranscriptFile {

    fun write(transcript: Transcript): String {
        val out = StringBuilder()
        out.append("WEBVTT\n\nNOTE\nGlassCast\n")
        out.append("source: ").append(transcript.source.tag).append('\n')
        if (transcript.model.isNotBlank()) out.append("model: ").append(clean(transcript.model)).append('\n')
        if (transcript.language.isNotBlank()) out.append("language: ").append(clean(transcript.language)).append('\n')
        if (transcript.createdAt > 0) out.append("created: ").append(transcript.createdAt).append('\n')
        if (transcript.audioMs > 0) out.append("audio: ").append(transcript.audioMs).append('\n')
        if (transcript.version.isNotBlank()) out.append("version: ").append(clean(transcript.version)).append('\n')
        transcript.chapters.forEach { chapter ->
            val title = clean(chapter.title)
            if (title.isNotEmpty()) out.append("chapter: ").append(time(chapter.startMs)).append(' ').append(title).append('\n')
        }
        val cues = transcript.cues
        cues.forEachIndexed { i, cue ->
            val next = cues.getOrNull(i + 1)?.startMs ?: -1L
            val end = when {
                cue.endMs > cue.startMs -> cue.endMs
                next > cue.startMs -> next
                else -> cue.startMs + 4_000
            }
            out.append('\n')
            out.append(time(cue.startMs)).append(" --> ").append(time(end)).append('\n')
            val speaker = cue.speaker.replace(">", "").replace("\n", " ").trim()
            if (speaker.isNotEmpty()) out.append("<v ").append(speaker).append('>')
            if (cue.words.isEmpty()) {
                out.append(escape(cue.text))
            } else {
                // Karaoke-style WebVTT: each word after the time it's said.
                cue.words.forEachIndexed { k, word ->
                    if (k > 0) out.append(' ')
                    if (k > 0 || word.startMs != cue.startMs) out.append('<').append(time(word.startMs)).append('>')
                    out.append(escape(word.text.trim()))
                }
            }
            out.append('\n')
        }
        return out.toString()
    }

    /** Null when there's nothing to read. */
    fun read(body: String): Transcript? {
        val cues = EpisodeExtras.parseTranscript(body)
        if (cues.isEmpty()) return null
        val header = body.substringBefore("-->")
        fun field(name: String) = Regex("(?m)^$name:\\s*(.+)$").find(header)?.groupValues?.get(1)?.trim().orEmpty()
        return Transcript(
            cues = cues,
            source = TranscriptSource.of(field("source")) ?: TranscriptSource.PUBLISHER,
            model = field("model"),
            language = field("language"),
            createdAt = field("created").toLongOrNull() ?: 0L,
            audioMs = field("audio").toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            version = field("version"),
            chapters = CHAPTER.findAll(header).map { m ->
                val (h, min, sec, ms) = m.destructured
                Chapter(((h.toLong() * 60 + min.toLong()) * 60 + sec.toLong()) * 1000 + ms.toLong(), m.groupValues[5].trim())
            }.filter { it.title.isNotEmpty() }.sortedBy { it.startMs }.toList()
        )
    }

    private val CHAPTER = Regex("(?m)^chapter:[ \\t]*(\\d{2}):(\\d{2}):(\\d{2})\\.(\\d{3})[ \\t]+(.+)$")

    /** Just the source line of a kept file, without reading the rest. */
    fun sourceOf(file: File): TranscriptSource? = runCatching {
        file.bufferedReader().use { reader ->
            generateSequence { reader.readLine() }
                .take(12)
                .firstOrNull { it.startsWith("source:") }
                ?.let { TranscriptSource.of(it.removePrefix("source:")) }
        }
    }.getOrNull()

    private fun time(ms: Long): String {
        val t = ms.coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", t / 3_600_000, (t / 60_000) % 60, (t / 1000) % 60, t % 1000)
    }

    /**
     * Cue text is one line, with markup characters escaped. That covers the
     * arrow too: "-->" said aloud is written "--&gt;", which can't be taken
     * for a cue's times, and reads back as it was.
     */
    private fun escape(text: String) = text
        .replace("\r", " ").replace("\n", " ")
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun clean(value: String) = value.replace("-->", " ").replace(Regex("\\s+"), " ").trim()
}

/**
 * Every episode's transcript, wherever it comes from, and the transcriptions
 * in flight.
 *
 * Asked for an episode's transcript, this tries, in order: the copy on the
 * phone; the show's own from its feed; and the one another listener shared
 * (TranscriptPool). Whichever answers is kept on the phone. Only when none of
 * them has one does making one come up, with the listener's own key, so
 * nobody pays for a transcript that already exists.
 *
 * Every transcript made with a key is shared, always: that's what fills the
 * pool for the next listener. Sharing runs in ShareTranscriptWorker, so it
 * goes out when there's a connection, and transcripts made before the pool
 * was there are shared once too (shareBacklog).
 *
 * Transcribing runs in TranscribeWorker, so it finishes if the app is closed
 * partway; while it runs its state is here, for the player to show.
 */
private const val CHAPTER_SOON_MS = 10 * 60_000L
private const val CHAPTER_LATER_MS = 6 * 60 * 60_000L

class Transcripts(private val app: GlassCastApp) {

    private val folder = File(app.filesDir, "transcripts")
    private val prefs by lazy { app.getSharedPreferences("glasscast_pool", android.content.Context.MODE_PRIVATE) }

    private val _jobs = MutableStateFlow<Map<String, TranscriptJob>>(emptyMap())
    /** By episode key: working, or failed and why. Gone once the transcript is saved. */
    val jobs: StateFlow<Map<String, TranscriptJob>> = _jobs.asStateFlow()

    private val _made = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /**
     * Each episode key whose transcript just arrived (made with the listener's
     * key, or found shared) or was reported away, for the ad finder to read again.
     */
    val made: SharedFlow<String> = _made

    private val _changes = MutableStateFlow(0)
    /** Goes up by one whenever a transcript is saved or deleted, for screens to read again. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /** Episodes the pool had nothing for lately, so playing or opening one doesn't ask again each time. */
    private val missed = ConcurrentHashMap<String, Long>()

    fun keyFor(episode: Episode): String = TranscriptKeys.forEpisode(episode)

    private fun fileFor(key: String) = File(folder, "$key.vtt")

    fun has(episode: Episode): Boolean = fileFor(keyFor(episode)).isFile

    fun hasKey(key: String): Boolean = fileFor(key).isFile

    /** Whether the pool might have [episode]'s transcript, so it's worth showing "Loading" while it's asked. */
    fun mightBeShared(episode: Episode): Boolean =
        TranscriptPool.enabled && (missed[keyFor(episode)] ?: 0L) <= System.currentTimeMillis()

    /** A service is chosen and there's a key for it. */
    fun canTranscribe(): Boolean {
        val service = app.settings.transcriptService.value ?: return false
        return app.secrets.has(SecretStore.keyFor(service))
    }

    suspend fun cached(episode: Episode): Transcript? = cached(keyFor(episode))

    private suspend fun cached(key: String): Transcript? = withContext(Dispatchers.IO) {
        val file = fileFor(key)
        if (!file.isFile) return@withContext null
        runCatching { TranscriptFile.read(file.readText()) }.getOrNull()
    }

    /**
     * The phone's copy, else the feed's own, else a shared one; each kept for
     * next time. Null when none has one.
     *
     * [askCloud] false leaves GlassCast cloud out (2.6): Skip Ads reads
     * transcripts for every episode that plays, and someone who never opens
     * or makes one shouldn't have their phone asking the cloud about each.
     * A shared one still reaches Skip Ads once it's been opened, since that
     * keeps it on the phone.
     */
    suspend fun load(episode: Episode, askCloud: Boolean = true): Transcript? {
        cached(episode)?.let { return it }
        if (episode.transcriptUrl.isNotBlank()) {
            val cues = EpisodeExtras.fetchTranscript(episode.transcriptUrl)
            if (cues.isNotEmpty()) {
                val transcript = Transcript(cues, TranscriptSource.PUBLISHER, createdAt = System.currentTimeMillis())
                save(keyFor(episode), transcript)
                return transcript
            }
        }
        if (!askCloud) return null
        return fromPool(keyFor(episode), episode.feedUrl, episode.guid, declaredGuid(episode.feedUrl), recheck = false)
    }

    /** The podcast:guid [feedUrl]'s feed declares, or blank. */
    private fun declaredGuid(feedUrl: String): String =
        app.feedStore.feeds.value.firstOrNull { it.url == feedUrl }?.podcastGuid.orEmpty()

    /**
     * The pool's transcript for an episode, saved under [key]. Null when it has
     * none (remembered for a while unless [recheck]) or can't be reached.
     */
    private suspend fun fromPool(key: String, feedUrl: String, guid: String, declared: String, recheck: Boolean): Transcript? {
        if (!TranscriptPool.enabled || feedUrl.isBlank() || guid.isBlank()) return null
        if (!recheck && (missed[key] ?: 0L) > System.currentTimeMillis()) return null
        for (name in TranscriptKeys.poolNames(feedUrl, guid, declared)) {
            when (val found = TranscriptPool.fetch(name.key)) {
                is TranscriptPool.Lookup.Found -> {
                    // One this listener reported is as good as none.
                    if (wasReported(name.key, found.version)) continue
                    save(key, found.transcript)
                    missed.remove(key)
                    // For Skip Ads, which no longer asks the cloud itself (2.6).
                    _made.tryEmit(key)
                    return found.transcript
                }
                TranscriptPool.Lookup.Missing -> continue
                // Offline isn't "none": ask again next time.
                TranscriptPool.Lookup.Unreachable -> return null
            }
        }
        missed[key] = System.currentTimeMillis() + MISS_MS
        return null
    }

    /** Starts transcribing [episode] with the chosen service, unless it already is. */
    /** When each transcription under way was asked for, for [expected]. */
    private val startedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * About how far along a transcription is, 0 to 1. The services don't say,
     * so it's reckoned from how long the episode is and how long it's been:
     * quick at first, slower toward the end, and never full until it's done.
     */
    fun expected(episode: Episode): Float {
        val since = startedAt[keyFor(episode)] ?: return 0f
        val minutes = (if (episode.durationMs > 0) episode.durationMs else 2_700_000L) / 60_000f
        val about = 14_000f + minutes * 700f
        val t = (System.currentTimeMillis() - since).coerceAtLeast(0L) / about
        return 0.94f * (1f - kotlin.math.exp(-1.9f * t))
    }

    fun transcribe(episode: Episode) {
        val key = keyFor(episode)
        if (_jobs.value[key] == TranscriptJob.Working) return
        startedAt[key] = System.currentTimeMillis()
        _jobs.update { it + (key to TranscriptJob.Working) }
        val feed = app.feedStore.feeds.value.firstOrNull { it.url == episode.feedUrl }
        TranscribeWorker.enqueue(
            app,
            TranscribeWorker.Request(
                key = key,
                guid = episode.guid,
                audioUrl = episode.audioUrl,
                title = episode.title,
                show = feed?.title.orEmpty(),
                language = feed?.language.orEmpty(),
                feedUrl = episode.feedUrl,
                showGuid = feed?.podcastGuid.orEmpty()
            )
        )
    }

    fun cancel(episode: Episode) {
        val key = keyFor(episode)
        TranscribeWorker.cancel(app, key)
        _jobs.update { it - key }
    }

    /** Forgets a failure, so the episode offers to transcribe again. */
    fun dismiss(episode: Episode) {
        val key = keyFor(episode)
        _jobs.update { if (it[key] is TranscriptJob.Failed) it - key else it }
    }

    /** The work itself, from TranscribeWorker. Never throws but to cancel. */
    internal suspend fun run(request: TranscribeWorker.Request) {
        val key = request.key
        startedAt.putIfAbsent(key, System.currentTimeMillis())
        _jobs.update { it + (key to TranscriptJob.Working) }
        try {
            // Someone may have shared it since this was asked for; then there's nothing to pay for.
            if (fromPool(key, request.feedUrl, request.guid, request.showGuid, recheck = true) != null) {
                _jobs.update { it - key }
                return
            }
            val service = app.settings.transcriptService.value
                ?: throw TranscriptionFailure(TranscriptionFailure.Reason.NOT_SET_UP)
            val name = SecretStore.keyFor(service)
            val apiKey = app.secrets.get(name) ?: run {
                // Stored but unreadable: the Keystore key is gone. Ask again.
                app.secrets.remove(name)
                throw TranscriptionFailure(TranscriptionFailure.Reason.NOT_SET_UP)
            }
            val result = Transcriber.transcribe(
                service = service,
                apiKey = apiKey,
                audioUrl = request.audioUrl,
                local = runCatching { app.downloads.fileFor(request.guid) }.getOrNull(),
                language = request.language,
                prompt = listOf(request.show, request.title).filter { it.isNotBlank() }.joinToString(". "),
                scratch = app.cacheDir
            )
            if (result.cues.isEmpty()) throw TranscriptionFailure(TranscriptionFailure.Reason.NO_SPEECH)
            val made = Transcript(result.cues, service.source, result.model, result.language, System.currentTimeMillis(), audioMs = result.audioMs)
            save(key, made)
            _jobs.update { it - key }
            _made.tryEmit(key)
            // Chapters next (2.6), before it's shared, so they go with it. The
            // transcript is already showing; they appear when they're made.
            val episode = app.feedStore.episodeByGuid(request.guid)
            if (episode == null || !hasOwnChapters(episode)) {
                val chapters = chaptersQuietly(key, made, request.title, request.show)
                if (chapters.isNotEmpty()) save(key, made.copy(chapters = chapters))
            }
            if (request.feedUrl.isNotBlank()) {
                ShareTranscriptWorker.enqueue(app, ShareTranscriptWorker.Request(key, request.feedUrl, request.guid, request.showGuid))
            }
        } catch (e: CancellationException) {
            _jobs.update { it - key }
            throw e
        } catch (f: TranscriptionFailure) {
            _jobs.update { it + (key to TranscriptJob.Failed(f.reason)) }
        } catch (_: Exception) {
            _jobs.update { it + (key to TranscriptJob.Failed(TranscriptionFailure.Reason.SERVICE)) }
        }
    }

    /** Sends a transcript made here to the pool, from ShareTranscriptWorker. */
    internal suspend fun share(request: ShareTranscriptWorker.Request): TranscriptPool.Outcome {
        val transcript = cached(request.key)
        if (transcript == null || !transcript.shareable) {
            // Deleted since, or not one of ours to share: nothing to send, now or later.
            markShared(request.key)
            return TranscriptPool.Outcome.REFUSED
        }
        val name = TranscriptKeys.poolNames(request.feedUrl, request.guid, request.showGuid).first()
        val outcome = TranscriptPool.share(name, TranscriptFile.write(transcript.copy(version = "")))
        if (outcome != TranscriptPool.Outcome.RETRY) markShared(request.key)
        return outcome
    }

    /** There's a Groq key to make chapters with (2.6), whichever service transcribes. */
    fun canMakeChapters(): Boolean = app.secrets.has(SecretStore.keyFor(TranscriptService.GROQ))

    /** The show gave the episode chapters of its own: a chapters file, or times in its notes. */
    fun hasOwnChapters(episode: Episode): Boolean =
        episode.chaptersUrl.isNotBlank() || EpisodeExtras.chaptersFromNotes(episode.description).size >= 2

    /** Where chapters are made from the Info panel, so closing it doesn't cut Groq off mid-answer. */
    private val chapterScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /** makeChapters, carried on past whoever asked. */
    fun makeChaptersSoon(episode: Episode) {
        if (!canMakeChapters() || hasOwnChapters(episode)) return
        chapterScope.launch { makeChapters(episode) }
    }

    /** Episodes whose chapters are being made. */
    private val chapterWork: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** When an episode's chapters may be tried again, after Groq said not now or made none. */
    private val chapterRetry = ConcurrentHashMap<String, Long>()

    /**
     * Chapters for [transcript], or none: no Groq key, an episode too short,
     * or Groq saying no (then not again for a while: ten minutes for the rate
     * or the network, longer for anything else).
     */
    private suspend fun chaptersQuietly(key: String, transcript: Transcript, title: String, show: String): List<Chapter> {
        val apiKey = app.secrets.get(SecretStore.keyFor(TranscriptService.GROQ)) ?: return emptyList()
        val chapters = try {
            ChapterMaker.make(apiKey, transcript, title, show)
        } catch (e: CancellationException) {
            throw e
        } catch (f: TranscriptionFailure) {
            val soon = f.reason == TranscriptionFailure.Reason.RATE_LIMITED || f.reason == TranscriptionFailure.Reason.NETWORK
            chapterRetry[key] = System.currentTimeMillis() + if (soon) CHAPTER_SOON_MS else CHAPTER_LATER_MS
            return emptyList()
        } catch (e: Exception) {
            chapterRetry[key] = System.currentTimeMillis() + CHAPTER_LATER_MS
            return emptyList()
        }
        if (chapters.isEmpty()) chapterRetry[key] = System.currentTimeMillis() + CHAPTER_LATER_MS
        return chapters
    }

    /**
     * Makes chapters for [episode]'s kept transcript, when the show has none
     * and there's a Groq key (2.6): one that came from the show or another
     * listener without them, or was made before there were chapters. Kept on
     * the phone; one made here and not shared yet goes out with them.
     */
    suspend fun makeChapters(episode: Episode) {
        if (!canMakeChapters() || hasOwnChapters(episode)) return
        val key = keyFor(episode)
        if ((chapterRetry[key] ?: 0L) > System.currentTimeMillis()) return
        if (!chapterWork.add(key)) return
        try {
            val transcript = cached(key) ?: return
            if (transcript.chapters.isNotEmpty()) return
            val show = app.feedStore.feeds.value.firstOrNull { it.url == episode.feedUrl }?.title.orEmpty()
            val chapters = chaptersQuietly(key, transcript, episode.title, show)
            if (chapters.isEmpty()) return
            // Read again: the file may have changed while Groq was answering.
            val now = cached(key) ?: return
            if (now.chapters.isEmpty()) save(key, now.copy(chapters = chapters))
        } finally {
            chapterWork.remove(key)
        }
    }

    /**
     * Shares, once, the transcripts made here that haven't been: ones made
     * before there was a pool, or before it was reachable. Each goes by its
     * episode, so one whose episode has left the library waits until it's back.
     */
    suspend fun shareBacklog() {
        if (!TranscriptPool.enabled) return
        val waiting = withContext(Dispatchers.IO) {
            val done = sharedKeys()
            folder.listFiles { f -> f.name.endsWith(".vtt") }.orEmpty()
                .filter { it.name.removeSuffix(".vtt") !in done }
        }
        if (waiting.isEmpty()) return
        val byKey = HashMap<String, Episode>()
        for ((feedUrl, episodes) in app.feedStore.episodes.value) {
            // Worked out once per show rather than per episode.
            val show = TranscriptKeys.podcastGuid(feedUrl)
            for (episode in episodes) byKey[TranscriptKeys.sha256("$show:${episode.guid.trim()}")] = episode
        }
        for (file in waiting) {
            val key = file.name.removeSuffix(".vtt")
            // The show's own and other listeners' are never shared: settled once, by the header alone.
            val source = withContext(Dispatchers.IO) { TranscriptFile.sourceOf(file) }
            if (source !in Transcript.SHAREABLE) {
                markShared(key)
                continue
            }
            val episode = byKey[key] ?: continue
            ShareTranscriptWorker.enqueue(
                app,
                ShareTranscriptWorker.Request(key, episode.feedUrl, episode.guid, declaredGuid(episode.feedUrl))
            )
        }
    }

    /**
     * Says the shared transcript shown for [episode] is wrong: the pool hears
     * (it's replaced once enough people say so), and this phone drops it and
     * won't take that version again.
     */
    suspend fun report(episode: Episode) {
        val key = keyFor(episode)
        val transcript = cached(key) ?: return
        if (transcript.source != TranscriptSource.COMMUNITY) return
        val names = TranscriptKeys.poolNames(episode.feedUrl, episode.guid, declaredGuid(episode.feedUrl))
        if (transcript.version.isNotBlank()) {
            names.forEach { rememberReported(it.key, transcript.version) }
        }
        withContext(Dispatchers.IO) { fileFor(key).delete() }
        missed.remove(key)
        _changes.update { it + 1 }
        _made.tryEmit(key)
        if (transcript.version.isNotBlank()) names.forEach { TranscriptPool.report(it.key, transcript.version) }
    }

    private val prefsLock = Any()

    private fun sharedKeys(): Set<String> = synchronized(prefsLock) { prefs.getStringSet(SHARED, emptySet()).orEmpty().toSet() }

    private fun markShared(key: String) = synchronized(prefsLock) {
        val now = prefs.getStringSet(SHARED, emptySet()).orEmpty()
        if (key !in now) prefs.edit().putStringSet(SHARED, now + key).apply()
    }

    private fun wasReported(poolKey: String, version: String): Boolean = synchronized(prefsLock) {
        "$poolKey:$version" in prefs.getStringSet(REPORTED, emptySet()).orEmpty()
    }

    private fun rememberReported(poolKey: String, version: String) = synchronized(prefsLock) {
        val now = prefs.getStringSet(REPORTED, emptySet()).orEmpty()
        prefs.edit().putStringSet(REPORTED, now + "$poolKey:$version").apply()
    }

    private suspend fun save(key: String, transcript: Transcript) = withContext(Dispatchers.IO) {
        folder.mkdirs()
        // Written aside and moved in, so a reader never sees half a file.
        val temp = File(folder, "$key.part")
        temp.writeText(TranscriptFile.write(transcript))
        if (!temp.renameTo(fileFor(key))) {
            fileFor(key).delete()
            temp.renameTo(fileFor(key))
        }
        _changes.update { it + 1 }
    }

    fun delete(episode: Episode) {
        if (fileFor(keyFor(episode)).delete()) _changes.update { it + 1 }
    }

    /** How many transcripts are kept, and their size in bytes. */
    fun usage(): Pair<Int, Long> {
        val files = folder.listFiles { f -> f.name.endsWith(".vtt") }.orEmpty()
        return files.size to files.sumOf { it.length() }
    }

    fun clear() {
        folder.listFiles().orEmpty().forEach { it.delete() }
        missed.clear()
        _changes.update { it + 1 }
    }

    private companion object {
        /** How long the pool having nothing for an episode is believed before asking again. */
        const val MISS_MS = 10 * 60_000L
        const val SHARED = "shared"
        const val REPORTED = "reported"
    }
}
