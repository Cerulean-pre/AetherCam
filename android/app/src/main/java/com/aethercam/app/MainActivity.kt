package com.aethercam.app

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aethercam.app.camera.CameraBindingInfo
import com.aethercam.app.camera.CameraController
import com.aethercam.app.camera.IspExtensionOption
import com.aethercam.app.imaging.GradedResult
import com.aethercam.app.imaging.PhotoProcessor
import com.aethercam.app.ui.AetherCamTheme
import com.aethercam.app.ui.CameraScreen
import com.aethercam.app.ui.PermissionRequestScreen
import com.aethercam.app.ui.ReviewScreen
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    hasCameraPermission = granted
                }

                val cameraController = remember { CameraController(context) }
                var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
                var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
                var requestedExtension by remember { mutableStateOf(IspExtensionOption.HDR) }
                var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
                var selectedPreset by remember { mutableStateOf(ColorPresetOption.NATURAL) }
                var strength by remember { mutableStateOf(0.85f) }
                var exposureIndex by remember { mutableIntStateOf(0) }
                var bindingInfo by remember {
                    mutableStateOf(
                        CameraBindingInfo(
                            availableExtensions = listOf(IspExtensionOption.STANDARD),
                            activeExtension = IspExtensionOption.STANDARD,
                            minExposureIndex = 0,
                            maxExposureIndex = 0,
                            exposureStepEv = 0f,
                            currentExposureIndex = 0,
                            maxZoomRatio = 1f,
                            minZoomRatio = 1f,
                        ),
                    )
                }

                var isProcessing by remember { mutableStateOf(false) }
                var isRegrading by remember { mutableStateOf(false) }
                var isSaving by remember { mutableStateOf(false) }
                var isSaved by remember { mutableStateOf(false) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                var reviewResult by remember { mutableStateOf<GradedResult?>(null) }

                DisposableEffect(Unit) {
                    onDispose {
                        cameraController.unbind()
                    }
                }

                LaunchedEffect(hasCameraPermission, previewViewRef, lensFacing, requestedExtension, reviewResult) {
                    val previewView = previewViewRef ?: return@LaunchedEffect
                    if (!hasCameraPermission || reviewResult != null) {
                        return@LaunchedEffect
                    }
                    try {
                        errorMessage = null
                        val info = cameraController.bindCamera(
                            lifecycleOwner = lifecycleOwner,
                            previewView = previewView,
                            lensFacing = lensFacing,
                            requestedExtension = requestedExtension,
                            flashMode = flashMode,
                        )
                        bindingInfo = info
                        exposureIndex = info.currentExposureIndex
                        Log.i(
                            TAG,
                            "Camera bound: ext=${info.activeExtension.label}, supported=${info.availableExtensions.joinToString { it.label }}",
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        errorMessage = "Gagal buka kamera: ${t.message ?: t::class.java.simpleName}"
                        Log.e(TAG, "Camera bind failed", t)
                    }
                }

                if (!hasCameraPermission) {
                    PermissionRequestScreen(
                        onGrantClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    )
                    return@AetherCamTheme
                }

                val currentReview = reviewResult
                if (currentReview != null) {
                    ReviewScreen(
                        result = currentReview,
                        activeExtension = bindingInfo.activeExtension,
                        isRegrading = isRegrading,
                        isSaving = isSaving,
                        isSaved = isSaved,
                        onSelectPreset = { nextPreset ->
                            if (nextPreset == currentReview.preset) return@ReviewScreen
                            selectedPreset = nextPreset
                            isSaved = false
                            scope.launch {
                                isRegrading = true
                                try {
                                    val updated = PhotoProcessor.gradeCapture(
                                        cacheDir = cacheDir,
                                        rawFile = currentReview.rawFile,
                                        preset = nextPreset,
                                        strength = strength,
                                        rotationDegrees = currentReview.rotationDegrees,
                                    )
                                    if (currentReview.gradedFile != currentReview.rawFile &&
                                        currentReview.gradedFile != updated.gradedFile
                                    ) {
                                        currentReview.gradedFile.delete()
                                    }
                                    reviewResult = updated
                                    Log.i(TAG, "Re-graded preset=${nextPreset.label} in ${updated.rustMs} ms")
                                } catch (t: Throwable) {
                                    Log.e(TAG, "Re-grade failed", t)
                                } finally {
                                    isRegrading = false
                                }
                            }
                        },
                        onStrengthChangeFinished = { nextStrength ->
                            strength = nextStrength
                            isSaved = false
                            scope.launch {
                                isRegrading = true
                                try {
                                    val updated = PhotoProcessor.gradeCapture(
                                        cacheDir = cacheDir,
                                        rawFile = currentReview.rawFile,
                                        preset = currentReview.preset,
                                        strength = nextStrength,
                                        rotationDegrees = currentReview.rotationDegrees,
                                    )
                                    if (currentReview.gradedFile != currentReview.rawFile &&
                                        currentReview.gradedFile != updated.gradedFile
                                    ) {
                                        currentReview.gradedFile.delete()
                                    }
                                    reviewResult = updated
                                } catch (t: Throwable) {
                                    Log.e(TAG, "Strength update failed", t)
                                } finally {
                                    isRegrading = false
                                }
                            }
                        },
                        onRetake = {
                            currentReview.rawFile.delete()
                            currentReview.gradedFile.delete()
                            reviewResult = null
                            isSaved = false
                        },
                        onSave = {
                            scope.launch {
                                isSaving = true
                                val uri = PhotoProcessor.saveToGallery(
                                    context = context,
                                    sourceFile = currentReview.gradedFile,
                                    preset = currentReview.preset,
                                )
                                isSaving = false
                                if (uri != null) {
                                    isSaved = true
                                    Log.i(TAG, "Saved to gallery: $uri")
                                }
                            }
                        },
                    )
                } else {
                    CameraScreen(
                        engineVersion = engineVersion,
                        bindingInfo = bindingInfo,
                        selectedExtension = bindingInfo.activeExtension,
                        selectedPreset = selectedPreset,
                        strength = strength,
                        exposureIndex = exposureIndex,
                        flashMode = flashMode,
                        isProcessing = isProcessing,
                        errorMessage = errorMessage,
                        onPreviewViewReady = { previewViewRef = it },
                        onSelectExtension = { requestedExtension = it },
                        onSelectPreset = { selectedPreset = it },
                        onStrengthChange = { strength = it },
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
                            if (isProcessing) return@CameraScreen
                            scope.launch {
                                isProcessing = true
                                errorMessage = null
                                val rawFile = File(cacheDir, "raw_${System.currentTimeMillis()}.jpg")
                                try {
                                    cameraController.captureToFile(rawFile)
                                    val rotation = PhotoProcessor.readRotationDegrees(rawFile)
                                    val graded = PhotoProcessor.gradeCapture(
                                        cacheDir = cacheDir,
                                        rawFile = rawFile,
                                        preset = selectedPreset,
                                        strength = strength,
                                        rotationDegrees = rotation,
                                    )
                                    isSaved = false
                                    reviewResult = graded
                                    Log.i(
                                        TAG,
                                        "Captured & graded: preset=${selectedPreset.label}, rot=$rotation, rust=${graded.rustMs} ms, size=${graded.width}x${graded.height}",
                                    )
                                } catch (t: Throwable) {
                                    rawFile.delete()
                                    errorMessage = "Capture gagal: ${t.message ?: t::class.java.simpleName}"
                                    Log.e(TAG, "Capture pipeline failed", t)
                                } finally {
                                    isProcessing = false
                                }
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
