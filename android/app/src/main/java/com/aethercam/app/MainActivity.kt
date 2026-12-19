package com.aethercam.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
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
import com.aethercam.app.camera.ProSettings
import com.aethercam.app.camera.TimerOption
import com.aethercam.app.camera.rememberDeviceRollDegrees
import com.aethercam.app.imaging.GradedResult
import com.aethercam.app.imaging.PhotoProcessor
import com.aethercam.app.ui.AetherCamTheme
import com.aethercam.app.ui.CameraScreen
import com.aethercam.app.ui.PermissionRequestScreen
import com.aethercam.app.ui.ReviewScreen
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

                val cameraController = remember { CameraController(context) }
                var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
                var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
                var cameraMode by remember { mutableStateOf(CameraMode.PHOTO) }
                var aspectRatio by remember { mutableStateOf(AspectRatioOption.RATIO_4_3) }
                var timerOption by remember { mutableStateOf(TimerOption.OFF) }
                var showGrid by remember { mutableStateOf(false) }
                var showLevel by remember { mutableStateOf(false) }
                var isDrawerOpen by remember { mutableStateOf(false) }
                var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
                var exposureIndex by remember { mutableIntStateOf(0) }
                var proSettings by remember { mutableStateOf(ProSettings()) }
                var selectedPreset by remember { mutableStateOf(ColorPresetOption.NATURAL) }
                var lutStrength by remember { mutableFloatStateOf(1.0f) }
                var bindingInfo by remember { mutableStateOf(CameraBindingInfo()) }

                var isProcessing by remember { mutableStateOf(false) }
                var isRecording by remember { mutableStateOf(false) }
                var recordingSeconds by remember { mutableLongStateOf(0L) }
                var countdownRemaining by remember { mutableIntStateOf(0) }
                var shutterFlashTick by remember { mutableIntStateOf(0) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                var lastShot by remember { mutableStateOf<GradedResult?>(null) }
                var lastThumbnail by remember { mutableStateOf<Bitmap?>(null) }
                var showViewer by remember { mutableStateOf(false) }

                val rollDegrees by rememberDeviceRollDegrees(enabled = showLevel && !showViewer)

                DisposableEffect(Unit) {
                    onDispose {
                        cameraController.unbind()
                    }
                }

                LaunchedEffect(hasCameraPermission, previewViewRef, lensFacing, cameraMode, showViewer) {
                    val previewView = previewViewRef ?: return@LaunchedEffect
                    if (!hasCameraPermission || showViewer) {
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

                val viewerShot = lastShot
                if (showViewer && viewerShot != null) {
                    ReviewScreen(
                        result = viewerShot,
                        onBack = { showViewer = false },
                        onDelete = {
                            scope.launch {
                                viewerShot.savedUri?.let { uri ->
                                    PhotoProcessor.deleteFromGallery(context, uri)
                                }
                                viewerShot.rawFile?.delete()
                                viewerShot.gradedFile?.delete()
                                lastShot = null
                                lastThumbnail = null
                                showViewer = false
                            }
                        },
                    )
                } else {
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
                        thumbnailIsVideo = lastShot?.isVideo == true,
                        errorMessage = errorMessage,
                        onPreviewViewReady = { previewViewRef = it },
                        onSelectMode = { nextMode ->
                            if (nextMode != cameraMode && !isRecording) {
                                cameraMode = nextMode
                                isDrawerOpen = false
                                if (nextMode == CameraMode.VIDEO && !hasAudioPermission) {
                                    audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onSelectAspectRatio = { aspectRatio = it },
                        onCycleTimer = {
                            timerOption = when (timerOption) {
                                TimerOption.OFF -> TimerOption.SEC_3
                                TimerOption.SEC_3 -> TimerOption.SEC_10
                                TimerOption.SEC_10 -> TimerOption.OFF
                            }
                        },
                        onToggleGrid = { showGrid = !showGrid },
                        onToggleLevel = { showLevel = !showLevel },
                        onSetDrawerOpen = { isDrawerOpen = it },
                        onProSettingsChange = { updated ->
                            proSettings = updated
                            cameraController.applyProSettings(updated, bindingInfo.proCaps)
                        },
                        onSelectPreset = { selectedPreset = it },
                        onLutStrengthChange = { lutStrength = it },
                        onExposureChange = { idx ->
                            exposureIndex = idx
                            cameraController.setExposureIndex(idx)
                        },
                        onToggleFlash = {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                else -> ImageCapture.FLASH_MODE_OFF
                            }
                            cameraController.setFlashMode(flashMode)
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
                                                val prev = lastShot
                                                scope.launch {
                                                    val frame = PhotoProcessor.extractVideoFrame(context, uri)
                                                    prev?.rawFile?.delete()
                                                    prev?.gradedFile?.delete()
                                                    lastShot = GradedResult(
                                                        rawFile = null,
                                                        gradedFile = null,
                                                        preset = ColorPresetOption.ORIGINAL,
                                                        strength = 0f,
                                                        rustMs = 0L,
                                                        width = 1920,
                                                        height = 1080,
                                                        rotationDegrees = 0,
                                                        savedUri = uri,
                                                        isVideo = true,
                                                    )
                                                    lastThumbnail = frame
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
                            val previousShot = lastShot
                            val captureMode = cameraMode
                            val captureRatio = aspectRatio
                            val capturePreset = if (captureMode == CameraMode.PRO) selectedPreset else ColorPresetOption.NATURAL
                            val captureStrength = if (captureMode == CameraMode.PRO) lutStrength else 1.0f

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
                                    val savedUri = PhotoProcessor.saveToGallery(
                                        context = context,
                                        sourceFile = graded.gradedFile!!,
                                        preset = capturePreset,
                                    )
                                    val thumb = withContext(Dispatchers.IO) {
                                        PhotoProcessor.decodeSampledBitmap(
                                            file = graded.gradedFile,
                                            maxDimension = 256,
                                            applyExifRotation = false,
                                        )
                                    }
                                    previousShot?.rawFile?.delete()
                                    previousShot?.gradedFile?.delete()
                                    lastShot = graded.copy(savedUri = savedUri)
                                    lastThumbnail = thumb
                                    Log.i(
                                        TAG,
                                        "Captured: mode=${captureMode.label}, ratio=${captureRatio.shortLabel}, preset=${capturePreset.label}, rust=${graded.rustMs}ms, size=${graded.width}x${graded.height}, uri=$savedUri",
                                    )
                                } catch (t: Throwable) {
                                    rawFile.delete()
                                    errorMessage = "Capture failed: ${t.message ?: t::class.java.simpleName}"
                                    Log.e(TAG, "Capture pipeline failed", t)
                                } finally {
                                    isProcessing = false
                                }
                            }
                        },
                        onThumbnailClick = {
                            if (lastShot != null) {
                                showViewer = true
                            }
                        },
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "AetherCam"
    }
}
