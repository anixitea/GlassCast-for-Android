package com.glasscast.app.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri

/** How big [source] is, as it's stored; null when it isn't a picture that can be read. */
internal fun sizeOfPicture(resolver: ContentResolver, source: Uri): Pair<Int, Int>? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    return if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else bounds.outWidth to bounds.outHeight
}

/**
 * A photo, turned upright (its EXIF), cut to the middle square and scaled to
 * [size] a side. Read at a reduced size first, so a 50MP photo never lands in
 * memory whole. With [grow] off, a smaller one stays the size it is.
 */
internal fun decodeSquare(resolver: ContentResolver, source: Uri, size: Int, grow: Boolean = true): Bitmap? {
    val (width, height) = sizeOfPicture(resolver, source) ?: return null
    var sample = 1
    while (minOf(width, height) / (sample * 2) >= size) sample *= 2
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
    val scale = (size.toFloat() / side).let { if (grow) it else it.coerceAtMost(1f) }
    val matrix = Matrix().apply {
        postScale(scale, scale)
        if (degrees != 0f) postRotate(degrees)
    }
    val square = Bitmap.createBitmap(decoded, x, y, side, side, matrix, true)
    if (square !== decoded) decoded.recycle()
    return square
}
