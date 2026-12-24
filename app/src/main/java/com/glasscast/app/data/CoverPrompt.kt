package com.glasscast.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.glasscast.app.GlassCastApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Making a new cover for a show with an AI app (2.7.5, Settings › Covers).
 *
 * GlassCast draws nothing itself and sends nothing anywhere: it hands the
 * show's cover and a prompt to whichever app you pick, and you choose the
 * picture it made. The prompt is one for every look. A show has one cover, and
 * each look takes its colors from whatever that is.
 */
object CoverPrompt {

    /**
     * What's asked for. In English whatever the app is in: that's what the
     * tools that draw follow best. [title] keeps the show's name on the cover.
     * With no [feed] it's for any show, with nothing in it to fill in.
     */
    fun of(feed: Feed?, title: Boolean): String {
        val name = feed?.title.orEmpty().onOneLine()
        val by = feed?.author.orEmpty().onOneLine().takeIf { it.isNotBlank() && !it.equals(name, true) }?.let { " by $it" }.orEmpty()
        val whose = if (name.isBlank()) "" else " It's the cover of \"$name\"$by."
        val spelled = if (name.isBlank()) "spelled exactly as it is there" else "spelled exactly \"$name\""
        return """
            |Redraw the attached podcast cover as a flat illustration.$whose Make your own version of it, not a copy.
            |
            |Keep from the cover:
            |- the idea: who and what is on it, and how it's arranged
            |- its main colors
            |- the people, if there are any, as simple characters you'd know by their hair, clothes, colors and pose, with only a few lines for a face. If you can't draw them, draw something that stands for them or for the show instead.
            |- ${if (title) "the title, $spelled, in big, bold, simple letters. No other words: leave out logos, network names, credits and small print." else "no words at all: leave out the title, logos, network names, credits and small print."}
            |
            |Draw it like this:
            |- flat vector art: smooth, simple shapes in solid colors, with no outlines, no photo texture and no 3D
            |- five to seven colors taken from the cover: one dark, one light, and one bright one that stands out
            |- every shape has one darker side and one small highlight
            |- one clear subject, big enough to recognize at the size of a stamp
            |- a simple background: a smooth two-color gradient with a large circle, hills, water or a shelf in it
            |- a few small things to find: stars, sparkles, leaves or bubbles
            |
            |The picture has to be exactly square, at least 1024 x 1024 pixels, and fill the square right to its edges: no border, no frame, no rounded corners, no mockup. Give me one finished picture.
        """.trimMargin()
    }

    private fun String.onOneLine() = replace(Regex("\\s+"), " ").trim()

    /** Puts [prompt] on the clipboard. */
    fun copy(context: Context, prompt: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("GlassCast", prompt))
    }

    /** The show's own cover as a JPEG any app can open, or null when it can't be had. */
    private suspend fun picture(context: Context, feed: Feed): ByteArray? = withContext(Dispatchers.IO) {
        val app = context.applicationContext as GlassCastApp
        val file = app.imageStore.cachedFile(feed.imageUrl) ?: return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val bitmap = BitmapFactory.decodeFile(
            file.path,
            // A cover can be 3000 pixels a side, which is more than any of them looks at.
            BitmapFactory.Options().apply { inSampleSize = (minOf(bounds.outWidth, bounds.outHeight) / 1000).coerceAtLeast(1) }
        ) ?: return@withContext null
        java.io.ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it); it.toByteArray() }
    }

    /** "Evolution of a Snake.jpg": what a picture of [feed]'s cover is called, wherever it goes. */
    private fun nameFor(feed: Feed): String =
        feed.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").replace(Regex("\\s+"), " ").trim().take(60).ifBlank { "Cover" } + ".jpg"

    /**
     * Hands [feed]'s own cover and [prompt] to an app of your choosing. Some
     * apps only take the picture, so the prompt is on the clipboard too. False
     * when there's no cover to send.
     */
    suspend fun send(context: Context, feed: Feed, prompt: String): Boolean {
        val bytes = picture(context, feed) ?: return false
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "covers").apply { deleteRecursively(); mkdirs() }
            val file = File(dir, nameFor(feed)).apply { writeBytes(bytes) }
            FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        }
        copy(context, prompt)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, prompt)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The chooser shows the picture, and passes on leave to read it.
        send.clipData = ClipData.newUri(context.contentResolver, feed.title, uri)
        return runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** Whether [save] can: from Android 10 it asks for no permission, and before that it would. */
    val canSave: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** Saves [feed]'s own cover to the phone's pictures. */
    suspend fun save(context: Context, feed: Feed): Boolean {
        if (!canSave) return false
        val bytes = picture(context, feed) ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, nameFor(feed))
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GlassCast")
                }
                val uri: Uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
            }.getOrDefault(false)
        }
    }
}
