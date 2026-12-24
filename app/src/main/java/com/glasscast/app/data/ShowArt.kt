package com.glasscast.app.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs

/**
 * The covers chosen for shows, by feed address, where everything that shows a
 * cover looks first ([Feed.art], [Episode.art]). Compose notices when one
 * changes. A chosen cover is a file with the moment it was chosen in its
 * name, so a new one is a new address, and its colors are taken afresh.
 */
object ShowCovers {
    private var chosen by mutableStateOf<Map<String, String>>(emptyMap())

    /** The address of [feedUrl]'s chosen cover, or null for its own. */
    fun of(feedUrl: String): String? = chosen[feedUrl]

    /** All of them, for what's worked out from many covers at once and has to be again. */
    val all: Map<String, String> get() = chosen

    internal fun are(now: Map<String, String>) {
        if (now != chosen) chosen = now
    }
}

/** The show's cover: the one chosen for it (Settings › Covers), or its own. */
val Feed.art: String get() = ShowCovers.of(url) ?: imageUrl

/** An episode's cover: the one chosen for its show, or its own, or else the show's. */
fun Episode.art(feed: Feed?): String = ShowCovers.of(feedUrl) ?: imageUrl.ifBlank { feed?.imageUrl.orEmpty() }

/** What came of choosing a picture. */
sealed interface CoverResult {
    data object Done : CoverResult
    data class NotSquare(val width: Int, val height: Int) : CoverResult
    data class TooSmall(val width: Int, val height: Int) : CoverResult
    data object Unreadable : CoverResult
}

/**
 * A show's cover changed for one of your own (2.7.5, Settings › Covers).
 *
 * Each is a square JPEG in the app's files (`show-art/`), and an index
 * (`index.json`) says which is whose and when it was chosen. It's kept beside
 * the library rather than in it: what a show says its cover is stays as it
 * was, so taking a chosen one off needs nothing fetched.
 *
 * With a Google account they follow you. Each picture is a file of its own in
 * your Drive, and the library there only names it ([refs]), so a sync doesn't
 * carry every picture each time (GoogleAccount.syncCovers). A backup file has
 * the pictures inside it ([toJson]). Either way the newest choice for a show
 * wins, and taking one off counts as a choice, so the old picture doesn't
 * come back from another device.
 */
class ShowArt(context: Context) {

    /** [file] is blank for a cover that was taken off at [at]. */
    data class Cover(val file: String, val at: Long)

    private val dir = File(context.filesDir, "show-art")
    private val indexFile = File(dir, "index.json")
    private val resolver = context.contentResolver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writing = Mutex()

    private val _covers = MutableStateFlow<Map<String, Cover>>(emptyMap())
    val covers: StateFlow<Map<String, Cover>> = _covers.asStateFlow()
    private val loaded = CompletableDeferred<Unit>()

    /** Something was chosen or taken off here: the account's other devices want to know. */
    var onChanged: () -> Unit = {}

    init {
        scope.launch {
            val read = runCatching { readIndex() }.getOrDefault(emptyMap())
            // Anything set before the index was read is newer than it.
            put { now -> read + now }
            loaded.complete(Unit)
        }
    }

    private fun put(change: (Map<String, Cover>) -> Map<String, Cover>) {
        _covers.update(change)
        ShowCovers.are(_covers.value.filterValues { it.file.isNotBlank() }.mapValues { "file://" + File(dir, it.value.file).absolutePath })
    }

    /**
     * Makes [source] (a picked picture) the cover of [feedUrl]. It has to be
     * square, give or take the pixel or two that some tools leave, and at
     * least [LEAST] a side.
     */
    suspend fun set(feedUrl: String, source: Uri): CoverResult = withContext(Dispatchers.IO) {
        val (width, height) = runCatching { sizeOfPicture(resolver, source) }.getOrNull() ?: return@withContext CoverResult.Unreadable
        if (abs(width - height) > maxOf(width, height) / 100) return@withContext CoverResult.NotSquare(width, height)
        if (minOf(width, height) < LEAST) return@withContext CoverResult.TooSmall(width, height)
        val bitmap = runCatching { decodeSquare(resolver, source, SIZE, grow = false) }.getOrNull() ?: return@withContext CoverResult.Unreadable
        // A picture can have holes in it (a PNG with rounded corners), and a JPEG would fill them with black.
        val whole = if (bitmap.hasAlpha()) Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also {
            android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
            bitmap.recycle()
        } else bitmap
        val bytes = ByteArrayOutputStream().use { out ->
            whole.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        }
        whole.recycle()
        writeCover(feedUrl, bytes, System.currentTimeMillis())
        save()
        onChanged()
        CoverResult.Done
    }

