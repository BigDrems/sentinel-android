package com.makersphere.biomapleyte.ui.images

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException

private const val TAG = "PhotoDecoding"

/**
 * Loads a shrunk, upright copy of a photo: never the full 12-megapixel image.
 * The short side ends up between [minSidePx] and twice that.
 * Slow (reads the file): call it on a background thread. Null if the file is missing or broken.
 */
fun decodeSampledPhoto(file: File, minSidePx: Int): ImageBitmap? {
    if (!file.exists()) return null
    // First read only the size, then load a version shrunk by a power of two.
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    var shrink = 1
    while (minOf(options.outWidth, options.outHeight) / (shrink * 2) >= minSidePx) shrink *= 2
    options.inJustDecodeBounds = false
    options.inSampleSize = shrink
    val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null

    // Cameras often save photos sideways plus a note (EXIF) saying how to turn them.
    // AndroidX's ExifInterface, not android.media's: the platform one has bugs on older
    // Android versions (lint ExifInterface), and minSdk is 26.
    val degrees = try {
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } catch (e: IOException) {
        Log.w(TAG, "Could not read a photo's rotation", e)
        0f
    }
    if (degrees == 0f) return bitmap.asImageBitmap()
    val turn = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, turn, true).asImageBitmap()
}
