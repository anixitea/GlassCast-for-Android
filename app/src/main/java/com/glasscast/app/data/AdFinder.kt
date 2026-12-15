package com.glasscast.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

/**
 * An ad break, in episode time.
 *
 * [onlyIfLengthMs]: the times belong to a file of that length — SponsorBlock
 * marks a YouTube video — and are used only when the file playing matches it
 * within [LENGTH_TOLERANCE_MS]. A different cut, or the RSS audio with ads
 * inserted, would skip the wrong minutes. Null: the times come from the
 * feed's own chapters or transcript and apply as they are.
 */
data class AdBreak(val startMs: Long, val endMs: Long, val onlyIfLengthMs: Long? = null) {
    fun fits(lengthMs: Long): Boolean =
        onlyIfLengthMs == null || (lengthMs > 0 && kotlin.math.abs(lengthMs - onlyIfLengthMs) <= LENGTH_TOLERANCE_MS)

    companion object {
        const val LENGTH_TOLERANCE_MS = 3_000L
    }
}

/** The breaks that apply to a file this long, joined where they overlap (they all hold for it now). */
fun List<AdBreak>.usable(lengthMs: Long): List<AdBreak> =
    AdFinder.merge(filter { it.fits(lengthMs) }.map { if (it.onlyIfLengthMs == null) it else it.copy(onlyIfLengthMs = null) })

/**
 * Finds ad breaks from what a feed publishes about an episode — its chapters
 * and its transcript. Nothing is listened to or uploaded.
 *
 * **Chapters** named like an ad ("Sponsor", "Ad break", "Mid-roll", "A word
 * from…") are breaks, start to the next chapter.
 *
 * **Transcripts**: a break opens on a sponsor line ("brought to you by",
 * "support for this podcast comes from"…) and runs to a line that returns to
 * the show ("back to the show"), or else to the last ad-sounding line after it
 * (promo codes, "dot com", free trials). An opener with nothing ad-like after
 * it is a mention, not a read, and is left alone. Breaks shorter than 10 s or
 * longer than 3 minutes are dropped as misreads. (2.6: phrases are found
 * across a line break, a read that fits in its opener's line counts, and a
 * break starts on the opener's word.)
 *
 * (SponsorBlock was tried in 1.4 and parked — docs/parked/. [AdBreak.onlyIfLengthMs]
 * is its length check, kept for when it returns.)
 *
 * The honest limit: many hosts insert ads per download. Their times are
 * whatever the published transcript and chapters say, which is right for ads
 * the hosts read themselves and can be off for inserted ones. Most feeds
 * publish neither, and then nothing is found.
 */
object AdFinder {

    /**
     * [transcript] is where the episode's transcript comes from (2.5:
     * Transcripts, so one a listener made counts as much as the show's own);
     * without it, the feed's.
     */
    suspend fun find(
        episode: Episode,
        transcript: (suspend (Episode) -> Transcript?)? = null
    ): List<AdBreak> = coroutineScope {
        val chapters = async {
            if (episode.chaptersUrl.isBlank()) emptyList()
            else runCatching { EpisodeExtras.fetchChapters(episode.chaptersUrl) }.getOrDefault(emptyList())
        }
        val spoken = async {
            if (transcript != null) {
                runCatching { transcript(episode) }.getOrNull()?.let(::fromTranscript).orEmpty()
            } else if (episode.transcriptUrl.isBlank()) {
                emptyList()
            } else {
                fromTranscript(runCatching { EpisodeExtras.fetchTranscript(episode.transcriptUrl) }.getOrDefault(emptyList()))
            }
        }
        merge(fromChapters(chapters.await(), episode.durationMs) + spoken.await())
    }

    /**
     * The breaks in a kept transcript. One shared by another listener was
     * timed against their copy of the episode, which can have other ads
     * stitched in; its breaks only count for audio the same length as theirs,
     * and not at all when that length isn't known.
     */
    fun fromTranscript(transcript: Transcript): List<AdBreak> {
        if (transcript.source != TranscriptSource.COMMUNITY) return fromTranscript(transcript.cues)
        if (transcript.audioMs <= 0) return emptyList()
        return fromTranscript(transcript.cues).map { it.copy(onlyIfLengthMs = transcript.audioMs) }
    }

    private val chapterWords = Regex(
        """\b(ads?|adverts?|advertisements?|sponsors?|sponsored|sponsorship|promos?|commercials?|ad ?breaks?|mid-?rolls?|pre-?rolls?|post-?rolls?|a word from)\b""",
        RegexOption.IGNORE_CASE
    )

    fun fromChapters(chapters: List<Chapter>, durationMs: Long): List<AdBreak> {
        val sorted = chapters.sortedBy { it.startMs }
        return sorted.mapIndexedNotNull { i, chapter ->
            if (!chapterWords.containsMatchIn(chapter.title)) return@mapIndexedNotNull null
            val end = sorted.getOrNull(i + 1)?.startMs ?: durationMs.takeIf { it > 0 } ?: return@mapIndexedNotNull null
            if (end - chapter.startMs in 5_000L..300_000L) AdBreak(chapter.startMs, end) else null
        }
    }

