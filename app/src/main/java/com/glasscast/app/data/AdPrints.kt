package com.glasscast.app.data

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.glasscast.app.GlassCastApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteOrder

/**
 * Skip ads by repetition (2.2): finds the ads in downloaded episodes by
 * hearing them again elsewhere. See AdPrintMath for how a fingerprint is
 * made and matched, and AdRules for which repeats count as ads.
 *
 * Each downloaded episode is decoded on the phone and fingerprinted once
 * (AdPrintWorker, in the background). Its print is compared with the prints
 * of the other episodes kept here, and with the library of ads already
 * caught. Every stretch it shares is recorded on both episodes, and both
 * get their ad breaks worked out again; an ad found this way is added to
 * the library, so it's known after the episodes it came from are gone.
 *
 * Nothing leaves the phone. Prints live in no-backup storage: the last
 * [PRINT_BUDGET] bytes of episodes (about 25 hours), plus up to [MAX_CLIPS]
 * ads. The breaks found belong to the downloaded file: they carry its
 * length, so a streamed copy (with other ads in other places) never uses
 * them (AdBreak.onlyIfLengthMs).
 */
class AdPrints(private val app: GlassCastApp) {

    /** What's known about one analyzed episode. */
    data class Record(
        val guid: String,
        val show: String,
        val durationMs: Long,
        val analyzedAt: Long,
        /** Size of its print on disk; 0 once the print has been let go. */
        val printBytes: Long,
        val repeats: List<AdRules.Repeat>,
        val ads: List<LongRange>,
        /** Its intro and outro (2.6), at most one of each. */
        val edges: List<LongRange> = emptyList()
    )

    /** An ad in the library: [id] in the packed times, its length, and when it last matched. */
    private data class Clip(val id: Int, val frames: Int, val lastHit: Long)

    private val dir = File(app.noBackupFilesDir, "adprints")
    private val printDir = File(dir, "p")
    private val indexFile = File(dir, "index.json")
    private val libraryFile = File(dir, "library.bin")
    private val lock = Mutex()
    private val ready = kotlinx.coroutines.CompletableDeferred<Unit>()

    private val _records = MutableStateFlow<Map<String, Record>>(emptyMap())
    val records: StateFlow<Map<String, Record>> = _records.asStateFlow()
    private var clips = HashMap<Int, Clip>()
    private var nextClip = 1
    private var loaded = false

    private val _changed = MutableSharedFlow<String>(extraBufferCapacity = 32)
    /** Episodes whose breaks just changed (the playing one may need them). */
    val changed: SharedFlow<String> = _changed.asSharedFlow()

