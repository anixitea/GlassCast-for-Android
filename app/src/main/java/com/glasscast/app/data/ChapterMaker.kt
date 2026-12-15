package com.glasscast.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Chapters for an episode whose show doesn't publish any (2.6), made from its
 * transcript by a language model on Groq, with the listener's own Groq key.
 *
 * What goes to Groq isn't the whole transcript: an hour of talk is about
 * 13,000 tokens, more than Groq's free plan takes in a minute. The episode is
 * cut into 10 to 90 even stretches, each starting where a line does, and each
 * stretch sends its first words, about 3,600 words in all. The model answers
 * with the times of the stretches where a new subject starts, so every
 * chapter starts where a line does, and a time it gets slightly wrong is
 * pulled to the nearest stretch.
 *
 * Chapters made here travel inside the transcript file (TranscriptFile), so
 * one listener's key makes them for everyone the transcript is shared with.
 */
object ChapterMaker {

    internal var url = "https://api.groq.com/openai/v1/chat/completions"

    /** Tried in order: the next one when Groq says a model is gone. */
    internal val MODELS = listOf("llama-3.3-70b-versatile", "openai/gpt-oss-120b")

    /** Words sent in all. About 4,800 tokens, which leaves room for the answer under 8,000 a minute. */
    private const val WORDS = 3_600

    /** Shorter than this, an episode doesn't need chapters. */
    internal const val MIN_EPISODE_MS = 10 * 60_000L

    /** Chapters closer together than this are one chapter. */
    private const val MIN_GAP_MS = 60_000L

    internal data class Stretch(val startMs: Long, val text: String)

    /** The episode as even stretches of its lines, each with its first words. */
    internal fun outline(cues: List<TranscriptCue>, words: Int = WORDS): List<Stretch> {
        if (cues.isEmpty()) return emptyList()
        val last = cues.last()
        val endMs = if (last.endMs > last.startMs) last.endMs else last.startMs + 4_000
        val count = (endMs / 45_000L).toInt().coerceIn(10, 90)
        val span = (endMs / count).coerceAtLeast(1L)
        val groups = mutableListOf<MutableList<TranscriptCue>>()
        var groupStart = 0L
        for (cue in cues) {
            if (groups.isEmpty() || cue.startMs >= groupStart + span) {
                groups += mutableListOf(cue)
                groupStart = cue.startMs
            } else {
                groups.last() += cue
            }
        }
        val each = (words / groups.size).coerceAtLeast(12)
        return groups.map { group ->
            val said = group.joinToString(" ") { it.text.trim() }
                .split(SPACE)
                .filter { it.isNotBlank() }
            val text = said.take(each).joinToString(" ") + if (said.size > each) " …" else ""
            Stretch(group.first().startMs, text)
        }
    }

    internal fun prompt(stretches: List<Stretch>, title: String, show: String): Pair<String, String> {
        val system = """
            You divide podcast episodes into chapters. The episode comes as stretches, each starting with its time in brackets; only the start of each stretch is shown.
            Answer with JSON only, in this shape: {"chapters":[{"at":"<the bracketed time of the stretch where the chapter starts>","title":"<title>"}]}
            The first chapter starts at the first stretch. Start a new chapter where the conversation moves to a new subject: usually one every 5 to 12 minutes, never less than 2 minutes long.
            Titles are 2 to 6 words, specific to what is talked about, in the language of the episode, with no numbers, quotation marks or emoji.
            Ads and sponsor reads are not chapters of their own.
        """.trimIndent()
        val user = buildString {
            if (show.isNotBlank()) append("Show: ").append(show.trim()).append('\n')
            if (title.isNotBlank()) append("Episode: ").append(title.trim()).append('\n')
            append('\n')
            stretches.forEach { append('[').append(stamp(it.startMs)).append("] ").append(it.text).append('\n') }
        }
        return system to user
    }

