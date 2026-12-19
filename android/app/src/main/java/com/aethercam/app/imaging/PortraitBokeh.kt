package com.aethercam.app.imaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

object PortraitBokeh {
    private val segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(options)
    }

    suspend fun applyBokehInPlace(file: File, maxDimension: Int = 2200): Boolean = withContext(Dispatchers.IO) {
        try {
            val fgBitmap = decodeCapped(file, maxDimension) ?: return@withContext false
            val maskResult = detectMask(fgBitmap) ?: run {
                fgBitmap.recycle()
                return@withContext false
            }

            val width = fgBitmap.width
            val height = fgBitmap.height
            val maskWidth = maskResult.width
            val maskHeight = maskResult.height
            val maskFloats = maskResult.confidences

            val hasSubject = maskFloats.any { it > 0.6f }
            val hasBackground = maskFloats.any { it < 0.2f }
            if (!hasSubject || !hasBackground) {
                fgBitmap.recycle()
                return@withContext false
            }

            val blurredBg = createBlurredBackground(fgBitmap)
            val fgPixels = IntArray(width * height)
            val bgPixels = IntArray(width * height)
            fgBitmap.getPixels(fgPixels, 0, width, 0, 0, width, height)
            blurredBg.getPixels(bgPixels, 0, width, 0, 0, width, height)
            blurredBg.recycle()

            val outPixels = IntArray(width * height)
            val scaleX = maskWidth.toFloat() / width.toFloat()
            val scaleY = maskHeight.toFloat() / height.toFloat()

            for (y in 0 until height) {
                val my = ((y * scaleY).toInt()).coerceIn(0, maskHeight - 1)
                val rowOffset = y * width
                val maskRow = my * maskWidth
                for (x in 0 until width) {
                    val mx = ((x * scaleX).toInt()).coerceIn(0, maskWidth - 1)
                    val conf = maskFloats[maskRow + mx]
                    val t = ((conf - 0.25f) / 0.60f).coerceIn(0f, 1f)
                    val alpha = t * t * (3f - 2f * t)

                    val fg = fgPixels[rowOffset + x]
                    val bg = bgPixels[rowOffset + x]

                    val r = (Color.red(bg) + (Color.red(fg) - Color.red(bg)) * alpha).toInt().coerceIn(0, 255)
                    val g = (Color.green(bg) + (Color.green(fg) - Color.green(bg)) * alpha).toInt().coerceIn(0, 255)
                    val b = (Color.blue(bg) + (Color.blue(fg) - Color.blue(bg)) * alpha).toInt().coerceIn(0, 255)
                    outPixels[rowOffset + x] = Color.rgb(r, g, b)
                }
            }

            fgBitmap.setPixels(outPixels, 0, width, 0, 0, width, height)
            FileOutputStream(file).use { out ->
                fgBitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
            }
            fgBitmap.recycle()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private data class MaskData(
        val width: Int,
        val height: Int,
        val confidences: FloatArray,
    )

    private suspend fun detectMask(bitmap: Bitmap): MaskData? = suspendCancellableCoroutine { cont ->
        val input = InputImage.fromBitmap(bitmap, 0)
        segmenter.process(input)
            .addOnSuccessListener { mask ->
                if (!cont.isActive) return@addOnSuccessListener
                val buf = mask.buffer
                buf.rewind()
                val arr = FloatArray(mask.width * mask.height)
                for (i in arr.indices) {
                    arr[i] = buf.float
                }
                cont.resume(MaskData(mask.width, mask.height, arr))
            }
            .addOnFailureListener {
                if (cont.isActive) {
                    cont.resume(null)
                }
            }
    }

    private fun decodeCapped(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
            sample *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun createBlurredBackground(source: Bitmap): Bitmap {
        val smallW = max(1, source.width / 8)
        val smallH = max(1, source.height / 8)
        val downscaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val pixels = IntArray(smallW * smallH)
        downscaled.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)

        repeat(3) {
            boxBlurPass(pixels, smallW, smallH, radius = 3)
        }

        downscaled.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        val upscaled = Bitmap.createScaledBitmap(downscaled, source.width, source.height, true)
        if (upscaled !== downscaled) {
            downscaled.recycle()
        }
        return upscaled
    }

    private fun boxBlurPass(pixels: IntArray, w: Int, h: Int, radius: Int) {
        val temp = IntArray(pixels.size)
        val window = radius * 2 + 1

        for (y in 0 until h) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            val row = y * w
            for (k in -radius..radius) {
                val px = pixels[row + k.coerceIn(0, w - 1)]
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
            }
            for (x in 0 until w) {
                temp[row + x] = Color.rgb(rSum / window, gSum / window, bSum / window)
                val outIdx = max(0, x - radius)
                val inIdx = min(w - 1, x + radius + 1)
                val pOut = pixels[row + outIdx]
                val pIn = pixels[row + inIdx]
                rSum += Color.red(pIn) - Color.red(pOut)
                gSum += Color.green(pIn) - Color.green(pOut)
                bSum += Color.blue(pIn) - Color.blue(pOut)
            }
        }

        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -radius..radius) {
                val px = temp[k.coerceIn(0, h - 1) * w + x]
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
            }
            for (y in 0 until h) {
                pixels[y * w + x] = Color.rgb(rSum / window, gSum / window, bSum / window)
                val outIdx = max(0, y - radius)
                val inIdx = min(h - 1, y + radius + 1)
                val pOut = temp[outIdx * w + x]
                val pIn = temp[inIdx * w + x]
                rSum += Color.red(pIn) - Color.red(pOut)
                gSum += Color.green(pIn) - Color.green(pOut)
                bSum += Color.blue(pIn) - Color.blue(pOut)
            }
        }
    }
}
