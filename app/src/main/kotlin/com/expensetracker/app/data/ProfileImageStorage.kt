package com.expensetracker.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Decodes a picked image URI, normalizes orientation/dimensions, and stores it
 * inside app-private files so the profile avatar persists offline across restarts.
 */
object ProfileImageStorage {

    private const val MAX_AVATAR_DIMENSION_PX = 512
    private const val FILE_PREFIX = "profile_avatar_"

    suspend fun saveProfileImage(context: Context, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver

                val orientation = resolver.openInputStream(sourceUri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                    "Unable to read selected image"
                }

                val sampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: error("Unable to decode selected image")

                val rotated = applyExifOrientation(decoded, orientation)
                if (rotated !== decoded) decoded.recycle()

                val scaled = scaleDownIfNeeded(rotated)
                if (scaled !== rotated) rotated.recycle()

                // Remove any prior avatar files before writing the new timestamped file
                context.filesDir.listFiles()
                    ?.filter { it.name.startsWith(FILE_PREFIX) && it.name.endsWith(".jpg") }
                    ?.forEach { it.delete() }

                val outFile = File(
                    context.filesDir,
                    "$FILE_PREFIX${System.currentTimeMillis()}.jpg"
                )
                FileOutputStream(outFile).use { fos ->
                    check(scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)) {
                        "Failed to save profile image"
                    }
                }
                scaled.recycle()
                outFile.absolutePath
            }
        }

    fun deleteProfileImage(path: String) {
        if (path.isBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists() && file.name.startsWith(FILE_PREFIX)) {
                file.delete()
            }
        }
    }

    private fun calculateSampleSize(width: Int, height: Int): Int {
        var inSampleSize = 1
        val maxSide = maxOf(width, height)
        while (maxSide / inSampleSize > MAX_AVATAR_DIMENSION_PX * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= MAX_AVATAR_DIMENSION_PX) return bitmap
        val ratio = MAX_AVATAR_DIMENSION_PX.toFloat() / maxSide.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