    /**
     * Makes chapters for [transcript]. Empty when the episode is too short or
     * the answer had nothing usable; throws TranscriptionFailure when Groq
     * says no (the key, the rate, the service).
     */
    suspend fun make(apiKey: String, transcript: Transcript, title: String, show: String): List<Chapter> =
        withContext(Dispatchers.IO) {
            val stretches = outline(transcript.cues)
            if (stretches.isEmpty() || lengthOf(transcript.cues) < MIN_EPISODE_MS) return@withContext emptyList()
            val (system, user) = prompt(stretches, title, show)
            var gone: TranscriptionFailure? = null
            for (model in MODELS) {
                val body = JSONObject()
                    .put("model", model)
                    .put("temperature", 0.2)
                    .put("max_tokens", 1_200)
                    .put("response_format", JSONObject().put("type", "json_object"))
                    .put(
                        "messages",
                        JSONArray()
                            .put(JSONObject().put("role", "system").put("content", system))
                            .put(JSONObject().put("role", "user").put("content", user))
                    )
                // The reasoning models think out loud first, and that counts toward the minute's tokens.
                if (model.startsWith("openai/")) body.put("reasoning_effort", "low")
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                try {
                    val answer = Transcriber.request(url, "Bearer $apiKey", "application/json", bytes.size.toLong()) {
                        it.write(bytes)
                    }
                    return@withContext fromResponse(answer, stretches)
                } catch (f: TranscriptionFailure) {
                    if (f.reason == TranscriptionFailure.Reason.SERVICE && modelGone(f.message.orEmpty())) {
                        gone = f
                        continue
                    }
                    throw f
                }
            }
            throw gone ?: TranscriptionFailure(TranscriptionFailure.Reason.SERVICE)
        }

    /** Groq's way of saying a model was retired or never existed. */
    internal fun modelGone(detail: String): Boolean {
        val said = detail.lowercase(Locale.ROOT)
        return "model_decommissioned" in said || "model_not_found" in said ||
            ("model" in said && ("does not exist" in said || "decommissioned" in said || "not found" in said))
    }

    internal fun fromResponse(body: String, stretches: List<Stretch>): List<Chapter> {
        val content = runCatching {
            JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
        }.getOrNull() ?: return emptyList()
        return fromAnswer(content, stretches)
    }

    /** The model's JSON, as chapters that start where stretches do. */
    internal fun fromAnswer(content: String, stretches: List<Stretch>): List<Chapter> {
        if (stretches.isEmpty()) return emptyList()
        val open = content.indexOf('{')
        val close = content.lastIndexOf('}')
        if (open < 0 || close <= open) return emptyList()
        val list = runCatching { JSONObject(content.substring(open, close + 1)).optJSONArray("chapters") }.getOrNull()
            ?: return emptyList()
        val starts = stretches.map { it.startMs }
        val asked = (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val at = timeOf(o.optString("at")) ?: return@mapNotNull null
            val title = tidy(o.optString("title"))
            if (title.isEmpty()) null else nearest(starts, at) to title
        }.sortedBy { it.first }
        val chapters = mutableListOf<Chapter>()
        for ((at, title) in asked) {
            if (chapters.isEmpty()) {
                // The first starts the episode, wherever the model put it.
                chapters += Chapter(0L, title)
            } else if (at - chapters.last().startMs >= MIN_GAP_MS) {
                chapters += Chapter(at, title)
            }
        }
        return if (chapters.size >= 2) chapters.take(40) else emptyList()
    }

    /** "1:02:03", "62:03", "[02:03]" → milliseconds; null when it isn't a time. */
    internal fun timeOf(raw: String): Long? {
        val m = TIME.find(raw) ?: return null
        val h = m.groupValues[1].toLongOrNull() ?: 0L
        val min = m.groupValues[2].toLongOrNull() ?: return null
        val sec = m.groupValues[3].toLongOrNull() ?: return null
        if (sec >= 60) return null
        return ((h * 60 + min) * 60 + sec) * 1000
    }

    internal fun stamp(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total / 60) % 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
    }

    /** A title as the model wrote it, without numbering, quotes or a trailing stop. */
    internal fun tidy(raw: String): String {
        var t = raw.replace(SPACE, " ").trim()
        t = t.replace(Regex("^(chapter\\s*\\d+\\s*[:.\\-–—]\\s*|\\d+\\s*[.):\\-–—]\\s+)", RegexOption.IGNORE_CASE), "")
        // Quotes and a closing stop, in either order ("“Title”." or "“Title.”").
        repeat(2) { t = t.trimEnd('.', ' ').trim('"', '\'', '“', '”', '‘', '’', '«', '»', ' ') }
        return if (t.length > 70) t.take(69).trimEnd() + "…" else t
    }

    internal fun lengthOf(cues: List<TranscriptCue>): Long {
        val last = cues.lastOrNull() ?: return 0L
        return if (last.endMs > last.startMs) last.endMs else last.startMs
    }

    private fun nearest(starts: List<Long>, at: Long): Long {
        var best = starts.first()
        for (s in starts) if (kotlin.math.abs(s - at) < kotlin.math.abs(best - at)) best = s
        return best
    }

    private val SPACE = Regex("\\s+")
    private val TIME = Regex("(?:(\\d{1,2}):)?(\\d{1,3}):(\\d{2})")
}
