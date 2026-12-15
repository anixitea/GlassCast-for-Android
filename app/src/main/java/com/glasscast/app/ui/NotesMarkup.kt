package com.glasscast.app.ui

/**
 * Show notes made ready to read (2.5), before Compose turns the HTML into
 * styled text: plain-text notes get their line breaks, lists become bullets,
 * and anything that looks like a web address or a time ("12:34", "1:02:03")
 * becomes a link. Addresses are shown shortened (the site and path, without
 * "https://www." or a tracking query); times play from that point.
 *
 * Plain Kotlin, so it's tested on the JVM.
 */
object NotesMarkup {

    private const val SEEK = "glasscast-seek:"

    /** Where a time link plays from, in milliseconds; null for an ordinary link. */
    fun seekTarget(url: String): Long? = if (url.startsWith(SEEK)) url.removePrefix(SEEK).toLongOrNull() else null

    fun prepare(raw: String): String {
        var s = raw.trim()
        // HTML only if it has real markup: "<3" or "<two>" in plain text isn't.
        if (!MARKUP.containsMatchIn(s)) {
            s = escape(s).replace("\r\n", "\n").replace("\n", "<br>")
        } else if (!BLOCK.containsMatchIn(s)) {
            // Inline markup only (a link, some bold) with the lines broken by
            // hand: the line breaks are meant.
            s = s.replace("\r\n", "\n").replace("\n", "<br>")
        }
        s = s.replace(DROP_BLOCKS, "")
            .replace(IMG, "")
            .replace(LI_OPEN, "<br>• ")
            .replace(LI_CLOSE, "")
            .replace(LIST, "<br>")
            .replace(H_OPEN, "<p><b>")
            .replace(H_CLOSE, "</b></p>")
        return linkify(s)
    }

    /** The paragraphs of [text] (separated by line breaks), trimmed, as ranges into it. */
    fun paragraphRanges(text: String): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = 0
        while (start <= text.length) {
            var end = text.indexOf('\n', start)
            if (end < 0) end = text.length
            var a = start
            var b = end - 1
            while (a <= b && text[a].isWhitespace()) a++
            while (b >= a && text[b].isWhitespace()) b--
            if (a <= b) out += a..b
            start = end + 1
        }
        return out
    }

    /** Short form of an address for showing: the site and its path, no scheme, "www." or query. */
    fun shorten(url: String): String {
        var s = url.replace(SCHEME, "").removePrefix("www.")
        s = s.substringBefore('?').substringBefore('#').trimEnd('/')
        if (s.length > 40) s = s.take(38).trimEnd('/', '-', '_', '.') + "…"
        return s
    }

    /** The time a "1:02:03" or "12:34" means, in milliseconds. */
    fun timeOf(text: String): Long? {
        val parts = text.split(':').map { it.toLongOrNull() ?: return null }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000
            3 -> ((parts[0] * 60 + parts[1]) * 60 + parts[2]) * 1000
            else -> null
        }
    }

    /** Wraps bare addresses and times in links, outside tags and outside links already there. */
    private fun linkify(html: String): String {
        val out = StringBuilder(html.length + 64)
        var inLink = 0
        var at = 0
        for (tag in TAG.findAll(html)) {
            val text = html.substring(at, tag.range.first)
            out.append(if (inLink > 0) text else linkText(text))
            val name = tag.value
            when {
                A_OPEN.matches(name) -> inLink++
                A_CLOSE.matches(name) -> inLink = (inLink - 1).coerceAtLeast(0)
            }
            out.append(name)
            at = tag.range.last + 1
        }
        val rest = html.substring(at)
        out.append(if (inLink > 0) rest else linkText(rest))
        return out.toString()
    }

    private fun linkText(text: String): String {
        if (text.isEmpty()) return text
        return LINKABLE.replace(text) { m ->
            val value = m.value
            when {
                m.groups[1] != null -> {
                    // Trailing punctuation belongs to the sentence, not the address.
                    val url = value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '\'', '"')
                    val tail = value.substring(url.length)
                    val href = if (SCHEME.containsMatchIn(url)) url else "https://$url"
                    "<a href=\"${href.replace("\"", "%22")}\">${shorten(unescape(url))}</a>$tail"
                }
                m.groups[2] != null -> {
                    val url = value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']')
                    val tail = value.substring(url.length)
                    "<a href=\"https://$url\">$url</a>$tail"
                }
                else -> {
                    val ms = timeOf(value) ?: return@replace value
                    "<a href=\"$SEEK$ms\">$value</a>"
                }
            }
        }
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun unescape(s: String) = s.replace("&amp;", "&")

    private val TAG = Regex("<[^>]+>")
    private val BLOCK = Regex("(?i)<\\s*(p|br|div|li|ul|ol|h[1-6]|blockquote|table)\\b")
    private val MARKUP = Regex("(?i)</?\\s*(p|br|a|b|strong|i|em|u|ul|ol|li|div|span|h[1-6]|img|blockquote|hr|table|tr|td|font|small|sup|sub|code|pre)\\b[^>]*>|&(amp|lt|gt|quot|nbsp|#\\d+);")
    private val A_OPEN = Regex("(?i)<\\s*a[\\s>].*", RegexOption.DOT_MATCHES_ALL)
    private val A_CLOSE = Regex("(?i)</\\s*a\\s*>")
    private val SCHEME = Regex("(?i)^https?://")
    private val DROP_BLOCKS = Regex("(?is)<\\s*(script|style)[^>]*>.*?</\\s*\\1\\s*>")
    private val IMG = Regex("(?i)<\\s*img[^>]*>")
    private val LI_OPEN = Regex("(?i)<\\s*li[^>]*>")
    private val LI_CLOSE = Regex("(?i)</\\s*li\\s*>")
    private val LIST = Regex("(?i)</?\\s*[ou]l[^>]*>")
    private val H_OPEN = Regex("(?i)<\\s*h[1-6][^>]*>")
    private val H_CLOSE = Regex("(?i)</\\s*h[1-6]\\s*>")

    /**
     * An address with its scheme or "www." (group 1); a bare one on a common
     * podcast domain, like "nytimes.com/thedaily" (group 2); or a time that
     * isn't a clock time ("10:30 am").
     */
    private val LINKABLE = Regex(
        "(?i)((?:https?://|www\\.)[^\\s<>\"]+)" +
            "|(?<![@\\w.-])\\b((?:[a-z0-9-]+\\.)+(?:com|org|net|fm|io|co|tv|me|ly|us|uk|app|show|link|info|news|audio|media|ai|gg|so)(?:/[^\\s<>\"]*)?)(?![\\w-]|\\.\\w)" +
            "|(?<![\\d:])(?:\\d{1,2}:)?[0-5]?\\d:[0-5]\\d(?![\\d:])(?!\\s?(?:am|pm|a\\.m\\.|p\\.m\\.)\\b)"
    )
}