    init {
        // The index is small; it's read once, off the main thread.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            runCatching { ensureLoaded() }
            ready.complete(Unit)
        }
    }

    /** Waits for the index to be read (quick: once per process). */
    suspend fun awaitLoaded() = ready.await()

    /** The breaks found in [guid]'s downloaded file. */
    fun breaksFor(guid: String): List<AdBreak> {
        val r = _records.value[guid] ?: return emptyList()
        return r.ads.map { AdBreak(it.first, it.last, onlyIfLengthMs = r.durationMs) }
    }

    /** The intro and outro found in [guid]'s downloaded file (2.6), as breaks of that length. */
    fun edgesFor(guid: String): List<AdBreak> {
        val r = _records.value[guid] ?: return emptyList()
        return r.edges.map { AdBreak(it.first, it.last, onlyIfLengthMs = r.durationMs) }
    }

    fun analyzed(guid: String): Boolean = guid in _records.value

    /**
     * Fingerprints every downloaded episode not done yet, [first] first
     * (the one playing). One at a time; stops when the work is cancelled.
     */
    suspend fun analyzePending(first: String? = null) = lock.withLock {
        withContext(Dispatchers.Default) {
            ready.await()
            val done = app.downloads.entries.value.values
                .filter { it.state == DownloadState.DONE && it.guid !in _records.value }
                .sortedWith(compareBy<DownloadEntry> { it.guid != first }.thenBy { it.addedAt })
            for (entry in done) {
                currentCoroutineContext().ensureActive()
                if (!app.settings.fingerprinting) break
                val file = app.downloads.fileFor(entry.guid) ?: continue
                runCatching { analyze(entry.guid, entry.feedUrl, file) }
                    .onFailure { android.util.Log.w(TAG, "Couldn't fingerprint '${entry.title}'", it) }
            }
            forgetGone()
        }
    }

    /** Whether any downloaded episode is still waiting to be fingerprinted. */
    fun hasPending(): Boolean = app.downloads.entries.value.values.any {
        it.state == DownloadState.DONE && it.guid !in _records.value
    }

    // ------------------------------------------------------------- one episode

    private suspend fun analyze(guid: String, show: String, file: File) {
        val print = decodeAndPrint(file) ?: run {
            // Unreadable: recorded as done with nothing, so it isn't retried forever.
            putRecord(Record(guid, show, 0L, now(), 0L, emptyList(), emptyList()))
            save()
            return
        }
        val durationMs = print.frames * AudioPrint.FRAME_MS
        val repeats = ArrayList<AdRules.Repeat>()
        val mirrored = HashMap<String, MutableList<AdRules.Repeat>>()

        // Against every other episode still holding a print.
        val others = _records.value.values.filter { it.guid != guid && it.printBytes > 0 }
        for (other in others) {
            currentCoroutineContext().ensureActive()
            val theirs = AudioPrint.read(printFile(other.guid)) ?: continue
            for (m in PrintMatcher.runs(PrintMatcher.pairs(print, theirs))) {
                val start = m.startFrame * AudioPrint.FRAME_MS
                val end = (m.endFrame + 2) * AudioPrint.FRAME_MS
                repeats += AdRules.Repeat(start, end, other.guid, other.show)
                val offset = PrintMatcher.offsetOf(m.group) * AudioPrint.FRAME_MS
                mirrored.getOrPut(other.guid) { ArrayList() } +=
                    AdRules.Repeat(start + offset, end + offset, guid, show)
            }
        }

        // Against the ads already caught.
        val library = if (clips.isEmpty()) null else AudioPrint.read(libraryFile)
        if (library != null) {
            val hit = now()
            for (m in PrintMatcher.runs(PrintMatcher.pairs(print, library, clips = true))) {
                val id = PrintMatcher.clipOf(m.group)
                val clip = clips[id] ?: continue
                repeats += AdRules.Repeat(
                    m.startFrame * AudioPrint.FRAME_MS,
                    (m.endFrame + 2) * AudioPrint.FRAME_MS,
                    "clip:$id",
                    AdRules.CLIP_SHOW
                )
                clips[id] = clip.copy(lastHit = hit)
            }
        }

        val stored = printFile(guid)
        print.write(stored)
        putRecord(Record(guid, show, durationMs, now(), stored.length(), repeats, emptyList()))
        // The other side of every repeat, on the episodes it was found in
        // (replacing any from an earlier look at this episode).
        mirrored.forEach { (otherGuid, found) ->
            val r = _records.value[otherGuid] ?: return@forEach
            putRecord(r.copy(repeats = r.repeats.filter { it.other != guid } + found))
        }
        val touched = listOf(guid) + mirrored.keys
        touched.forEach { recompute(it) }

        // New ads go into the library, from this episode's print.
        val mine = _records.value[guid]
        if (mine != null) addToLibrary(print, mine)

        prune()
        save()
        touched.forEach { _changed.tryEmit(it) }
    }

    private fun recompute(guid: String) {
        val r = _records.value[guid] ?: return
        val showEpisodes = _records.value.values.count { it.show == r.show && it.printBytes > 0 }
        val ads = AdRules.ads(r.show, r.durationMs, r.repeats, showEpisodes)
        putRecord(r.copy(ads = ads, edges = AdRules.edges(r.show, r.durationMs, r.repeats, showEpisodes, ads)))
    }

    /** This episode's ads that the library doesn't already hold, added to it. */
    private fun addToLibrary(print: AudioPrint, record: Record) {
        val known = record.repeats.filter { it.clip }
        val fresh = record.ads.filter { ad ->
            known.none { k -> minOf(k.endMs, ad.last) - maxOf(k.startMs, ad.first) > (ad.last - ad.first) / 2 }
        }
        if (fresh.isEmpty()) return
        val current = AudioPrint.read(libraryFile)
        val hashes = ArrayList<IntArray>()
        val times = ArrayList<IntArray>()
        current?.let { hashes += it.hashes; times += it.times }
        for (ad in fresh) {
            val from = (ad.first / AudioPrint.FRAME_MS).toInt()
            val to = (ad.last / AudioPrint.FRAME_MS).toInt()
            // An ad break can be several ads back to back; one clip covers it
            // as long as it fits the library's frame field (4 minutes).
            if (to - from !in PrintMatcher.MIN_FRAMES..4_000) continue
            val slice = print.slice(from, to)
            val id = nextClip++
            clips[id] = Clip(id, slice.frames, now())
            hashes += slice.hashes
            times += IntArray(slice.size) { (id shl 12) or slice.times[it] }
        }
        writeLibrary(hashes, times)
    }

    private fun writeLibrary(hashes: List<IntArray>, times: List<IntArray>) {
        val n = hashes.sumOf { it.size }
        val h = IntArray(n)
        val t = IntArray(n)
        var p = 0
        for (k in hashes.indices) {
            hashes[k].copyInto(h, p)
            times[k].copyInto(t, p)
            p += hashes[k].size
        }
        AudioPrint.sorted(h, t, n, 0).write(libraryFile)
    }

    // ------------------------------------------------------------- keeping it small

    private fun prune() {
        // Episodes' prints: the newest, up to the budget.
        var total = 0L
        _records.value.values.sortedByDescending { it.analyzedAt }.forEach { r ->
            if (r.printBytes <= 0) return@forEach
            total += r.printBytes
            if (total > PRINT_BUDGET) {
                printFile(r.guid).delete()
                putRecord(r.copy(printBytes = 0L))
            }
        }
        // The library: the ads heard most recently, up to the cap.
        if (clips.size > MAX_CLIPS) {
            val keep = clips.values.sortedByDescending { it.lastHit }.take(MAX_CLIPS).map { it.id }.toSet()
            val library = AudioPrint.read(libraryFile)
            clips = HashMap(clips.filterKeys { it in keep })
            if (library != null) {
                val idx = (0 until library.size).filter { (library.times[it] ushr 12) in keep }
                writeLibrary(
                    listOf(IntArray(idx.size) { library.hashes[idx[it]] }),
                    listOf(IntArray(idx.size) { library.times[idx[it]] })
                )
            }
        }
    }

    /** Records of episodes no longer downloaded, whose prints are gone too, are no use to anyone. */
    private fun forgetGone() {
        val downloaded = app.downloads.entries.value.keys
        val gone = _records.value.values.filter { it.guid !in downloaded && it.printBytes <= 0 }
        if (gone.isEmpty()) return
        _records.value = _records.value - gone.map { it.guid }.toSet()
        save()
    }

    // ------------------------------------------------------------- decoding

    /**
     * The file's audio, decoded on the phone (MediaCodec), mixed to mono
     * at 8 kHz and fingerprinted as it goes: an hour never sits in memory.
     */
    private suspend fun decodeAndPrint(file: File): AudioPrint? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            val builder = PrintBuilder()
            var resampler = MonoResampler(format.getInteger(MediaFormat.KEY_SAMPLE_RATE)) { b, n -> builder.feed(b, n) }
            var shorts = ShortArray(0)
            var floats = FloatArray(0)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idle = 0
            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex) ?: continue
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex >= 0 -> {
                        idle = 0
                        val buffer = codec.getOutputBuffer(outIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            buffer.order(ByteOrder.nativeOrder())
                            if (floatPcm) {
                                val fb = buffer.asFloatBuffer()
                                val n = fb.remaining()
                                if (floats.size < n) floats = FloatArray(n)
                                fb.get(floats, 0, n)
                                resampler.feedFloats(floats, n, channels)
                            } else {
                                val sb = buffer.asShortBuffer()
                                val n = sb.remaining()
                                if (shorts.size < n) shorts = ShortArray(n)
                                sb.get(shorts, 0, n)
                                resampler.feedShorts(shorts, n, channels)
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = codec.outputFormat
                        channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        floatPcm = out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            out.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        // The decoder's own rate wins over the container's.
                        resampler.flush()
                        resampler = MonoResampler(out.getInteger(MediaFormat.KEY_SAMPLE_RATE)) { b, n -> builder.feed(b, n) }
                    }
                    // A decoder that stops answering doesn't hold the job forever.
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone -> if (++idle > 300) outputDone = true
                }
            }
            resampler.flush()
            return builder.finish().takeIf { it.frames > PrintMatcher.MIN_FRAMES }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            android.util.Log.w(TAG, "Decode failed for ${file.name}", e)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    // ------------------------------------------------------------- the index

    private fun printFile(guid: String): File = File(printDir, sha1(guid) + ".print")

    private fun putRecord(r: Record) {
        _records.value = _records.value + (r.guid to r)
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        if (!indexFile.exists()) return
        runCatching {
            val root = JSONObject(indexFile.readText())
            nextClip = root.optInt("nextClip", 1)
            val eps = root.optJSONArray("episodes") ?: JSONArray()
            val out = HashMap<String, Record>()
            for (i in 0 until eps.length()) {
                val o = eps.optJSONObject(i) ?: continue
                val reps = o.optJSONArray("repeats") ?: JSONArray()
                val ads = o.optJSONArray("ads") ?: JSONArray()
                val edges = o.optJSONArray("edges") ?: JSONArray()
                val r = Record(
                    guid = o.optString("guid"),
                    show = o.optString("show"),
                    durationMs = o.optLong("duration"),
                    analyzedAt = o.optLong("at"),
                    printBytes = o.optLong("bytes"),
                    repeats = (0 until reps.length()).mapNotNull { k ->
                        val x = reps.optJSONObject(k) ?: return@mapNotNull null
                        AdRules.Repeat(x.optLong("s"), x.optLong("e"), x.optString("o"), x.optString("show"))
                    },
                    ads = (0 until ads.length()).mapNotNull { k ->
                        val x = ads.optJSONArray(k) ?: return@mapNotNull null
                        x.optLong(0)..x.optLong(1)
                    },
                    edges = (0 until edges.length()).mapNotNull { k ->
                        val x = edges.optJSONArray(k) ?: return@mapNotNull null
                        x.optLong(0)..x.optLong(1)
                    }
                )
                if (r.guid.isNotBlank()) out[r.guid] = r
            }
            val lib = root.optJSONArray("clips") ?: JSONArray()
            for (i in 0 until lib.length()) {
                val o = lib.optJSONObject(i) ?: continue
                val c = Clip(o.optInt("id"), o.optInt("frames"), o.optLong("hit"))
                clips[c.id] = c
            }
            _records.value = out
        }
    }

    private fun save() {
        runCatching {
            dir.mkdirs()
            val root = JSONObject()
            root.put("version", 1)
            root.put("nextClip", nextClip)
            root.put("episodes", JSONArray().apply {
                _records.value.values.forEach { r ->
                    put(JSONObject().apply {
                        put("guid", r.guid)
                        put("show", r.show)
                        put("duration", r.durationMs)
                        put("at", r.analyzedAt)
                        put("bytes", r.printBytes)
                        put("repeats", JSONArray().apply {
                            r.repeats.forEach { x ->
                                put(JSONObject().put("s", x.startMs).put("e", x.endMs).put("o", x.other).put("show", x.otherShow))
                            }
                        })
                        put("ads", JSONArray().apply { r.ads.forEach { put(JSONArray().put(it.first).put(it.last)) } })
                        put("edges", JSONArray().apply { r.edges.forEach { put(JSONArray().put(it.first).put(it.last)) } })
                    })
                }
            })
            root.put("clips", JSONArray().apply {
                clips.values.forEach { put(JSONObject().put("id", it.id).put("frames", it.frames).put("hit", it.lastHit)) }
            })
            val tmp = File(dir, "index.json.part")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(indexFile)) {
                indexFile.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    private fun now() = System.currentTimeMillis()

    private fun sha1(s: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "GlassCastAdPrints"
        /** Episodes' prints kept for comparing: about 25 hours of audio. */
        const val PRINT_BUDGET = 48L * 1024 * 1024
        const val MAX_CLIPS = 400
    }
}