    private val openers = listOf(
        "brought to you by", "sponsored by", "today's sponsor", "todays sponsor", "our sponsor",
        "support for this podcast", "support for the podcast", "support for this show", "support for the show",
        "support for today's", "this episode is supported by", "this podcast is supported by",
        "this show is supported by", "a word from our sponsor", "message from our sponsor",
        "thanks to our sponsor", "is presented by"
    )
    private val adTalk = Regex(
        """(\.com\b|dot com|promo code|use code|offer code|at checkout|percent off|% off|free trial|sign up|first month|terms apply|download the .* app)""",
        RegexOption.IGNORE_CASE
    )
    private val closers = listOf(
        "back to the show", "back to the episode", "back to our show", "back to the interview",
        "back to the conversation", "and now back", "let's get back", "lets get back",
        "now back to", "anyway, back", "okay, back to", "all right, back to", "alright, back to"
    )

    fun fromTranscript(cues: List<TranscriptCue>): List<AdBreak> {
        val breaks = mutableListOf<AdBreak>()
        var i = 0
        while (i < cues.size) {
            val opensAt = phraseAt(cues, i, openers)
            if (opensAt == null) {
                i++
                continue
            }
            // From the opener's first word (2.6), not the start of its line: a
            // transcribed line runs 10 seconds or more, and can start on the show.
            val start = timeAt(cues[i], opensAt)
            // A whole read can fit in the opener's own line.
            val readHere = talksAd(cues, i, from = opensAt)
            var closer = -1
            var closesAt = 0
            var lastAdTalk = i
            var j = i + 1
            while (j < cues.size && cues[j].startMs - start <= 180_000L) {
                val c = phraseAt(cues, j, closers)
                if (c != null) {
                    closer = j
                    closesAt = c
                    break
                }
                if (talksAd(cues, j) || phraseAt(cues, j, openers) != null) lastAdTalk = j
                j++
            }
            val end = when {
                closer >= 0 -> timeAt(cues[closer], closesAt)
                lastAdTalk > i -> endOf(cues, lastAdTalk)
                readHere -> endOf(cues, i)
                else -> {
                    i++
                    continue
                }
            }
            if (end - start in 10_000L..180_000L) breaks += AdBreak(start, end)
            i = (if (closer >= 0) closer else lastAdTalk) + 1
        }
        return breaks
    }

    /**
     * Where in line [i] one of [phrases] starts, letting it run on into the
     * next line (2.6): a transcribed line often ends mid-sentence, so "this
     * episode is brought" and "to you by…" can be two lines. Null for none.
     */
    private fun phraseAt(cues: List<TranscriptCue>, i: Int, phrases: List<String>): Int? {
        val here = cues[i].text.lowercase(Locale.ROOT)
        val next = cues.getOrNull(i + 1)?.text?.lowercase(Locale.ROOT).orEmpty().take(80)
        val joined = if (next.isEmpty()) here else "$here $next"
        val at = phrases.mapNotNull { p -> joined.indexOf(p).takeIf { it in here.indices } }.minOrNull() ?: return null
        // "And this episode is" before "brought to you by" belongs to the read.
        return leadIn.find(here.substring(0, at))?.range?.first ?: at
    }

    private val leadIn = Regex("""(?:(?:and|but|so|now) )?(?:this|today's|todays) (?:episode|podcast|show)(?: is| was)?(?: actually| also| again)? $""")

    /** Line [i] sounds like an ad from character [from] on, its run into the next line counted. */
    private fun talksAd(cues: List<TranscriptCue>, i: Int, from: Int = 0): Boolean {
        val here = cues[i].text.lowercase(Locale.ROOT)
        val next = cues.getOrNull(i + 1)?.text?.lowercase(Locale.ROOT).orEmpty().take(80)
        val joined = if (next.isEmpty()) here else "$here $next"
        return adTalk.findAll(joined).any { it.range.first in from until here.length }
    }

    /** When the word at character [char] of [cue] is said, where word times are known; else the line's start. */
    private fun timeAt(cue: TranscriptCue, char: Int): Long {
        if (char <= 0 || cue.words.isEmpty()) return cue.startMs
        val before = cue.text.take(char).split(SPACE).count { it.isNotBlank() }
        return cue.words.getOrNull(before)?.startMs?.coerceAtLeast(cue.startMs) ?: cue.startMs
    }

    private fun endOf(cues: List<TranscriptCue>, i: Int): Long {
        val cue = cues[i]
        return if (cue.endMs > cue.startMs) cue.endMs else cues.getOrNull(i + 1)?.startMs ?: (cue.startMs + 5_000L)
    }

    private val SPACE = Regex("\\s+")

    /**
     * Sorted, with overlapping or touching breaks joined, as long as they hold
     * for the same lengths of file (a break that only holds for one length
     * isn't stretched over one that holds for any).
     */
    fun merge(breaks: List<AdBreak>): List<AdBreak> {
        val out = mutableListOf<AdBreak>()
        breaks.sortedBy { it.startMs }.forEach { b ->
            val at = out.indexOfLast { it.onlyIfLengthMs == b.onlyIfLengthMs }
            val last = out.getOrNull(at)
            if (last != null && b.startMs <= last.endMs + 1_000L) {
                out[at] = last.copy(endMs = maxOf(last.endMs, b.endMs))
            } else {
                out += b
            }
        }
        return out
    }
}
