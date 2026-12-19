package com.aethercam.app.imaging

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import com.aethercam.app.ColorPresetOption
import com.aethercam.app.NativeColorEngine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LatestMedia(
    val uri: Uri,
    val isVideo: Boolean,
    val dateAddedSec: Long = 0L,
)

data class GradedResult(
    val rawFile: File?,
    val gradedFile: File?,
    val preset: ColorPresetOption,
    val strength: Float,
    val rustMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val savedUri: Uri? = null,
    val isVideo: Boolean = false,
)

object PhotoProcessor {
    private val copiedExifTags = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
    )

    fun readRotationDegrees(file: File): Int {
        return try {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Throwable) {
            0
        }
    }

    suspend fun gradeCapture(
        cacheDir: File,
        rawFile: File,
        preset: ColorPresetOption,
        strength: Float,
        rotationDegrees: Int,
        aspectRatioId: Int,
        applyPortraitBokeh: Boolean = false,
    ): GradedResult = withContext(Dispatchers.IO) {
        val outputFile = File(cacheDir, "graded_${System.currentTimeMillis()}.jpg")

        val ms = NativeColorEngine.processImageWithAspect(
            inputPath = rawFile.absolutePath,
            outputPath = outputFile.absolutePath,
            presetId = preset.id,
            strength = strength.coerceIn(0f, 1f),
            rotationDegrees = rotationDegrees,
            aspectRatioId = aspectRatioId,
        )
        if (ms < 0L) {
            throw IllegalStateException("Rust color engine failed to process capture")
        }

        if (applyPortraitBokeh) {
            PortraitBokeh.applyBokehInPlace(outputFile)
        }

        copyCoreExif(rawFile, outputFile)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(outputFile.absolutePath, bounds)

        GradedResult(
            rawFile = rawFile,
            gradedFile = outputFile,
            preset = preset,
            strength = strength,
            rustMs = ms,
            width = bounds.outWidth,
            height = bounds.outHeight,
            rotationDegrees = rotationDegrees,
        )
    }

    private fun copyCoreExif(sourceFile: File, destFile: File) {
        try {
            val src = ExifInterface(sourceFile.absolutePath)
            val dst = ExifInterface(destFile.absolutePath)
            for (tag in copiedExifTags) {
                val value = src.getAttribute(tag)
                if (!value.isNullOrEmpty()) {
                    dst.setAttribute(tag, value)
                }
            }
            dst.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL.toString(),
            )
            dst.setAttribute(
                ExifInterface.TAG_SOFTWARE,
                "AetherCam (${NativeColorEngine.safeEngineVersion()})",
            )
            dst.saveAttributes()
        } catch (_: Throwable) {
        }
    }

    fun decodeSampledBitmap(
        file: File,
        maxDimension: Int = 2048,
        applyExifRotation: Boolean = false,
    ): Bitmap? {
        if (!file.exists()) {
            return null
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null

        if (!applyExifRotation) {
            return bitmap
        }

        val rotation = readRotationDegrees(file)
        if (rotation == 0) {
            return bitmap
        }

        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    suspend fun extractVideoFrame(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun saveToGallery(
        context: Context,
        sourceFile: File,
        preset: ColorPresetOption,
    ): Uri? = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val presetSlug = preset.label.lowercase(Locale.US).replace(" ", "_")
        val fileName = "AetherCam_${stamp}_${presetSlug}.jpg"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/AetherCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null

        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("Unable to open MediaStore output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val complete = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, complete, null, null)
            }
            uri
        } catch (_: Throwable) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun deleteFromGallery(
        context: Context,
        uri: Uri,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.delete(uri, null, null) > 0
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun queryLatestCameraMedia(context: Context): LatestMedia? = withContext(Dispatchers.IO) {
        val imageLatest = queryLatestInCollection(
            context = context,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            filterAetherCam = true,
        ) ?: queryLatestInCollection(
            context = context,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            filterAetherCam = false,
        )

        val videoLatest = queryLatestInCollection(
            context = context,
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            filterAetherCam = true,
        ) ?: queryLatestInCollection(
            context = context,
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            filterAetherCam = false,
        )

        when {
            imageLatest == null -> videoLatest
            videoLatest == null -> imageLatest
            videoLatest.dateAddedSec > imageLatest.dateAddedSec -> videoLatest
            else -> imageLatest
        }
    }

    private fun queryLatestInCollection(
        context: Context,
        collection: Uri,
        isVideo: Boolean,
        filterAetherCam: Boolean,
    ): LatestMedia? {
        return try {
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DATE_ADDED,
            )
            val selection = if (filterAetherCam && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            } else {
                null
            }
            val selectionArgs = if (selection != null) arrayOf("%AetherCam%") else null
            val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

            context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                    val added = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED))
                    LatestMedia(
                        uri = ContentUris.withAppendedId(collection, id),
                        isVideo = isVideo,
                        dateAddedSec = added,
                    )
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun loadThumbnailForUri(
        context: Context,
        uri: Uri,
        isVideo: Boolean,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                return@withContext context.contentResolver.loadThumbnail(uri, Size(256, 256), null)
            } catch (_: Throwable) {
            }
        }
        if (isVideo) {
            extractVideoFrame(context, uri)
        } else {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
