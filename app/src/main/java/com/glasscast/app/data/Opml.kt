package com.glasscast.app.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OpmlEntry(
    val title: String,
    val url: String,
    /** The group it was under in the file (2.1: a Library folder), or blank. */
    val folder: String = ""
)

/**
 * OPML in and out — the only interchange format podcast apps actually agree on.
 *
 * This is the AntennaPod migration path, and it's their supported one:
 * Settings → Import/Export → OPML export produces a file GlassCast can read
 * directly. Pocket Casts, Overcast and Apple Podcasts all export the same
 * shape.
 *
 * What crosses over is subscriptions. Play positions and played flags don't —
 * OPML has no field for them, and nobody has agreed on an extension. The other
 * option is reading AntennaPod's SQLite database out of its backup, which does
 * carry positions but means depending on the private schema of an app that is
 * free to change it in any release. Not worth the breakage for a one-time
 * migration.
 */
object Opml {

    /**
     * Every <outline> carrying an xmlUrl, at any depth. Categories nest
     * outlines inside outlines and the nesting varies by exporter, so every
     * leaf is taken wherever it is.
     *
     * 2.1: the group a show sits in (an outline with no xmlUrl around it,
     * the innermost one) comes along as its folder, which is how GlassCast
     * writes folders out too. Some apps put every show under one group of
     * their own ("feeds"); a group that holds everything isn't a folder, so
     * it's dropped.
     */
    fun parse(input: InputStream): List<OpmlEntry> {
        val entries = mutableListOf<OpmlEntry>()
        val seen = HashSet<String>()
        // For each open outline, the group name it starts (null for a show).
        val open = ArrayList<String?>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, null)

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG &&
                    parser.name.equals("outline", ignoreCase = true)
                ) {
                    val url = parser.getAttributeValue(null, "xmlUrl")
                        ?: parser.getAttributeValue(null, "xmlurl")
                    val title = parser.getAttributeValue(null, "text")
                        ?: parser.getAttributeValue(null, "title")
                        ?: ""
                    if (!url.isNullOrBlank()) {
                        if (seen.add(url)) {
                            val folder = open.lastOrNull { !it.isNullOrBlank() }.orEmpty()
                            entries += OpmlEntry(title.trim(), url.trim(), folder.trim())
                        }
                        open += null
                    } else {
                        open += title.trim()
                    }
                } else if (event == XmlPullParser.END_TAG &&
                    parser.name.equals("outline", ignoreCase = true)
                ) {
                    if (open.isNotEmpty()) open.removeAt(open.lastIndex)
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            // A partial read is better than none: whatever parsed before the
            // malformed element is still a valid list of subscriptions.
        }
        val groups = entries.map { it.folder }.toSet()
        return if (entries.size > 1 && groups.size == 1) entries.map { it.copy(folder = "") } else entries
    }

    fun build(feeds: List<Feed>): String {
        val stamp = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<opml version=\"2.0\">\n")
            append("  <head>\n")
            append("    <title>GlassCast subscriptions</title>\n")
            append("    <dateCreated>$stamp</dateCreated>\n")
            append("  </head>\n")
            append("  <body>\n")
            fun show(feed: Feed, indent: String) {
                append(indent).append("<outline type=\"rss\" text=\"")
                append(feed.title.escaped())
                append("\" title=\"")
                append(feed.title.escaped())
                append("\" xmlUrl=\"")
                append(feed.url.escaped())
                append("\" />\n")
            }
            // Shows in no folder first, then each folder as a group of its
            // shows: the shape other podcast apps read as categories.
            feeds.filter { it.folder.isBlank() }.forEach { show(it, "    ") }
            feeds.filter { it.folder.isNotBlank() }.groupBy { it.folder }.forEach { (folder, inside) ->
                append("    <outline text=\"").append(folder.escaped())
                append("\" title=\"").append(folder.escaped()).append("\">\n")
                inside.forEach { show(it, "      ") }
                append("    </outline>\n")
            }
            append("  </body>\n")
            append("</opml>\n")
        }
    }

    private fun String.escaped(): String = this
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

data class ImportProgress(
    val total: Int = 0,
    val done: Int = 0,
    val added: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val running: Boolean = false
)
