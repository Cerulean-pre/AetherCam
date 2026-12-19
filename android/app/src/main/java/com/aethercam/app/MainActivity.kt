package com.aethercam.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aethercam.app.camera.AspectRatioOption
import com.aethercam.app.camera.CameraBindingInfo
import com.aethercam.app.camera.CameraController
import com.aethercam.app.camera.CameraMode
import com.aethercam.app.camera.CameraPreferences
import com.aethercam.app.camera.ProSettings
import com.aethercam.app.camera.TimerOption
import com.aethercam.app.camera.rememberDeviceRollDegrees
import com.aethercam.app.imaging.LatestMedia
import com.aethercam.app.imaging.PhotoProcessor
import com.aethercam.app.ui.AetherCamTheme
import com.aethercam.app.ui.CameraScreen
import com.aethercam.app.ui.PermissionRequestScreen
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val engineVersion = NativeColorEngine.safeEngineVersion()
        Log.i(TAG, "Engine initialized: $engineVersion")

        setContent {
            AetherCamTheme {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                val scope = rememberCoroutineScope()

                var hasCameraPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED,
                    )
                }

                var hasAudioPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED,
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    hasCameraPermission = granted
                }

                val audioLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    hasAudioPermission = granted
                }

                val cameraPrefs = remember { CameraPreferences(context) }
                val initialSettings = remember { cameraPrefs.load() }
                val cameraController = remember { CameraController(context) }
                var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
                var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
                var cameraMode by remember { mutableStateOf(initialSettings.cameraMode) }
                var aspectRatio by remember { mutableStateOf(initialSettings.aspectRatio) }
                var timerOption by remember { mutableStateOf(initialSettings.timerOption) }
                var showGrid by remember { mutableStateOf(initialSettings.showGrid) }
                var showLevel by remember { mutableStateOf(initialSettings.showLevel) }
                var isDrawerOpen by remember { mutableStateOf(false) }
                var flashMode by remember { mutableIntStateOf(initialSettings.flashMode) }
                var exposureIndex by remember { mutableIntStateOf(0) }
                var proSettings by remember { mutableStateOf(ProSettings()) }
                var selectedPreset by remember { mutableStateOf(initialSettings.selectedPreset) }
                var lutStrength by remember { mutableFloatStateOf(initialSettings.lutStrength) }
                var bindingInfo by remember { mutableStateOf(CameraBindingInfo()) }

                var isProcessing by remember { mutableStateOf(false) }
                var isRecording by remember { mutableStateOf(false) }
                var recordingSeconds by remember { mutableLongStateOf(0L) }
                var countdownRemaining by remember { mutableIntStateOf(0) }
                var shutterFlashTick by remember { mutableIntStateOf(0) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                var latestMedia by remember { mutableStateOf<LatestMedia?>(null) }
                var lastThumbnail by remember { mutableStateOf<Bitmap?>(null) }

                val rollDegrees by rememberDeviceRollDegrees(enabled = showLevel)

                DisposableEffect(Unit) {
                    onDispose {
                        cameraController.unbind()
                    }
                }

                LaunchedEffect(Unit) {
                    val found = PhotoProcessor.queryLatestCameraMedia(context)
                    if (found != null) {
                        latestMedia = found
                        lastThumbnail = PhotoProcessor.loadThumbnailForUri(context, found.uri, found.isVideo)
                    }
                }

                LaunchedEffect(hasCameraPermission, previewViewRef, lensFacing, cameraMode) {
                    val previewView = previewViewRef ?: return@LaunchedEffect
                    if (!hasCameraPermission) {
                        return@LaunchedEffect
                    }
                    try {
                        errorMessage = null
                        val info = cameraController.bindCamera(
                            lifecycleOwner = lifecycleOwner,
                            previewView = previewView,
                            lensFacing = lensFacing,
                            mode = cameraMode,
                            flashMode = flashMode,
                        )
                        bindingInfo = info
                        exposureIndex = info.currentExposureIndex
                        if (cameraMode == CameraMode.PORTRAIT && info.maxZoomRatio >= 2f) {
                            cameraController.setZoomRatio(2f)
                        }
                        if (cameraMode == CameraMode.PRO) {
                            cameraController.applyProSettings(proSettings, info.proCaps)
                        } else {
                            cameraController.resetAutoControls()
                        }
                        Log.i(
                            TAG,
                            "Camera bound: mode=${cameraMode.label}, lens=$lensFacing, manualSensor=${info.proCaps.supportsManualSensor}, iso=${info.proCaps.minIso}-${info.proCaps.maxIso}, expNs=${info.proCaps.minExposureNs}-${info.proCaps.maxExposureNs}, mf=${info.proCaps.minFocusDistance}",
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        errorMessage = "Camera error: ${t.message ?: t::class.java.simpleName}"
                        Log.e(TAG, "Camera bind failed", t)
                    }
                }

                if (!hasCameraPermission) {
                    PermissionRequestScreen(
                        onGrantClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    )
                    return@AetherCamTheme
                }

                CameraScreen(
                    bindingInfo = bindingInfo,
                    mode = cameraMode,
                    aspectRatio = aspectRatio,
                    timerOption = timerOption,
                    showGrid = showGrid,
                    showLevel = showLevel,
                    rollDegrees = rollDegrees,
                    isDrawerOpen = isDrawerOpen,
                    proSettings = proSettings,
                    selectedPreset = selectedPreset,
                    lutStrength = lutStrength,
                    exposureIndex = exposureIndex,
                    flashMode = flashMode,
                    isProcessing = isProcessing,
                    isRecording = isRecording,
                    recordingSeconds = recordingSeconds,
                    countdownRemaining = countdownRemaining,
                    shutterFlashTick = shutterFlashTick,
                    thumbnailBitmap = lastThumbnail,
                    thumbnailIsVideo = latestMedia?.isVideo == true,
                    errorMessage = errorMessage,
                    onPreviewViewReady = { previewViewRef = it },
                    onSelectMode = { nextMode ->
                        if (nextMode != cameraMode && !isRecording) {
                            cameraMode = nextMode
                            cameraPrefs.setCameraMode(nextMode)
                            isDrawerOpen = false
                            if (nextMode == CameraMode.VIDEO && !hasAudioPermission) {
                                audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    onSelectAspectRatio = {
                        aspectRatio = it
                        cameraPrefs.setAspectRatio(it)
                    },
                    onCycleTimer = {
                        val next = when (timerOption) {
                            TimerOption.OFF -> TimerOption.SEC_3
                            TimerOption.SEC_3 -> TimerOption.SEC_10
                            TimerOption.SEC_10 -> TimerOption.OFF
                        }
                        timerOption = next
                        cameraPrefs.setTimerOption(next)
                    },
                    onToggleGrid = {
                        val next = !showGrid
                        showGrid = next
                        cameraPrefs.setShowGrid(next)
                    },
                    onToggleLevel = {
                        val next = !showLevel
                        showLevel = next
                        cameraPrefs.setShowLevel(next)
                    },
                    onSetDrawerOpen = { isDrawerOpen = it },
                    onProSettingsChange = { updated ->
                        proSettings = updated
                        cameraController.applyProSettings(updated, bindingInfo.proCaps)
                    },
                    onSelectPreset = {
                        selectedPreset = it
                        cameraPrefs.setSelectedPreset(it)
                    },
                    onLutStrengthChange = {
                        lutStrength = it
                        cameraPrefs.setLutStrength(it)
                    },
                    onExposureChange = { idx ->
                        exposureIndex = idx
                        cameraController.setExposureIndex(idx)
                    },
                    onToggleFlash = {
                        val next = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                        flashMode = next
                        cameraPrefs.setFlashMode(next)
                        cameraController.setFlashMode(next)
                    },
                    onSwitchCamera = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                    onTapFocus = { previewView, x, y ->
                        cameraController.focusAt(previewView, x, y)
                    },
                    onZoomChange = { ratio ->
                        cameraController.setZoomRatio(ratio)
                    },
                    onShutterClick = {
                        if (cameraMode == CameraMode.VIDEO) {
                            if (isRecording) {
                                cameraController.stopRecording()
                            } else {
                                isDrawerOpen = false
                                recordingSeconds = 0L
                                isRecording = true
                                errorMessage = null
                                cameraController.startRecording(
                                    withAudio = hasAudioPermission,
                                    onDurationSec = { secs -> recordingSeconds = secs },
                                    onFinalized = { uri, err ->
                                        isRecording = false
                                        if (err != null || uri == null) {
                                            errorMessage = err ?: "Video failed"
                                            Log.e(TAG, "Video error: $err")
                                        } else {
                                            scope.launch {
                                                val media = LatestMedia(uri = uri, isVideo = true)
                                                latestMedia = media
                                                lastThumbnail = PhotoProcessor.loadThumbnailForUri(context, uri, isVideo = true)
                                                Log.i(TAG, "Video saved: $uri")
                                            }
                                        }
                                    },
                                )
                            }
                            return@CameraScreen
                        }

                        if (isProcessing || countdownRemaining > 0) return@CameraScreen
                        isDrawerOpen = false
                        val captureMode = cameraMode
                        val captureRatio = aspectRatio
                        val capturePreset = if (captureMode == CameraMode.PRO) selectedPreset else ColorPresetOption.NATURAL
                        val captureStrength = if (captureMode == CameraMode.PRO) lutStrength else 0.85f

                        scope.launch {
                            if (timerOption.seconds > 0) {
                                for (sec in timerOption.seconds downTo 1) {
                                    countdownRemaining = sec
                                    delay(1000)
                                }
                                countdownRemaining = 0
                            }

                            shutterFlashTick += 1
                            isProcessing = true
                            errorMessage = null
                            val rawFile = File(cacheDir, "raw_${System.currentTimeMillis()}.jpg")
                            var gradedFile: File? = null
                            try {
                                cameraController.captureToFile(rawFile)
                                val rotation = PhotoProcessor.readRotationDegrees(rawFile)
                                val graded = PhotoProcessor.gradeCapture(
                                    cacheDir = cacheDir,
                                    rawFile = rawFile,
                                    preset = capturePreset,
                                    strength = captureStrength,
                                    rotationDegrees = rotation,
                                    aspectRatioId = captureRatio.id,
                                    applyPortraitBokeh = captureMode == CameraMode.PORTRAIT,
                                )
                                gradedFile = graded.gradedFile
                                val savedUri = gradedFile?.let {
                                    PhotoProcessor.saveToGallery(
                                        context = context,
                                        sourceFile = it,
                                        preset = capturePreset,
                                    )
                                }
                                val thumb = gradedFile?.let {
                                    withContext(Dispatchers.IO) {
                                        PhotoProcessor.decodeSampledBitmap(
                                            file = it,
                                            maxDimension = 256,
                                            applyExifRotation = false,
                                        )
                                    }
                                }
                                if (savedUri != null) {
                                    latestMedia = LatestMedia(uri = savedUri, isVideo = false)
                                }
                                if (thumb != null) {
                                    lastThumbnail = thumb
                                }
                                Log.i(
                                    TAG,
                                    "Captured: mode=${captureMode.label}, ratio=${captureRatio.shortLabel}, preset=${capturePreset.label}, str=$captureStrength, rust=${graded.rustMs}ms, size=${graded.width}x${graded.height}, uri=$savedUri",
                                )
                            } catch (t: Throwable) {
                                errorMessage = "Capture failed: ${t.message ?: t::class.java.simpleName}"
                                Log.e(TAG, "Capture pipeline failed", t)
                            } finally {
                                rawFile.delete()
                                gradedFile?.delete()
                                isProcessing = false
                            }
                        }
                    },
                    onThumbnailClick = {
                        val media = latestMedia
                        val opened = try {
                            if (media != null) {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(media.uri, if (media.isVideo) "video/*" else "image/*")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(intent)
                                true
                            } else {
                                false
                            }
                        } catch (_: Throwable) {
                            false
                        }
                        if (!opened) {
                            try {
                                val fallback = Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                                startActivity(fallback)
                            } catch (_: Throwable) {
                                errorMessage = "Gallery unavailable"
                            }
                        }
                    },
                )
            }
        }
    }

    companion object {
        private const val TAG = "AetherCam"
    }
}
