package dev.noti.app.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.util.LruCache
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pictures copied out of notifications (a photo someone sent on WhatsApp, a product image...).
 *
 * The app that posted the notification lets us read the picture only while the notification
 * is showing, so it is copied right away into the app's private storage, scaled down to
 * [MAX_SIDE]. Files are named by random ids and listed in the notifications table.
 */
class ImageStore(private val context: Context) {

    val dir: File = File(context.filesDir, "images")

    data class Saved(val name: String, val width: Int, val height: Int)

    fun file(name: String) = File(dir, name)

    // ---- Saving (called from the notification service) ----

    /** A picture behind a content:// uri (chat messages). Null if it can't be read. */
    fun saveUri(uri: Uri): Saved? = runSafely("uri") {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val stream = resolver.openInputStream(uri) ?: return@runSafely null
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runSafely null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_SIDE)
        }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return@runSafely null
        val orientation = resolver.openInputStream(uri)?.use(::exifOrientation) ?: ExifInterface.ORIENTATION_NORMAL
        write(rotate(bitmap, orientation))
    }

    fun saveBitmap(bitmap: Bitmap): Saved? = runSafely("bitmap") { write(bitmap, recycle = false) }

    fun saveIcon(icon: Icon): Saved? = runSafely("icon") {
        val drawable = icon.loadDrawable(context) ?: return@runSafely null
        write(drawable.toBitmap())
    }

    private fun write(source: Bitmap, recycle: Boolean = true): Saved? {
        if (source.width < MIN_SIDE || source.height < MIN_SIDE) return null
        val bitmap = scaleDown(source, MAX_SIDE)
        dir.mkdirs()
        val png = bitmap.hasAlpha()
        val name = UUID.randomUUID().toString() + if (png) ".png" else ".jpg"
        val tmp = File(dir, "$name.tmp")
        tmp.outputStream().use { out ->
            bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        if (!tmp.renameTo(File(dir, name))) {
            tmp.delete()
            return null
        }
        val saved = Saved(name, bitmap.width, bitmap.height)
        if (bitmap !== source) bitmap.recycle()
        if (recycle) source.recycle()
        return saved
    }

    fun delete(name: String) {
        File(dir, name).delete()
        cache.remove(name)
    }

    /**
     * Deletes files no row points to any more (their notifications were auto-deleted).
     * New files are left alone, in case their row is being written right now.
     */
    fun deleteUnused(used: Set<String>) {
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { f ->
            if (f.name !in used && now - f.lastModified() > ORPHAN_AGE_MS) {
                f.delete()
                cache.remove(f.name)
            }
        }
    }

    /** Number of pictures and bytes they take. */
    fun usage(): Pair<Int, Long> {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }.orEmpty()
        return files.size to files.sumOf { it.length() }
    }

    // ---- Showing ----

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** The list picture if it is already in memory (no disk access). */
    fun cachedThumbnail(name: String): Bitmap? = cache.get(name)

    /** A picture scaled for the list, cached. Call off the main thread. */
    fun thumbnail(name: String): Bitmap? {
        cache.get(name)?.let { return it }
        val bitmap = decode(name, THUMB_SIDE) ?: return null
        cache.put(name, bitmap)
        return bitmap
    }

    /** A picture for the full-screen viewer. Call off the main thread. */
    fun full(name: String): Bitmap? = decode(name, MAX_SIDE)

    private fun decode(name: String, maxSide: Int): Bitmap? = runSafely("decode") {
        val f = File(dir, name)
        if (!f.exists()) return@runSafely null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
        }
        BitmapFactory.decodeFile(f.path, options)
    }

    // ---- Share / save ----

    /** A content uri other apps can read, for sharing. */
    fun shareUri(name: String): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".files", File(dir, name))

    /** Copies the picture to the gallery (Pictures/Noti). Android 10 and up. */
    fun saveToGallery(name: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runSafely("gallery") {
            val f = File(dir, name)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "Noti_" + System.currentTimeMillis() + "." + f.extension)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType(name))
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Noti")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runSafely false
            resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } ?: false
    }

    fun mimeType(name: String) = if (name.endsWith(".png")) "image/png" else "image/jpeg"

    // ---- Helpers ----

    private inline fun <T> runSafely(what: String, block: () -> T?): T? = try {
        block()
    } catch (e: Exception) {
        Log.w(TAG, "Picture $what failed", e)
        null
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "Picture $what too big", e)
        null
    }

    private fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        var size = 1
        while (max(width, height) / (size * 2) >= maxSide) size *= 2
        return size
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).roundToInt().coerceAtLeast(1),
            (bitmap.height * ratio).roundToInt().coerceAtLeast(1),
            true,
        )
    }

    private fun exifOrientation(stream: InputStream): Int =
        runCatching {
            ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun rotate(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun Drawable.toBitmap(): Bitmap {
        if (this is BitmapDrawable && bitmap != null) return bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val w = intrinsicWidth.coerceIn(1, MAX_SIDE)
        val h = intrinsicHeight.coerceIn(1, MAX_SIDE)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        setBounds(0, 0, w, h)
        draw(canvas)
        return bitmap
    }

    companion object {
        private const val TAG = "ImageStore"
        /** Longest side of a saved picture, in pixels. Sharp on a phone screen, a few hundred KB. */
        const val MAX_SIDE = 2048
        private const val THUMB_SIDE = 900
        /** Smaller than this is an icon or avatar, not a picture. */
        private const val MIN_SIDE = 48
        private const val JPEG_QUALITY = 88
        private const val ORPHAN_AGE_MS = 10 * 60 * 1000L
        private val CACHE_BYTES = (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(48L * 1024 * 1024).toInt()
    }
}
