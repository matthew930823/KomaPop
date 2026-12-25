package com.mangalens.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.mangalens.app.data.model.NormalizedBox
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class BubbleColors(
    val backgroundArgb: Int,
    val textArgb: Int,
    val isDarkBubble: Boolean,
)

object ImageProcessor {

    const val SINGLE_PAGE_UPLOAD_MAX_EDGE = 1120
    const val DOUBLE_PAGE_UPLOAD_MAX_EDGE = 1680
    const val UPLOAD_JPEG_QUALITY = 78

    fun decodeAndOrientBitmap(file: File, maxDimension: Int = 2048): Bitmap? {
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
            val orientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            applyExifOrientation(raw, orientation)
        }.onFailure { err ->
            Log.e("ImageProcessor", "Failed to decode file=${file.absolutePath}", err)
        }.getOrNull()
    }

    fun decodeAndOrientBitmap(context: Context, uri: Uri, maxDimension: Int = 2048): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    // Software allocator is required so sampleBubbleColors() can call bitmap.getPixel()
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > maxDimension && w > 0 && h > 0) {
                        val scale = maxDimension.toFloat() / longest.toFloat()
                        val targetW = (w * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (h * scale).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.onFailure { err ->
                Log.w("ImageProcessor", "ImageDecoder failed for uri=$uri, falling back to temp file", err)
            }.getOrNull()

            if (decoded != null) {
                return decoded
            }
        }

        // Single-read temp file fallback (supports API 26-27 and single-use content provider streams)
        val tempFile = File(context.cacheDir, "gallery_import_${System.nanoTime()}.img")
        return try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
            if (!copied || tempFile.length() == 0L) {
                Log.e("ImageProcessor", "Failed to copy uri=$uri into temp file")
                null
            } else {
                decodeAndOrientBitmap(tempFile, maxDimension)
            }
        } catch (t: Throwable) {
            Log.e("ImageProcessor", "Failed to decode uri=$uri via fallback", t)
            null
        } finally {
            tempFile.delete()
        }
    }

    fun encodeForHistoryStorage(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return out.toByteArray()
    }

    fun decodeThumbnail(file: File, maxDimension: Int = 360): Bitmap? {
        return decodeAndOrientBitmap(file, maxDimension)
    }

    fun prepareFileForApiUpload(
        file: File,
        isDoublePage: Boolean,
        enhanceLowLight: Boolean,
    ): ByteArray? {
        val maxEdge = if (isDoublePage) DOUBLE_PAGE_UPLOAD_MAX_EDGE else SINGLE_PAGE_UPLOAD_MAX_EDGE
        val bitmap = decodeAndOrientBitmap(file, maxDimension = maxEdge) ?: return null
        return try {
            prepareForApiUpload(
                bitmap = bitmap,
                isDoublePage = isDoublePage,
                enhanceLowLight = enhanceLowLight,
            )
        } finally {
            bitmap.recycle()
        }
    }

    fun prepareForApiUpload(
        bitmap: Bitmap,
        isDoublePage: Boolean,
        enhanceLowLight: Boolean,
    ): ByteArray {
        val maxEdge = if (isDoublePage) DOUBLE_PAGE_UPLOAD_MAX_EDGE else SINGLE_PAGE_UPLOAD_MAX_EDGE
        val longest = max(bitmap.width, bitmap.height)
        val scaled = if (longest > maxEdge) {
            val scale = maxEdge.toFloat() / longest.toFloat()
            val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }

        val uploadBitmap = if (enhanceLowLight) {
            applyGentleContrastLift(scaled)
        } else {
            scaled
        }

        val out = ByteArrayOutputStream()
        uploadBitmap.compress(Bitmap.CompressFormat.JPEG, UPLOAD_JPEG_QUALITY, out)
        if (uploadBitmap !== scaled && uploadBitmap !== bitmap) {
            uploadBitmap.recycle()
        }
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return out.toByteArray()
    }

    fun sampleBubbleColors(bitmap: Bitmap, box: NormalizedBox): BubbleColors {
        val c = box.clamped()
        val left = ((c.xmin / 1000f) * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
        val right = ((c.xmax / 1000f) * bitmap.width).roundToInt().coerceIn(left, bitmap.width - 1)
        val top = ((c.ymin / 1000f) * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
        val bottom = ((c.ymax / 1000f) * bitmap.height).roundToInt().coerceIn(top, bitmap.height - 1)

        val insetX = ((right - left) * 0.08f).roundToInt()
        val insetY = ((bottom - top) * 0.08f).roundToInt()
        val sLeft = (left + insetX).coerceIn(0, bitmap.width - 1)
        val sRight = (right - insetX).coerceIn(sLeft, bitmap.width - 1)
        val sTop = (top + insetY).coerceIn(0, bitmap.height - 1)
        val sBottom = (bottom - insetY).coerceIn(sTop, bitmap.height - 1)

        val luminances = mutableListOf<Float>()
        val reds = mutableListOf<Int>()
        val greens = mutableListOf<Int>()
        val blues = mutableListOf<Int>()

        val steps = 8
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val x = (sLeft + (sRight - sLeft) * t).roundToInt().coerceIn(0, bitmap.width - 1)
            val y = (sTop + (sBottom - sTop) * t).roundToInt().coerceIn(0, bitmap.height - 1)

            val perimeterPoints = listOf(
                x to sTop,
                x to sBottom,
                sLeft to y,
                sRight to y,
            )
            for ((px, py) in perimeterPoints) {
                val pixel = bitmap.getPixel(px, py)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                luminances += lum
                reds += r
                greens += g
                blues += b
            }
        }

        if (luminances.isEmpty()) {
            return BubbleColors(
                backgroundArgb = Color.rgb(252, 251, 248),
                textArgb = Color.rgb(21, 21, 24),
                isDarkBubble = false,
            )
        }

        val sortedLum = luminances.sorted()
        val medianLum = sortedLum[sortedLum.size / 2]

        return if (medianLum >= 0.58f) {
            val r = reds.sorted()[reds.size / 2]
            val g = greens.sorted()[greens.size / 2]
            val b = blues.sorted()[blues.size / 2]
            // Gently blend with crisp warm manga paper to reduce yellow indoor cast
            val bgR = ((r * 0.35f) + (252f * 0.65f)).roundToInt().coerceIn(0, 255)
            val bgG = ((g * 0.35f) + (251f * 0.65f)).roundToInt().coerceIn(0, 255)
            val bgB = ((b * 0.35f) + (247f * 0.65f)).roundToInt().coerceIn(0, 255)
            BubbleColors(
                backgroundArgb = Color.argb(246, bgR, bgG, bgB),
                textArgb = Color.rgb(21, 21, 24),
                isDarkBubble = false,
            )
        } else {
            BubbleColors(
                backgroundArgb = Color.argb(240, 20, 20, 24),
                textArgb = Color.rgb(247, 247, 247),
                isDarkBubble = true,
            )
        }
    }

    private fun applyGentleContrastLift(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val contrast = 1.12f
        val brightness = 6f
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        if (longest > maxDimension) {
            while ((longest / inSampleSize) > maxDimension) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }
}
