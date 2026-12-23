package com.glasscast.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Artwork pipeline. Lesson 3, in code:
 *
 *  - never decode inside list-item composition
 *  - decode downsampled via inSampleSize at roughly the drawn size
 *  - key the LruCache by URL *and* size
 *  - return the SAME Bitmap instance for the same key, so Compose doesn't think
 *    the row changed, recompose, and decode again
 *
 * This replaces Coil for the whole app rather than running two image pipelines
 * side by side — Palette needs a real Bitmap anyway, and the caching rule above
 * has to hold for the artwork that drives the player's color.
 *
 * And lesson 4 (2.7): one download of a cover at a time. A show's cover is
 * often wanted at two sizes at once (its tile and Continue Listening, its tile
 * and the player), and each used to fetch it for itself, into the same file.
 * The second one started that file over while the first was still on its way,
 * so what the first one read back was a cover with its top there and the rest
 * of it missing, or with its colors shifted. That picture was then kept, at
 * that size, for as long as the app stayed open; at any other size, read a
 * moment later, the same cover was fine.
 */
class ImageStore(context: Context) {

    private val dir = File(context.cacheDir, "artwork").apply { mkdirs() }

    private val memory = object : LruCache<String, Bitmap>(
        // A quarter of the heap, in KB.
        ((Runtime.getRuntime().maxMemory() / 1024) / 4).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private fun key(url: String, px: Int) = "$url@$px"

    /** One for each cover being fetched, or that has been. */
    private val gates = ConcurrentHashMap<String, Mutex>()

    private suspend fun <T> alone(file: File, block: () -> T): T = gates.getOrPut(file.name) { Mutex() }.withLock { block() }

    /** When this version was put on the phone. Covers saved before it can have holes in them ([holed]). */
    private val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)

    /** Covers that couldn't be read and have been fetched again. Once is enough. */
    private val again = ConcurrentHashMap.newKeySet<String>()

    /** Synchronous cache peek, for the first frame. Never touches disk or network. */
    fun peek(url: String, px: Int): Bitmap? = if (url.isBlank()) null else memory.get(key(url, px))

    /**
     * The largest copy of [url] in memory at any size, to stand in for the
     * first frames while the wanted size decodes (the player growing out of
     * the mini player, whose small cover is always there). Memory only.
     */
    fun peekLargest(url: String): Bitmap? {
        if (url.isBlank()) return null
        val prefix = "$url@"
        return memory.snapshot().entries
            .filter { it.key.startsWith(prefix) }
            .maxByOrNull { it.value.width }
            ?.value
    }

    suspend fun load(url: String, px: Int): Bitmap? {
        if (url.isBlank()) return null
        memory.get(key(url, px))?.let { return it }
        return withContext(Dispatchers.IO) {
            // A file of the app's own (a folder's cover, 2.1) is read where it is.
            val own = localFile(url)
            val file = own ?: fetched(url) ?: return@withContext null
            val bmp = decodeDownsampled(file, px)
                // Nothing in it that's a picture: it's fetched again, the once.
                ?: (if (own == null && again.add(file.name)) fetched(url, anew = true)?.let { decodeDownsampled(it, px) } else null)
                ?: return@withContext null
            // Re-check: another coroutine may have won the race. Always hand back
            // the instance that is already in the cache.
            synchronized(memory) {
                val existing = memory.get(key(url, px))
                if (existing != null) existing
                else {
                    memory.put(key(url, px), bmp)
                    bmp
                }
            }
        }
    }

    /**
     * The cover's file on disk, downloaded first if it isn't cached — what the
     * Android Auto artwork provider hands to the car.
     */
    suspend fun cachedFile(url: String): File? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        localFile(url)?.let { return@withContext it.takeIf { f -> f.exists() } }
        fetched(url)
    }

    /** [url]'s file, fetched if it isn't here yet, if what's here has a hole in it, or if it's wanted [anew]. */
    private suspend fun fetched(url: String, anew: Boolean = false): File? {
        val file = fileFor(url)
        if (!anew && file.exists() && file.lastModified() >= installed) return file
        return alone(file) {
            val good = !anew && file.exists() && (file.lastModified() >= installed || !holed(file))
            when {
                // (Looked at and fine: it isn't looked at again.)
                good -> file.also { it.setLastModified(System.currentTimeMillis()) }
                download(url, file) -> file
                // Offline: half a cover is better than none.
                else -> file.takeIf { it.exists() }
            }
        }
    }

    /**
     * Whether part of a saved cover was never written. Two downloads into one
     * file could leave a stretch of nothing in the middle of it, and a picture
     * that's been compressed has none.
     */
    private fun holed(file: File): Boolean = runCatching {
        var run = 0
        val bytes = file.readBytes()
        for (b in bytes) {
            if (b.toInt() != 0) run = 0 else if (++run >= HOLE) return@runCatching true
        }
        bytes.isEmpty()
    }.getOrDefault(false)

    private fun localFile(url: String): File? =
        if (url.startsWith("file://")) File(url.removePrefix("file://")) else null

    private fun fileFor(url: String): File {
        val md = MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
        return File(dir, md.joinToString("") { "%02x".format(it) })
    }

    /** Into a file of its own first, and only a whole one takes [into]'s place. */
    private fun download(url: String, into: File): Boolean {
        var part: File? = null
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "GlassCast/0.1 (Android)")
            }
            try {
                if (conn.responseCode !in 200..299) return false
                val tmp = File.createTempFile(into.name, ".part", dir).also { part = it }
                val got = conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                // (It doesn't always say how long it is.)
                val said = conn.contentLengthLong
                got > 0 && (said < 0 || got == said) && tmp.renameTo(into)
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            false
        } finally {
            part?.delete()
        }
    }

    private fun decodeDownsampled(file: File, targetPx: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        while (largest / sample > targetPx * 2) sample *= 2
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        )
    } catch (_: Exception) {
        null
    }

    fun clearDisk() {
        dir.listFiles()?.forEach { it.delete() }
        memory.evictAll()
    }

    fun diskUsageBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    private companion object {
        /** This many nothings in a row aren't part of a picture. */
        const val HOLE = 4096
    }
}
