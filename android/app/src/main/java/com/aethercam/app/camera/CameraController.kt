package com.aethercam.app.camera

import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

enum class IspExtensionOption(val label: String, val mode: Int) {
    STANDARD("STD", ExtensionMode.NONE),
    AUTO("AUTO", ExtensionMode.AUTO),
    HDR("HDR", ExtensionMode.HDR),
    NIGHT("NIGHT", ExtensionMode.NIGHT),
}

data class CameraBindingInfo(
    val availableExtensions: List<IspExtensionOption>,
    val activeExtension: IspExtensionOption,
    val minExposureIndex: Int,
    val maxExposureIndex: Int,
    val exposureStepEv: Float,
    val currentExposureIndex: Int,
    val maxZoomRatio: Float,
    val minZoomRatio: Float,
)

class CameraController(private val context: Context) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

    @OptIn(ExperimentalCamera2Interop::class)
    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        requestedExtension: IspExtensionOption,
        flashMode: Int,
    ): CameraBindingInfo {
        val appContext = context.applicationContext
        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        val provider = cameraProvider ?: ProcessCameraProvider.getInstance(appContext)
            .awaitWithoutCancelling(mainExecutor)
            .also { cameraProvider = it }
        val extensionsManager = try {
            ExtensionsManager.getInstanceAsync(appContext, provider)
                .awaitWithoutCancelling(mainExecutor)
        } catch (_: Throwable) {
            null
        }
        val baseSelector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        val availableExtensions = buildList {
            add(IspExtensionOption.STANDARD)
            if (extensionsManager != null) {
                for (option in listOf(
                    IspExtensionOption.AUTO,
                    IspExtensionOption.HDR,
                    IspExtensionOption.NIGHT,
                )) {
                    val supported = try {
                        extensionsManager.isExtensionAvailable(baseSelector, option.mode)
                    } catch (_: Throwable) {
                        false
                    }
                    if (supported) {
                        add(option)
                    }
                }
            }
        }

        val activeExtension = if (
            requestedExtension != IspExtensionOption.STANDARD &&
            availableExtensions.contains(requestedExtension)
        ) {
            requestedExtension
        } else {
            IspExtensionOption.STANDARD
        }

        val selector = if (extensionsManager != null && activeExtension != IspExtensionOption.STANDARD) {
            try {
                extensionsManager.getExtensionEnabledCameraSelector(baseSelector, activeExtension.mode)
            } catch (_: Throwable) {
                baseSelector
            }
        } else {
            baseSelector
        }

        val highRes4x3 = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(highRes4x3)
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        val targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
        val captureBuilder = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(highRes4x3)
            .setJpegQuality(97)
            .setFlashMode(flashMode)
            .setTargetRotation(targetRotation)

        Camera2Interop.Extender(captureBuilder).apply {
            setCaptureRequestOption(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON,
            )
            setCaptureRequestOption(
                CaptureRequest.NOISE_REDUCTION_MODE,
                CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY,
            )
            setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY,
            )
            setCaptureRequestOption(
                CaptureRequest.EDGE_MODE,
                CaptureRequest.EDGE_MODE_FAST,
            )
        }

        val capture = captureBuilder.build()

        provider.unbindAll()
        val boundCamera = try {
            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
        } catch (_: Throwable) {
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, baseSelector, preview, capture)
        }

        camera = boundCamera
        imageCapture = capture

        val exposureState = boundCamera.cameraInfo.exposureState
        val exposureRange = exposureState.exposureCompensationRange
        val zoomState = boundCamera.cameraInfo.zoomState.value

        return CameraBindingInfo(
            availableExtensions = availableExtensions,
            activeExtension = if (boundCamera.cameraInfo.cameraSelector == selector) {
                activeExtension
            } else {
                IspExtensionOption.STANDARD
            },
            minExposureIndex = exposureRange.lower,
            maxExposureIndex = exposureRange.upper,
            exposureStepEv = exposureState.exposureCompensationStep.toFloat(),
            currentExposureIndex = exposureState.exposureCompensationIndex,
            maxZoomRatio = zoomState?.maxZoomRatio ?: 1f,
            minZoomRatio = zoomState?.minZoomRatio ?: 1f,
        )
    }

    fun setFlashMode(flashMode: Int) {
        imageCapture?.flashMode = flashMode
    }

    fun setExposureIndex(index: Int) {
        val control = camera?.cameraControl ?: return
        val state = camera?.cameraInfo?.exposureState ?: return
        val clamped = index.coerceIn(state.exposureCompensationRange.lower, state.exposureCompensationRange.upper)
        control.setExposureCompensationIndex(clamped)
    }

    fun setZoomRatio(ratio: Float) {
        val control = camera?.cameraControl ?: return
        val state = camera?.cameraInfo?.zoomState?.value ?: return
        control.setZoomRatio(ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio))
    }

    fun focusAt(previewView: PreviewView, x: Float, y: Float) {
        val control = camera?.cameraControl ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        control.startFocusAndMetering(action)
    }

    suspend fun captureToFile(outputFile: File): File {
        val capture = imageCapture ?: throw IllegalStateException("Camera is not initialized")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        val executor = ContextCompat.getMainExecutor(context)

        return suspendCancellableCoroutine { cont ->
            capture.takePicture(
                outputOptions,
                executor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (cont.isActive) {
                            cont.resume(outputFile)
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) {
                            cont.resumeWithException(exception)
                        }
                    }
                },
            )
        }
    }

    fun unbind() {
        cameraProvider?.unbindAll()
        camera = null
        imageCapture = null
    }

    private suspend fun <T> ListenableFuture<T>.awaitWithoutCancelling(executor: Executor): T {
        if (isDone) {
            return try {
                get()
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        }
        return suspendCancellableCoroutine { cont ->
            addListener(
                {
                    if (!cont.isActive) return@addListener
                    try {
                        cont.resume(get())
                    } catch (e: ExecutionException) {
                        cont.resumeWithException(e.cause ?: e)
                    } catch (t: Throwable) {
                        cont.resumeWithException(t)
                    }
                },
                executor,
            )
        }
    }
}
