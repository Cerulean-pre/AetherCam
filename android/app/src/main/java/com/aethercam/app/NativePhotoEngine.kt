package com.aethercam.app

enum class PhotoStyleOption(val id: Int, val label: String) {
    ORIGINAL(-1, "Original"),
    NATURAL(0, "Natural"),
    GLOW(1, "Glow"),
    RICH(2, "Rich"),
    COOL(3, "Cool"),
}

data class EditState(
    val style: PhotoStyleOption = PhotoStyleOption.NATURAL,
    val intensity: Float = 0.85f,
    val clarity: Float = 0.45f,
    val light: Float = 0.0f,
    val warmth: Float = 0.0f,
    val hdMode: Boolean = false,
)

object NativePhotoEngine {
    val loadError: String? = try {
        System.loadLibrary("aether_photo_engine")
        null
    } catch (t: Throwable) {
        t.message ?: t::class.java.simpleName
    }

    @JvmStatic
    external fun engineVersion(): String

    @JvmStatic
    external fun processPhoto(
        inputPath: String,
        outputPath: String,
        styleId: Int,
        intensity: Float,
        clarity: Float,
        light: Float,
        warmth: Float,
        hdMode: Boolean,
        maxDimension: Int,
        rotationDegrees: Int,
    ): Long

    fun safeEngineVersion(): String {
        if (loadError != null) {
            return "Load failed: $loadError"
        }
        return try {
            engineVersion()
        } catch (t: Throwable) {
            "JNI error: ${t.message ?: t::class.java.simpleName}"
        }
    }
}
