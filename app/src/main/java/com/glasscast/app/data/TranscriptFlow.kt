package com.glasscast.app.data

/** A word's place in its [TranscriptLine]: when it's said, and where it is in the line's text. */
data class LineWord(val startMs: Long, val endMs: Long, val from: Int, val to: Int)

/** One match of a search through a transcript: which line, and where in its text. */
data class TranscriptMatch(val line: Int, val range: IntRange)

/** One line of a transcript as it's read: about a sentence, one speaker, every word timed. */
data class TranscriptLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val speaker: String,
    val words: List<LineWord>
)

/**
 * A transcript as lines to read along with, the way lyrics are shown: about a
 * sentence each, so the one being said is short enough to take in at a glance,
 * with every word timed so it can light as it's spoken.
 *
 * Transcripts arrive in all sizes — a show's own in subtitle fragments or
 * long paragraphs, a service's in segments — so they're broken into words and
 * flowed into lines afresh. A line ends at the end of a sentence (once it's a
 * few words long), when someone else starts talking, at a long pause, or, for
 * a sentence that runs on, at a comma once it's long enough to want breaking.
 *
 * Words come with times from Groq, Deepgram and karaoke-style WebVTT; for
 * the rest they're shared across their cue in proportion to their length,
 * which is close for steady speech.
 */
object TranscriptFlow {

    /** About three or four lines of the reader's type on a phone. */
    private const val LONGEST = 90
    /** A sentence shorter than this joins the next one ("Yeah. Right."). */
    private const val SHORTEST = 14
    /** Silence this long starts a new line. */
    private const val PAUSE_MS = 1_200L
    /** Where a run-on line may break at a comma: not before this many characters. */
    private const val COMMA_AFTER = 30

    private data class Timed(val start: Long, val end: Long, val text: String, val speaker: String)

    fun lines(cues: List<TranscriptCue>): List<TranscriptLine> = flow(timedWords(cues))

    /** Every place [query] appears in [lines], in reading order; case doesn't matter. */
    fun matches(lines: List<TranscriptLine>, query: String): List<TranscriptMatch> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<TranscriptMatch>()
        lines.forEachIndexed { i, line ->
            var from = 0
            while (true) {
                val at = line.text.indexOf(q, from, ignoreCase = true)
                if (at < 0) break
                out += TranscriptMatch(i, at until at + q.length)
                from = at + q.length
            }
        }
        return out
    }

    private fun timedWords(cues: List<TranscriptCue>): List<Timed> {
        val out = ArrayList<Timed>()
        cues.forEachIndexed { i, cue ->
            val next = cues.getOrNull(i + 1)?.startMs ?: -1L
            val end = when {
                cue.endMs > cue.startMs -> cue.endMs
                next > cue.startMs -> next
                else -> cue.startMs + (cue.text.length * 65L).coerceAtLeast(1_000L)
            }
            if (cue.words.isNotEmpty()) {
                cue.words.forEachIndexed { k, w ->
                    val text = w.text.trim()
                    if (text.isEmpty()) return@forEachIndexed
                    val following = cue.words.getOrNull(k + 1)?.startMs ?: end
                    val wEnd = when {
                        w.endMs > w.startMs -> w.endMs
                        following > w.startMs -> following
                        else -> w.startMs + 250
                    }
                    out += Timed(w.startMs, wEnd, text, cue.speaker)
                }
            } else {
                val tokens = cue.text.split(SPACE).filter { it.isNotBlank() }
                if (tokens.isEmpty()) return@forEachIndexed
                // A word's share is its length plus a little for the gap after it.
                val weights = tokens.map { it.length + 2 }
                val total = weights.sum().toDouble()
                val span = (end - cue.startMs).coerceAtLeast(tokens.size * 120L).toDouble()
                var t = cue.startMs.toDouble()
                tokens.forEachIndexed { k, token ->
                    val d = span * weights[k] / total
                    out += Timed(t.toLong(), (t + d).toLong(), token, cue.speaker)
                    t += d
                }
            }
        }
        // Stable: words said at the same moment keep their order.
        return out.sortedBy { it.start }
    }

    private fun flow(words: List<Timed>): List<TranscriptLine> {
        val lines = ArrayList<TranscriptLine>()
        var line = ArrayList<Timed>()
        fun emit(of: List<Timed>) {
            if (of.isNotEmpty()) lines += build(of)
        }
        for (w in words) {
            val prev = line.lastOrNull()
            if (prev != null) {
                val newSpeaker = w.speaker != prev.speaker
                val pause = w.start - prev.end >= PAUSE_MS && line.size >= 3
                if (newSpeaker || pause) {
                    emit(line)
                    line = ArrayList()
                }
            }
            line += w
            if (endsSentence(w.text) && (length(line) >= SHORTEST || line.size >= 3)) {
                emit(line)
                line = ArrayList()
                continue
            }
            if (length(line) > LONGEST) {
                // Break a run-on sentence at its last comma that leaves a
                // decent line, else just before this word.
                val cut = (line.size - 2 downTo 1).firstOrNull { k ->
                    endsClause(line[k].text) && length(line.subList(0, k + 1)) >= COMMA_AFTER
                }
                if (cut != null) {
                    emit(line.subList(0, cut + 1).toList())
                    line = ArrayList(line.subList(cut + 1, line.size))
                } else {
                    val last = line.removeAt(line.lastIndex)
                    emit(line)
                    line = arrayListOf(last)
                }
            }
        }
        emit(line)
        return lines
    }

    private fun build(of: List<Timed>): TranscriptLine {
        val text = StringBuilder()
        val words = ArrayList<LineWord>(of.size)
        of.forEachIndexed { i, w ->
            if (i > 0 && spaced(of[i - 1].text, w.text)) text.append(' ')
            val from = text.length
            text.append(w.text)
            words += LineWord(w.start, maxOf(w.end, w.start), from, text.length)
        }
        return TranscriptLine(of.first().start, of.maxOf { maxOf(it.end, it.start) }, text.toString(), of.first().speaker, words)
    }

    private fun length(of: List<Timed>) = of.sumOf { it.text.length } + (of.size - 1).coerceAtLeast(0)

    /** Sentence-final punctuation, looking past closing quotes and brackets. */
    private fun endsSentence(word: String): Boolean {
        val bare = word.trimEnd('"', '\'', '”', '’', ')', ']', '»')
        val last = bare.lastOrNull() ?: return false
        return last in ".?!…。？！"
    }

    private fun endsClause(word: String): Boolean {
        val last = word.trimEnd('"', '\'', '”', '’', ')').lastOrNull() ?: return false
        return last in ",;:—–、，"
    }

    /** Chinese and Japanese write words without spaces between them; everything else gets one. */
    private fun spaced(before: String, after: String): Boolean {
        val a = before.lastOrNull() ?: return true
        val b = after.firstOrNull() ?: return true
        return !(unspaced(a) && unspaced(b))
    }

    private fun unspaced(c: Char): Boolean = when (Character.UnicodeScript.of(c.code)) {
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> true
        else -> c in "。、，！？「」"
    }

    private val SPACE = Regex("\\s+")
}
