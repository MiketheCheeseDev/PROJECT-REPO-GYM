package com.ironlog.app.data.photos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Progress photo files. They live in the app's private storage, which other apps and the gallery
 * cannot see, and which the backup rules keep out of Google's cloud backup. Nothing here uses
 * the network.
 */
class PhotoStore(private val context: Context) {
    val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun file(fileName: String): File = File(dir, fileName)

    /** A file the camera app writes a new photo into, and the URI to hand it. Lives in the cache. */
    fun newCaptureTarget(): Pair<File, Uri> {
        val captures = File(context.cacheDir, CAPTURE_DIR).apply { mkdirs() }
        val file = File(captures, "capture-${System.currentTimeMillis()}.jpg")
        return file to FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    data class Imported(val fileName: String, val takenAt: Long?)

    /**
     * Copies an image into the store: turned upright, longest side at most [MAX_SIDE], saved as
     * JPEG. Re-encoding drops all metadata, the location included. [open] is called more than once.
     */
    fun import(open: () -> InputStream?): Imported {
        val exif = open()?.use { runCatching { ExifInterface(it) }.getOrNull() }
        val orientation = exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            ?: ExifInterface.ORIENTATION_NORMAL
        val takenAt = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let(::parseExifDate)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("Not an image")

        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_SIDE) }
        val decoded = open()?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IllegalArgumentException("Not an image")
        val upright = upright(scaleDown(decoded, MAX_SIDE), orientation)

        val name = "${UUID.randomUUID()}.jpg"
        val tmp = File(dir, "$name.tmp")
        tmp.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        if (!tmp.renameTo(file(name))) throw IllegalStateException("Could not save the photo")
        return Imported(name, takenAt)
    }

    /** The photo decoded so its longest side is at least [minSide] (or full size), cached. */
    fun load(fileName: String, minSide: Int): Bitmap? {
        val key = "$fileName@$minSide"
        cache.get(key)?.let { return it }
        val f = file(fileName)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        if (bounds.outWidth <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, minSide) }
        val bitmap = BitmapFactory.decodeFile(f.path, options) ?: return null
        cache.put(key, bitmap)
        return bitmap
    }

    fun delete(fileName: String) {
        file(fileName).delete()
        cache.snapshot().keys.filter { it.startsWith("$fileName@") }.forEach { cache.remove(it) }
    }

    /** Replaces every stored photo with the files in [staged] (or none). Used by restore. */
    fun replaceAll(staged: File?) {
        cache.evictAll()
        dir.listFiles()?.forEach { it.delete() }
        staged?.listFiles()?.forEach { src ->
            val target = file(src.name)
            if (!src.renameTo(target)) src.copyTo(target, overwrite = true)
        }
    }

    companion object {
        const val DIR = "progress_photos"
        const val CAPTURE_DIR = "captures"
        const val MAX_SIDE = 2048
        private const val JPEG_QUALITY = 90
        private const val CACHE_BYTES = 48 * 1024 * 1024

        private val exifDate = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

        /** Largest power of two that keeps the longest side at or above [target]. */
        fun sampleSize(width: Int, height: Int, target: Int): Int {
            var sample = 1
            while (maxOf(width, height) / (sample * 2) >= target) sample *= 2
            return sample
        }

        private fun parseExifDate(text: String): Long? = runCatching {
            LocalDateTime.parse(text.trim(), exifDate).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()

        private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
            val longest = maxOf(bitmap.width, bitmap.height)
            if (longest <= maxSide) return bitmap
            val f = maxSide.toFloat() / longest
            return Bitmap.createScaledBitmap(bitmap, (bitmap.width * f).toInt(), (bitmap.height * f).toInt(), true)
        }

        private fun upright(bitmap: Bitmap, orientation: Int): Bitmap {
            val m = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
                else -> return bitmap
            }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
        }
    }
}
