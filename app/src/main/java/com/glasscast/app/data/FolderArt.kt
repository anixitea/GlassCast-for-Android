package com.glasscast.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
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

/**
 * A folder's own cover (2.1): a picture from the phone's photos, shown on
 * the folder's tile in place of its four show covers.
 *
 * Kept by folder name, as folders are. Each cover is a 640px square JPEG in
 * the app's files (`folder-art/`), named for the folder and the moment it
 * was set, so a new picture is a new address and no cache shows the old one.
 * A small index (`index.json`) says which file is whose, and when.
 *
 * It travels with the library: the backup document and the account's file
 * carry each cover as base64 with its time ([toJson]); reading one in
 * ([merge]) keeps the newer of the two by time. Taking a cover off, or
 * ungrouping, leaves a dated empty entry, so the removal reaches the other
 * devices instead of the old picture coming back from them.
 */
class FolderArt(context: Context) {

    /** [file] is blank for a cover that was taken off at [at]. */
    data class Cover(val file: String, val at: Long)

    private val dir = File(context.filesDir, "folder-art")
    private val indexFile = File(dir, "index.json")
    private val resolver = context.contentResolver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writing = Mutex()

    private val _covers = MutableStateFlow<Map<String, Cover>>(emptyMap())
    val covers: StateFlow<Map<String, Cover>> = _covers.asStateFlow()
    private val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()

    init {
        scope.launch {
            val read = runCatching { readIndex() }.getOrDefault(emptyMap())
            // Anything set before the index was read is newer than it.
            _covers.update { now -> read + now }
            loaded.complete(Unit)
        }
    }

    /** The folder's cover as an address Artwork can load (file://…), or blank for none. */
    fun urlFor(name: String, covers: Map<String, Cover> = _covers.value): String {
        val file = covers[name]?.file?.takeIf { it.isNotBlank() } ?: return ""
        return "file://" + File(dir, file).absolutePath
    }

    /** Makes [source] (a picked photo) [name]'s cover. False when it can't be read. */
    suspend fun set(name: String, source: Uri): Boolean = withContext(Dispatchers.IO) {
        val bitmap = runCatching { decodeSquare(source) }.getOrNull() ?: return@withContext false
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            out.toByteArray()
        }
        bitmap.recycle()
        put(name, bytes, System.currentTimeMillis())
        true
    }

    /** Takes [name]'s cover off; the folder shows its shows' covers again. */
    fun remove(name: String) {
        val old = _covers.value[name] ?: return
        if (old.file.isBlank()) return
        _covers.update { it + (name to Cover("", System.currentTimeMillis())) }
        scope.launch {
            File(dir, old.file).delete()
            save()
        }
    }

    /**
     * A folder renamed: its cover goes with it. Renaming onto a folder that
     * has its own cover keeps that one, as the shows join that folder.
     */
    fun rename(from: String, to: String) {
        if (from == to) return
        val old = _covers.value[from]?.takeIf { it.file.isNotBlank() } ?: return
        val now = System.currentTimeMillis()
        val target = _covers.value[to]
        if (to.isBlank() || target?.file?.isNotBlank() == true) {
            remove(from)
            return
        }
        _covers.update { it + (from to Cover("", now)) + (to to Cover(old.file, now)) }
        scope.launch { save() }
    }

    // ------------------------------------------------------------- the library document

    /** Every cover, and every removal, for the backup document and the account's file. */
    suspend fun toJson(): JSONArray = withContext(Dispatchers.IO) {
        // Never a document without the covers just because the index was still being read.
        loaded.await()
        val out = JSONArray()
        _covers.value.forEach { (name, cover) ->
            val o = JSONObject().put("name", name).put("at", cover.at)
            if (cover.file.isNotBlank()) {
                val f = File(dir, cover.file)
                if (!f.exists()) return@forEach
                o.put("image", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
            }
            out.put(o)
        }
        out
    }

    /** Covers from a backup or the account: for each folder, the newer of the two wins. */
    suspend fun merge(remote: JSONArray?) = withContext(Dispatchers.IO) {
        if (remote == null) return@withContext
        loaded.await()
        var changed = false
        for (i in 0 until remote.length()) {
            val o = remote.optJSONObject(i) ?: continue
            val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
            val at = o.optLong("at")
            val local = _covers.value[name]
            if (at <= (local?.at ?: 0L)) continue
            val image = o.optString("image")
            if (image.isBlank()) {
                if (local == null) continue
                if (local.file.isNotBlank()) File(dir, local.file).delete()
                _covers.update { it + (name to Cover("", at)) }
            } else {
                val bytes = runCatching { Base64.decode(image, Base64.NO_WRAP) }.getOrNull() ?: continue
                writeCover(name, bytes, at)
            }
            changed = true
        }
        if (changed) save()
    }

    // ------------------------------------------------------------- files

    private suspend fun put(name: String, bytes: ByteArray, at: Long) {
        writeCover(name, bytes, at)
        save()
    }

    private fun writeCover(name: String, bytes: ByteArray, at: Long) {
        dir.mkdirs()
        val file = fileName(name, at)
        val tmp = File(dir, "$file.part")
        tmp.writeBytes(bytes)
        tmp.renameTo(File(dir, file))
        val old = _covers.value[name]
        _covers.update { it + (name to Cover(file, at)) }
        old?.file?.takeIf { it.isNotBlank() && it != file }?.let { File(dir, it).delete() }
    }

    private fun fileName(name: String, at: Long): String {
        val md = MessageDigest.getInstance("SHA-1").digest(name.toByteArray())
        return md.take(8).joinToString("") { "%02x".format(it) } + "-" + at + ".jpg"
    }

    private suspend fun save() = writing.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                dir.mkdirs()
                val root = JSONObject()
                _covers.value.forEach { (name, c) -> root.put(name, JSONObject().put("file", c.file).put("at", c.at)) }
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
        val out = HashMap<String, Cover>()
        root.keys().forEach { name ->
            val o = root.optJSONObject(name) ?: return@forEach
            out[name] = Cover(o.optString("file"), o.optLong("at"))
        }
        return out
    }

    /**
     * The photo, turned upright (its EXIF), cut to the middle square and
     * scaled to 640px. Read at a reduced size first, so a 50MP photo never
     * lands in memory whole.
     */
    private fun decodeSquare(source: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE) sample *= 2
        val decoded = resolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val degrees = runCatching {
            resolver.openInputStream(source)?.use { stream ->
                when (android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        val side = minOf(decoded.width, decoded.height)
        val x = (decoded.width - side) / 2
        val y = (decoded.height - side) / 2
        val scale = SIZE.toFloat() / side
        val matrix = Matrix().apply {
            postScale(scale, scale)
            if (degrees != 0f) postRotate(degrees)
        }
        val square = Bitmap.createBitmap(decoded, x, y, side, side, matrix, true)
        if (square !== decoded) decoded.recycle()
        return square
    }

    private companion object {
        const val SIZE = 640
    }
}
