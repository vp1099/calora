package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {

    private const val MAX_IMAGE_DIMENSION_PX = 1280

    fun createTempScanImageUri(context: Context): Pair<Uri, File> {
        val scansDir = File(context.cacheDir, "scans").apply { mkdirs() }
        // Clean up stale temp photos older than 1 hour to keep app cache tiny
        val cutoff = System.currentTimeMillis() - 3_600_000L
        scansDir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
        val file = File(scansDir, "scan_${System.currentTimeMillis()}.jpg")
        runCatching { file.createNewFile() }
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return uri to file
    }

    suspend fun loadScaledBitmap(
        context: Context,
        uri: Uri,
        backingFile: File? = null,
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val openStream: () -> InputStream = {
                if (backingFile != null && backingFile.exists() && backingFile.length() > 0L) {
                    FileInputStream(backingFile)
                } else {
                    context.contentResolver.openInputStream(uri)
                        ?: error("Could not open selected image.")
                }
            }

            // Note: decodeStream returns null when inJustDecodeBounds = true; inspect bounds separately.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream().use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                error("Selected file is not a valid image.")
            }

            var inSampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / inSampleSize > MAX_IMAGE_DIMENSION_PX * 2) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = openStream().use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Could not decode image.")

            val rotated = applyExifRotation(openStream, backingFile, decoded)
            scaleDownIfNeeded(rotated, MAX_IMAGE_DIMENSION_PX)
        }
    }

    private fun applyExifRotation(
        openStream: () -> InputStream,
        backingFile: File?,
        bitmap: Bitmap,
    ): Bitmap {
        val orientation = runCatching {
            val exif = if (backingFile != null && backingFile.exists() && backingFile.length() > 0L) {
                ExifInterface(backingFile.absolutePath)
            } else {
                openStream().use { stream -> ExifInterface(stream) }
            }
            exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        val result = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (result !== bitmap) {
            bitmap.recycle()
        }
        return result
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) {
            bitmap.recycle()
        }
        return scaled
    }
}
