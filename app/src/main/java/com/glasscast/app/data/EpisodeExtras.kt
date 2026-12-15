package com.glasscast.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class Chapter(
    val startMs: Long,
    val title: String,
    val imageUrl: String = ""
)

data class TranscriptCue(
    val startMs: Long,
    val text: String,
    /** When the line ends, or -1 where the source doesn't say (the next line's start stands in). */
    val endMs: Long = -1L,
    /** Who's talking, where the source says: a WebVTT <v> tag, a JSON "speaker", Deepgram's diarization. */
    val speaker: String = "",
    /**
     * When each word is said, where the source says (Groq, Deepgram, a WebVTT
     * file with inline times, a word-by-word JSON transcript). Empty
     * otherwise, and TranscriptFlow works the words' times out from the line's.
     */
    val words: List<TranscriptWord> = emptyList()
)

/** One word and when it's said. [endMs] is -1 where only the start is known. */
data class TranscriptWord(val startMs: Long, val endMs: Long, val text: String)

/**
 * Chapters and transcripts, where the feed publishes them.
 *
 * This is Podcasting 2.0 only, and worth being blunt about: the iTunes Search
 * API exposes neither, and nothing generates them for shows that don't ship
 * them. In practice a minority of feeds carry <podcast:chapters> and fewer
 * carry <podcast:transcript>, so the UI has to treat both as absent by default
 * rather than as a section that's merely empty.
 *
 * ID3 chapters embedded in the audio file are the other source, but reading
 * them means fetching enough of the file to parse its tags — that belongs with
 * downloads, not here.
 */
object EpisodeExtras {

