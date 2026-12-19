package com.aethercam.app.camera

import android.content.Context
import androidx.camera.core.ImageCapture
import com.aethercam.app.ColorPresetOption

data class SavedCameraSettings(
    val showGrid: Boolean = false,
    val showLevel: Boolean = false,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val timerOption: TimerOption = TimerOption.OFF,
    val flashMode: Int = ImageCapture.FLASH_MODE_OFF,
    val cameraMode: CameraMode = CameraMode.PHOTO,
    val selectedPreset: ColorPresetOption = ColorPresetOption.NATURAL,
    val lutStrength: Float = 0.85f,
)

class CameraPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): SavedCameraSettings {
        val ratioId = prefs.getInt(KEY_ASPECT_RATIO, AspectRatioOption.RATIO_4_3.id)
        val timerSec = prefs.getInt(KEY_TIMER, TimerOption.OFF.seconds)
        val flashMode = prefs.getInt(KEY_FLASH_MODE, ImageCapture.FLASH_MODE_OFF)
        val modeName = prefs.getString(KEY_CAMERA_MODE, CameraMode.PHOTO.name)
        val presetId = prefs.getInt(KEY_PRESET_ID, ColorPresetOption.NATURAL.id)
        val lutStrength = prefs.getFloat(KEY_LUT_STRENGTH, 0.85f).coerceIn(0f, 1f)

        return SavedCameraSettings(
            showGrid = prefs.getBoolean(KEY_SHOW_GRID, false),
            showLevel = prefs.getBoolean(KEY_SHOW_LEVEL, false),
            aspectRatio = AspectRatioOption.entries.firstOrNull { it.id == ratioId } ?: AspectRatioOption.RATIO_4_3,
            timerOption = TimerOption.entries.firstOrNull { it.seconds == timerSec } ?: TimerOption.OFF,
            flashMode = flashMode,
            cameraMode = CameraMode.entries.firstOrNull { it.name == modeName } ?: CameraMode.PHOTO,
            selectedPreset = ColorPresetOption.entries.firstOrNull { it.id == presetId } ?: ColorPresetOption.NATURAL,
            lutStrength = lutStrength,
        )
    }

    fun setShowGrid(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_GRID, enabled).apply()
    }

    fun setShowLevel(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_LEVEL, enabled).apply()
    }

    fun setAspectRatio(option: AspectRatioOption) {
        prefs.edit().putInt(KEY_ASPECT_RATIO, option.id).apply()
    }

    fun setTimerOption(option: TimerOption) {
        prefs.edit().putInt(KEY_TIMER, option.seconds).apply()
    }

    fun setFlashMode(mode: Int) {
        prefs.edit().putInt(KEY_FLASH_MODE, mode).apply()
    }

    fun setCameraMode(mode: CameraMode) {
        prefs.edit().putString(KEY_CAMERA_MODE, mode.name).apply()
    }

    fun setSelectedPreset(preset: ColorPresetOption) {
        prefs.edit().putInt(KEY_PRESET_ID, preset.id).apply()
    }

    fun setLutStrength(strength: Float) {
        prefs.edit().putFloat(KEY_LUT_STRENGTH, strength.coerceIn(0f, 1f)).apply()
    }

    companion object {
        private const val PREFS_NAME = "aethercam_prefs"
        private const val KEY_SHOW_GRID = "show_grid"
        private const val KEY_SHOW_LEVEL = "show_level"
        private const val KEY_ASPECT_RATIO = "aspect_ratio"
        private const val KEY_TIMER = "timer_seconds"
        private const val KEY_FLASH_MODE = "flash_mode"
        private const val KEY_CAMERA_MODE = "camera_mode"
        private const val KEY_PRESET_ID = "preset_id"
        private const val KEY_LUT_STRENGTH = "lut_strength"
    }
}
