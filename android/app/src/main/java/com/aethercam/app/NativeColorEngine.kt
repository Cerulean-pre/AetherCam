package com.aethercam.app

enum class ColorPresetOption(val id: Int, val label: String) {
    ORIGINAL(-1, "Original"),
    NATURAL(0, "Natural"),
    WARM_FILM(1, "Warm Film"),
    CLEAN_NEUTRAL(2, "Clean Neutral"),
}

object NativeColorEngine {
    val loadError: String? = try {
        System.loadLibrary("aether_color_engine")
        null
    } catch (t: Throwable) {
        t.message ?: t::class.java.simpleName
    }

    @JvmStatic
    external fun engineVersion(): String

    @JvmStatic
    external fun processImage(
        inputPath: String,
        outputPath: String,
        presetId: Int,
        strength: Float,
        rotationDegrees: Int,
    ): Long

    @JvmStatic
    external fun processImageWithAspect(
        inputPath: String,
        outputPath: String,
        presetId: Int,
        strength: Float,
        rotationDegrees: Int,
        aspectRatioId: Int,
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