    suspend fun fetchChapters(url: String): List<Chapter> = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext emptyList()
        val body = get(url) ?: return@withContext emptyList()
        try {
            val arr = JSONObject(body).optJSONArray("chapters") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title")
                    if (title.isBlank()) continue
                    // startTime is seconds, and often fractional.
                    add(
                        Chapter(
                            startMs = (o.optDouble("startTime", 0.0) * 1000).toLong(),
                            title = title,
                            imageUrl = o.optString("img")
                        )
                    )
                }
            }.sortedBy { it.startMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * SRT, WebVTT, or Podcasting 2.0 JSON — told apart by content, since
     * feeds' declared types are unreliable.
     */
    suspend fun fetchTranscript(url: String): List<TranscriptCue> = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext emptyList()
        val body = get(url) ?: return@withContext emptyList()
        parseTranscript(body)
    }

    /**
     * Any of the three formats, from text already in hand: a feed's transcript
     * or one of GlassCast's own (always WebVTT, see Transcripts).
     */
    fun parseTranscript(body: String): List<TranscriptCue> {
        if (body.trimStart().startsWith("{")) return parseJsonTranscript(body)
        return try {
            val cues = mutableListOf<TranscriptCue>()
            var pendingStart = -1L
            var pendingEnd = -1L
            var speaker = ""
            val text = StringBuilder()
            // The cue as written, tags and all, for its inline word times.
            val written = StringBuilder()

            fun flush() {
                if (pendingStart >= 0 && text.isNotBlank()) {
                    val words = inlineWords(written.toString(), pendingStart, pendingEnd)
                    cues += TranscriptCue(pendingStart, text.toString().trim(), pendingEnd, speaker, words)
                }
                pendingStart = -1L
                pendingEnd = -1L
                speaker = ""
                text.setLength(0)
                written.setLength(0)
            }

            body.lineSequence().forEach { raw ->
                val line = raw.trim()
                when {
                    line.isEmpty() -> flush()
                    line.contains("-->") -> {
                        flush()
                        pendingStart = parseCueTime(line.substringBefore("-->").trim())
                        // "00:00:04.200 align:start" — settings can follow the end time.
                        pendingEnd = parseCueTime(line.substringAfter("-->").trim().substringBefore(' '))
                    }
                    // Cue numbers in SRT, the WEBVTT header, NOTE and STYLE blocks.
                    pendingStart < 0 -> Unit
                    else -> {
                        VOICE.find(line)?.let { if (speaker.isEmpty()) speaker = it.groupValues[1].trim() }
                        if (text.isNotEmpty()) text.append(' ')
                        text.append(stripTags(line))
                        if (written.isNotEmpty()) written.append(' ')
                        written.append(line)
                    }
                }
            }
            flush()
            cues
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** A WebVTT voice span, "<v Speaker 1>" or "<v.loud Ana>". */
    private val VOICE = Regex("""<v(?:\.[\w.]+)?\s+([^>]+)>""")

    /** A WebVTT inline time, "<00:00:01.400>": the words after it are said from then. */
    private val INLINE_TIME = Regex("""<((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})>""")

    /**
     * The words of a cue with inline times (karaoke-style WebVTT, and
     * GlassCast's own files): each word starts at the time before it, the
     * first at the cue's start; words between two times share the stretch
     * evenly. Empty when the cue has no inline times.
     */
    internal fun inlineWords(raw: String, startMs: Long, endMs: Long): List<TranscriptWord> {
        val marks = INLINE_TIME.findAll(raw).toList()
        if (marks.isEmpty()) return emptyList()
        val chunks = mutableListOf<Pair<Long, String>>()
        var at = startMs
        var from = 0
        for (m in marks) {
            chunks += at to raw.substring(from, m.range.first)
            at = parseCueTime(m.groupValues[1].replace(',', '.'))
            from = m.range.last + 1
        }
        chunks += at to raw.substring(from)
        val starts = mutableListOf<Pair<Long, String>>()
        chunks.forEachIndexed { i, (time, chunk) ->
            val words = stripTags(chunk).split(SPACE).filter { it.isNotBlank() }
            if (words.isEmpty()) return@forEachIndexed
            val until = chunks.getOrNull(i + 1)?.first ?: if (endMs > time) endMs else time + 300L * words.size
            val step = (until - time).coerceAtLeast(0L) / words.size
            words.forEachIndexed { k, word -> starts += (time + k * step) to word }
        }
        return starts.mapIndexed { i, (time, word) ->
            val next = starts.getOrNull(i + 1)?.first
            val end = when {
                next != null && next > time -> next
                endMs > time && next == null -> endMs
                else -> time + 300L
            }
            TranscriptWord(time, end, word)
        }
    }

    private val SPACE = Regex("\\s+")

    /**
     * The Podcasting 2.0 JSON transcript: `{"segments": [{"startTime", "body",
     * "speaker"?}, …]}`, times in seconds. Hosts often emit one segment per
     * word or phrase, which would make a list you can't read, so segments are
     * joined into lines that end at a full stop, a change of speaker, or about
     * twelve seconds — close to how SRT files break.
     */
    private fun parseJsonTranscript(body: String): List<TranscriptCue> = try {
        val segments = org.json.JSONObject(body).optJSONArray("segments")
        val pieces = mutableListOf<CuePiece>()
        if (segments != null) {
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONObject(i) ?: continue
                val words = seg.optString("body").trim()
                if (words.isEmpty()) continue
                val at = (seg.optDouble("startTime", -1.0) * 1000).toLong().coerceAtLeast(0L)
                val until = (seg.optDouble("endTime", -1.0) * 1000).toLong()
                pieces += CuePiece(at, until, words, seg.optString("speaker"), spread(words, at, until))
            }
        }
        joinPieces(pieces)
    } catch (_: Exception) {
        emptyList()
    }

    /** A stretch of speech before it's joined into a line: a word, a phrase, a sentence. */
    data class CuePiece(
        val startMs: Long,
        val endMs: Long,
        val text: String,
        val speaker: String = "",
        val words: List<TranscriptWord> = emptyList()
    )

    /** [text]'s words over [startMs]..[endMs], evenly: a segment's best guess at its own words. */
    internal fun spread(text: String, startMs: Long, endMs: Long): List<TranscriptWord> {
        val words = text.split(SPACE).filter { it.isNotBlank() }
        if (words.isEmpty() || endMs <= startMs) return emptyList()
        val step = (endMs - startMs) / words.size
        return words.mapIndexed { i, w ->
            TranscriptWord(startMs + i * step, if (i == words.lastIndex) endMs else startMs + (i + 1) * step, w)
        }
    }

    /**
     * Joins pieces into lines you can read along with: a line ends at a change
     * of speaker, at the end of a sentence once it's long enough to be worth a
     * line of its own, or at about twelve seconds whatever happens. Used for
     * JSON transcripts and for what the transcription services send back.
     */
    fun joinPieces(pieces: List<CuePiece>): List<TranscriptCue> {
        val cues = mutableListOf<TranscriptCue>()
        var start = -1L
        var end = -1L
        var speaker = ""
        val text = StringBuilder()
        val pieceWords = mutableListOf<TranscriptWord>()
        fun flush() {
            if (start >= 0 && text.isNotBlank()) cues += TranscriptCue(start, text.toString().trim(), end, speaker, pieceWords.toList())
            start = -1L
            end = -1L
            text.setLength(0)
            pieceWords.clear()
        }
        for (piece in pieces.sortedBy { it.startMs }) {
            val words = piece.text.trim()
            if (words.isEmpty()) continue
            if (piece.speaker.isNotEmpty() && piece.speaker != speaker && text.isNotEmpty()) flush()
            if (piece.speaker.isNotEmpty()) speaker = piece.speaker
            if (start < 0) start = piece.startMs
            if (text.isNotEmpty()) text.append(' ')
            text.append(words)
            pieceWords += piece.words
            if (piece.endMs > end) end = piece.endMs
            val last = words.last()
            val sentenceEnds = last == '.' || last == '?' || last == '!' || last == '。' || last == '…'
            val span = (if (end > 0) end else piece.startMs) - start
            val worthALine = span >= 2_000 || text.length >= 30
            if ((sentenceEnds && worthALine) || span > 12_000 || text.length > 220) flush()
        }
        flush()
        return cues
    }

    /** "00:01:23,456" or "01:23.456". */
    private fun parseCueTime(raw: String): Long {
        val normalized = raw.replace(',', '.')
        val parts = normalized.split(":").mapNotNull { it.trim().toDoubleOrNull() }
        return when (parts.size) {
            3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000).toLong()
            2 -> ((parts[0] * 60 + parts[1]) * 1000).toLong()
            1 -> (parts[0] * 1000).toLong()
            else -> -1L
        }
    }

    /** Markup off, and WebVTT's escapes back to characters (&amp; last, so "&amp;lt;" stays "&lt;"). */
    private fun stripTags(s: String) = s.replace(Regex("<[^>]*>"), "")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
        .replace("&lrm;", "").replace("&rlm;", "").replace("&amp;", "&")
        .trim()

    private fun get(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "GlassCast/0.1 (Android)")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Timestamps written into show notes — "01:23:45 Topic" — are the fallback
     * when a feed publishes no chapters at all, which is most of them. Not as
     * good as real chapter data, but it's what hosts actually write.
     */
    private val NOTE_TIMESTAMP = Regex("""(?m)^\s*\(?(\d{1,2}:\d{2}(?::\d{2})?)\)?\s*[-–—:]?\s*(.{2,100})$""")

    fun chaptersFromNotes(description: String): List<Chapter> {
        val plain = description
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]*>"), "")
        return NOTE_TIMESTAMP.findAll(plain)
            .mapNotNull { match ->
                val time = parseCueTime(match.groupValues[1])
                val title = match.groupValues[2].trim().trim('-', '–', '—', ':', ' ')
                if (time < 0 || title.isBlank()) null else Chapter(time, title)
            }
            .distinctBy { it.startMs }
            .sortedBy { it.startMs }
            .toList()
    }

    fun formatChapterTime(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }
}
