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
import kotlinx.coroutines.Dispatchers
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

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    hasCameraPermission = granted
                }

                val cameraController = remember { CameraController(context) }
                var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
                var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
                var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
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
                var shutterFlashTick by remember { mutableIntStateOf(0) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                var lastShot by remember { mutableStateOf<GradedResult?>(null) }
                var lastThumbnail by remember { mutableStateOf<Bitmap?>(null) }
                var showViewer by remember { mutableStateOf(false) }

                DisposableEffect(Unit) {
                    onDispose {
                        cameraController.unbind()
                    }
                }

                LaunchedEffect(hasCameraPermission, previewViewRef, lensFacing, showViewer) {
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
                            requestedExtension = IspExtensionOption.HDR,
                            flashMode = flashMode,
                        )
                        bindingInfo = info
                        exposureIndex = info.currentExposureIndex
                        Log.i(
                            TAG,
                            "Camera bound: lens=$lensFacing, ext=${info.activeExtension.label}, supported=${info.availableExtensions.joinToString { it.label }}",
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
                                viewerShot.rawFile.delete()
                                viewerShot.gradedFile.delete()
                                lastShot = null
                                lastThumbnail = null
                                showViewer = false
                            }
                        },
                    )
                } else {
                    CameraScreen(
                        bindingInfo = bindingInfo,
                        exposureIndex = exposureIndex,
                        flashMode = flashMode,
                        isProcessing = isProcessing,
                        shutterFlashTick = shutterFlashTick,
                        thumbnailBitmap = lastThumbnail,
                        errorMessage = errorMessage,
                        onPreviewViewReady = { previewViewRef = it },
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
                            shutterFlashTick += 1
                            val previousShot = lastShot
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
                                        preset = ColorPresetOption.NATURAL,
                                        strength = 1.0f,
                                        rotationDegrees = rotation,
                                    )
                                    val savedUri = PhotoProcessor.saveToGallery(
                                        context = context,
                                        sourceFile = graded.gradedFile,
                                        preset = ColorPresetOption.NATURAL,
                                    )
                                    val thumb = withContext(Dispatchers.IO) {
                                        PhotoProcessor.decodeSampledBitmap(
                                            file = graded.gradedFile,
                                            maxDimension = 256,
                                            applyExifRotation = false,
                                        )
                                    }
                                    previousShot?.let { prev ->
                                        prev.rawFile.delete()
                                        prev.gradedFile.delete()
                                    }
                                    lastShot = graded.copy(savedUri = savedUri)
                                    lastThumbnail = thumb
                                    Log.i(
                                        TAG,
                                        "Captured & saved: rot=$rotation, rust=${graded.rustMs} ms, size=${graded.width}x${graded.height}, uri=$savedUri",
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
