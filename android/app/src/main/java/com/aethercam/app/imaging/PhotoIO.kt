package com.aethercam.app.imaging

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import com.aethercam.app.EditState
import com.aethercam.app.NativePhotoEngine
import com.aethercam.app.PhotoStyleOption
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PhotoIO {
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

    suspend fun copyUriToCache(context: Context, uri: Uri, cacheDir: File): Pair<File, Int> =
        withContext(Dispatchers.IO) {
            val dest = File(cacheDir, "src_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("Unable to read selected image")
            dest to readRotationDegrees(dest)
        }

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

    suspend fun prepareOriginalPreview(
        cacheDir: File,
        sourceFile: File,
        rotationDegrees: Int,
        maxDimension: Int = 1280,
    ): File = withContext(Dispatchers.IO) {
        val out = File(cacheDir, "orig_preview_${System.currentTimeMillis()}.jpg")
        val ms = NativePhotoEngine.processPhoto(
            inputPath = sourceFile.absolutePath,
            outputPath = out.absolutePath,
            styleId = PhotoStyleOption.ORIGINAL.id,
            intensity = 0f,
            clarity = 0f,
            light = 0f,
            warmth = 0f,
            hdMode = false,
            maxDimension = maxDimension,
            rotationDegrees = rotationDegrees,
        )
        if (ms < 0L) {
            throw IllegalStateException("Preview failed")
        }
        out
    }

    suspend fun renderPreview(
        cacheDir: File,
        sourceFile: File,
        rotationDegrees: Int,
        edit: EditState,
        maxDimension: Int = 1280,
    ): Pair<File, Long> = withContext(Dispatchers.IO) {
        val out = File(cacheDir, "edit_preview_${System.currentTimeMillis()}.jpg")
        val ms = NativePhotoEngine.processPhoto(
            inputPath = sourceFile.absolutePath,
            outputPath = out.absolutePath,
            styleId = edit.style.id,
            intensity = edit.intensity,
            clarity = edit.clarity,
            light = edit.light,
            warmth = edit.warmth,
            hdMode = edit.hdMode,
            maxDimension = maxDimension,
            rotationDegrees = rotationDegrees,
        )
        if (ms < 0L) {
            throw IllegalStateException("Render failed")
        }
        out to ms
    }

    suspend fun exportFullRes(
        context: Context,
        cacheDir: File,
        sourceFile: File,
        rotationDegrees: Int,
        edit: EditState,
    ): Pair<Uri?, Long> = withContext(Dispatchers.IO) {
        val tempOut = File(cacheDir, "export_${System.currentTimeMillis()}.jpg")
        val ms = NativePhotoEngine.processPhoto(
            inputPath = sourceFile.absolutePath,
            outputPath = tempOut.absolutePath,
            styleId = edit.style.id,
            intensity = edit.intensity,
            clarity = edit.clarity,
            light = edit.light,
            warmth = edit.warmth,
            hdMode = edit.hdMode,
            maxDimension = 0,
            rotationDegrees = rotationDegrees,
        )
        if (ms < 0L) {
            tempOut.delete()
            return@withContext null to -1L
        }

        copyCoreExif(sourceFile, tempOut)
        val uri = saveToGallery(context, tempOut, edit.style)
        tempOut.delete()
        uri to ms
    }

    private fun copyCoreExif(source: File, dest: File) {
        try {
            val src = ExifInterface(source.absolutePath)
            val dst = ExifInterface(dest.absolutePath)
            for (tag in copiedExifTags) {
                val value = src.getAttribute(tag)
                if (!value.isNullOrEmpty()) {
                    dst.setAttribute(tag, value)
                }
            }
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            dst.setAttribute(ExifInterface.TAG_SOFTWARE, "Aether (${NativePhotoEngine.safeEngineVersion()})")
            dst.saveAttributes()
        } catch (_: Throwable) {
        }
    }

    private fun saveToGallery(context: Context, file: File, style: PhotoStyleOption): Uri? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val slug = style.label.lowercase(Locale.US)
        val name = "Aether_${stamp}_${slug}.jpg"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/AetherCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Stream failed")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null,
                )
            }
            uri
        } catch (_: Throwable) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun queryRecentEditedPhotos(context: Context, limit: Int = 12): List<Uri> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<Uri>()
            try {
                val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                } else {
                    null
                }
                val args = if (selection != null) arrayOf("%AetherCam%") else null
                val sort = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
                context.contentResolver.query(collection, projection, selection, args, sort)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    while (cursor.moveToNext() && results.size < limit) {
                        results.add(ContentUris.withAppendedId(collection, cursor.getLong(idCol)))
                    }
                }
            } catch (_: Throwable) {
            }
            results
        }

    suspend fun loadThumbnail(context: Context, uri: Uri, size: Int = 480): Bitmap? =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    return@withContext context.contentResolver.loadThumbnail(uri, Size(size, size), null)
                } catch (_: Throwable) {
                }
            }
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } catch (_: Throwable) {
                null
            }
        }

    suspend fun decodeBitmap(file: File, maxDim: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }
}