    /** Back to the show's own cover. */
    fun remove(feedUrl: String) {
        val old = _covers.value[feedUrl] ?: return
        if (old.file.isBlank()) return
        put { it + (feedUrl to Cover("", System.currentTimeMillis())) }
        scope.launch {
            File(dir, old.file).delete()
            save()
            onChanged()
        }
    }

    // ------------------------------------------------------------- a backup file

    /** Every cover with its picture, and every one taken off. */
    suspend fun toJson(): JSONArray = withContext(Dispatchers.IO) {
        loaded.await()
        JSONArray().also { out ->
            _covers.value.forEach { (feed, cover) ->
                val o = JSONObject().put("feed", feed).put("at", cover.at)
                if (cover.file.isNotBlank()) {
                    val f = File(dir, cover.file)
                    if (!f.exists()) return@forEach
                    o.put("image", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
                }
                out.put(o)
            }
        }
    }

    // ------------------------------------------------------------- the account

    /** Every cover by the name of its picture, which is a file of its own there, and every one taken off. */
    suspend fun refs(): JSONArray {
        loaded.await()
        return JSONArray().also { out ->
            _covers.value.forEach { (feed, cover) -> out.put(JSONObject().put("feed", feed).put("at", cover.at).put("name", cover.file)) }
        }
    }

    /** The pictures that are in use here, by name. */
    suspend fun pictures(): Map<String, File> {
        loaded.await()
        return _covers.value.values.filter { it.file.isNotBlank() }.map { File(dir, it.file) }.filter { it.exists() }.associateBy { it.name }
    }

    /**
     * Covers from a backup or the account: for each show the newer of the two
     * wins. [fetch] gets a picture by its name, for the account's; null when
     * it isn't there, and then the show keeps what it has.
     */
    suspend fun merge(remote: JSONArray?, fetch: suspend (String) -> ByteArray? = { null }) = withContext(Dispatchers.IO) {
        if (remote == null) return@withContext
        loaded.await()
        var changed = false
        for (i in 0 until remote.length()) {
            val o = remote.optJSONObject(i) ?: continue
            val feed = o.optString("feed").takeIf { it.isNotBlank() } ?: continue
            val at = o.optLong("at")
            val local = _covers.value[feed]
            if (at <= (local?.at ?: 0L)) continue
            val inside = o.optString("image")
            val name = o.optString("name")
            if (inside.isBlank() && name.isBlank()) {
                if (local?.file?.isNotBlank() == true) File(dir, local.file).delete()
                put { it + (feed to Cover("", at)) }
            } else {
                val bytes = (if (inside.isNotBlank()) runCatching { Base64.decode(inside, Base64.NO_WRAP) }.getOrNull() else fetch(name)) ?: continue
                writeCover(feed, bytes, at)
            }
            changed = true
        }
        if (changed) save()
    }

    // ------------------------------------------------------------- files

    private fun writeCover(feedUrl: String, bytes: ByteArray, at: Long) {
        dir.mkdirs()
        val file = fileName(feedUrl, at)
        val tmp = File(dir, "$file.part")
        tmp.writeBytes(bytes)
        tmp.renameTo(File(dir, file))
        val old = _covers.value[feedUrl]
        put { it + (feedUrl to Cover(file, at)) }
        old?.file?.takeIf { it.isNotBlank() && it != file }?.let { File(dir, it).delete() }
    }

    private fun fileName(feedUrl: String, at: Long): String {
        val md = MessageDigest.getInstance("SHA-1").digest(feedUrl.toByteArray())
        return PREFIX + md.take(8).joinToString("") { "%02x".format(it) } + "-" + at + ".jpg"
    }

    private suspend fun save() = writing.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                dir.mkdirs()
                val root = JSONObject()
                _covers.value.forEach { (feed, c) -> root.put(feed, JSONObject().put("file", c.file).put("at", c.at)) }
                val tmp = File(dir, "index.json.part")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(indexFile)) {
                    indexFile.writeText(root.toString())
                    tmp.delete()
                }
            }
        }
    }

    private fun readIndex(): Map<String, Cover> {
        if (!indexFile.exists()) return emptyMap()
        val root = JSONObject(indexFile.readText())
        return root.keys().asSequence().mapNotNull { feed ->
            val o = root.optJSONObject(feed) ?: return@mapNotNull null
            val file = o.optString("file")
            // One whose picture is gone (a restored phone brings the index and not always the files) is as good as none.
            if (file.isNotBlank() && !File(dir, file).exists()) null else feed to Cover(file, o.optLong("at"))
        }.toMap()
    }

    companion object {
        /** The least a picture can be, a side. */
        const val LEAST = 600
        /** The most that's kept of one: what the player fills a big phone with. */
        const val SIZE = 1200
        /** What every picture's name begins with, here and in Drive. */
        const val PREFIX = "cover-"
    }
}
