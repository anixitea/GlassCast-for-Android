package com.glasscast.app.data

/**
 * Heard before (2.1): episodes you haven't played that look like one you have.
 *
 * Shows re-post episodes (a rerun, a "best of", an encore) as new items, so
 * the feed calls them unplayed. An unplayed episode is a likely repeat when a
 * finished one from the same show, published before it, has the same title
 * once the rerun words are taken off ("Rerun:", "(Encore)", "Best of:"…), or
 * when the two are the same length to within a few seconds and their titles
 * share most of their words. Finished means played here or in History (which
 * remembers titles after a show drops an episode from its feed).
 *
 * It's a guess, said as one in the app: the tag opens a sheet that offers
 * Mark as played and Not the same ([Settings.notHeardBefore] keeps it off).
 */
object HeardBefore {

    /** A finished episode to compare against. */
    private class Heard(val norm: String, val words: Set<String>, val durationMs: Long, val pubDate: Long, val at: Long)

    /**
     * Unplayed episodes that match a finished one, each with when the match
     * was last listened to (0 when History doesn't say).
     */
    fun find(
        episodes: Map<String, List<Episode>>,
        history: List<HistoryEntry>,
        dismissed: Set<String>
    ): Map<String, Long> {
        val heardAt = HashMap<String, Long>(history.size)
        history.forEach { heardAt[it.guid] = it.at }
        val historyByShow = history.filter { it.title.isNotBlank() }.groupBy { it.feedUrl }
        val out = HashMap<String, Long>()
        for ((feedUrl, list) in episodes) {
            val unplayed = list.filter { !it.effectivelyPlayed && it.positionMs < 30_000 && it.guid !in dismissed }
            if (unplayed.isEmpty()) continue
            val heard = ArrayList<Heard>()
            list.forEach { e ->
                if (e.effectivelyPlayed) {
                    val n = normalize(e.title)
                    if (n.isNotEmpty()) heard += Heard(n, words(n), e.durationMs, e.pubDate, heardAt[e.guid] ?: 0L)
                }
            }
            val inFeed = list.mapTo(HashSet()) { it.guid }
            historyByShow[feedUrl]?.forEach { h ->
                // Gone from the feed: History is all that's left of it.
                if (h.guid !in inFeed) {
                    val n = normalize(h.title)
                    if (n.isNotEmpty()) heard += Heard(n, words(n), h.durationMs, 0L, h.at)
                }
            }
            if (heard.isEmpty()) continue
            val byTitle = heard.groupBy { it.norm }
            // A title most episodes share ("Weekly update", "Bonus") says
            // nothing: a re-post makes two of a title, not three.
            val titleCounts = list.groupingBy { normalize(it.title) }.eachCount()
            for (e in unplayed) {
                val n = normalize(e.title)
                if (n.isEmpty() || (titleCounts[n] ?: 0) > 2) continue
                val sameTitle = byTitle[n]?.firstOrNull { it.pubDate < e.pubDate || it.pubDate == 0L }
                val match = sameTitle ?: run {
                    if (e.durationMs < 5 * 60_000L) return@run null
                    val w = words(n)
                    heard.firstOrNull { h ->
                        (h.pubDate < e.pubDate || h.pubDate == 0L) &&
                            h.durationMs > 0 && kotlin.math.abs(h.durationMs - e.durationMs) <= 4_000L &&
                            similarity(w, h.words) >= 0.6f
                    }
                }
                if (match != null) out[e.guid] = match.at
            }
        }
        return out
    }

    /** Words a re-post adds to a title, and the punctuation around them. */
    private val rerunWords = Regex(
        "\\b(rerun|re-run|rebroadcast|re-broadcast|encore|replay|repost|re-post|re-release|rerelease|" +
            "best of|classic|from the archives?|from the vault|vault|throwback|revisited|redux|repeat)\\b",
        RegexOption.IGNORE_CASE
    )
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")
    private val brackets = Regex("[\\[(][^\\])]*[\\])]")
    private val episodeNumber = Regex("^(ep(isode)?\\.?\\s*)?#?\\d+\\s*[:.)\\-–—|]\\s*", RegexOption.IGNORE_CASE)

    /**
     * Titles already normalized. find() runs again whenever the library
     * changes (a saved position is a change), and the same titles come back
     * each time; the regexes then run once per title, not once per run.
     */
    private val normalized = java.util.concurrent.ConcurrentHashMap<String, String>()

    internal fun normalize(title: String): String {
        normalized[title]?.let { return it }
        if (normalized.size > 20_000) normalized.clear()
        return clean(title).also { normalized[title] = it }
    }

    private fun clean(title: String): String {
        var t = title.lowercase()
        // Brackets go only when they hold a rerun word: "(Part 2)" stays.
        t = brackets.replace(t) { m -> if (rerunWords.containsMatchIn(m.value)) " " else m.value }
        t = rerunWords.replace(t, " ")
        t = episodeNumber.replace(t.trim(), "")
        return nonWord.replace(t, " ").trim()
    }

    private fun words(normalized: String): Set<String> =
        normalized.split(' ').filter { it.length > 2 }.toSet()

    private fun similarity(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        val common = a.count { it in b }
        return common.toFloat() / (a.size + b.size - common)
    }
}
