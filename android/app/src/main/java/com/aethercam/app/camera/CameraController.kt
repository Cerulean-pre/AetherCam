package com.aethercam.app.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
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
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

enum class CameraMode(val label: String) {
    VIDEO("VIDEO"),
    PHOTO("PHOTO"),
    PORTRAIT("PORTRAIT"),
    PRO("PRO"),
}

enum class AspectRatioOption(val id: Int, val label: String, val shortLabel: String) {
    RATIO_4_3(0, "4:3", "4:3"),
    SQUARE(1, "Square", "1:1"),
    RATIO_16_9(2, "16:9", "16:9"),
    FULL(3, "Full", "Full"),
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3s"),
    SEC_10(10, "10s"),
}

enum class WhiteBalanceOption(val label: String, val awbMode: Int) {
    AUTO("Auto", CaptureRequest.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("Day", CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("Cloud", CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    TUNGSTEN("Tung", CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("Fluo", CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT),
    SHADE("Shade", CaptureRequest.CONTROL_AWB_MODE_SHADE),
}

data class ProSettings(
    val isoAuto: Boolean = true,
    val iso: Int = 100,
    val shutterAuto: Boolean = true,
    val shutterNs: Long = 8_000_000L,
    val wb: WhiteBalanceOption = WhiteBalanceOption.AUTO,
    val focusAuto: Boolean = true,
    val focusDistance: Float = 0f,
)

data class ProHardwareCaps(
    val supportsManualSensor: Boolean = false,
    val minIso: Int = 50,
    val maxIso: Int = 800,
    val minExposureNs: Long = 100_000L,
    val maxExposureNs: Long = 250_000_000L,
    val minFocusDistance: Float = 0f,
)

data class CameraBindingInfo(
    val minExposureIndex: Int = 0,
    val maxExposureIndex: Int = 0,
    val exposureStepEv: Float = 0.33f,
    val currentExposureIndex: Int = 0,
    val maxZoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val proCaps: ProHardwareCaps = ProHardwareCaps(),
)

class CameraController(private val context: Context) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    @OptIn(ExperimentalCamera2Interop::class)
    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        mode: CameraMode,
        flashMode: Int,
    ): CameraBindingInfo {
        val appContext = context.applicationContext
        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        val provider = cameraProvider ?: ProcessCameraProvider.getInstance(appContext)
            .awaitWithoutCancelling(mainExecutor)
            .also { cameraProvider = it }

        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        val highRes4x3 = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()

        val highRes16x9 = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(if (mode == CameraMode.VIDEO) highRes16x9 else highRes4x3)
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        provider.unbindAll()

        val boundCamera = if (mode == CameraMode.VIDEO) {
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(Quality.FHD))
                .build()
            val vCapture = VideoCapture.withOutput(recorder)
            imageCapture = null
            videoCapture = vCapture
            provider.bindToLifecycle(lifecycleOwner, selector, preview, vCapture)
        } else {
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

            val iCapture = captureBuilder.build()
            videoCapture = null
            imageCapture = iCapture
            provider.bindToLifecycle(lifecycleOwner, selector, preview, iCapture)
        }

        camera = boundCamera

        val exposureState = boundCamera.cameraInfo.exposureState
        val exposureRange = exposureState.exposureCompensationRange
        val zoomState = boundCamera.cameraInfo.zoomState.value
        val proCaps = readProCaps(boundCamera)

        return CameraBindingInfo(
            minExposureIndex = exposureRange.lower,
            maxExposureIndex = exposureRange.upper,
            exposureStepEv = exposureState.exposureCompensationStep.toFloat(),
            currentExposureIndex = exposureState.exposureCompensationIndex,
            maxZoomRatio = zoomState?.maxZoomRatio ?: 1f,
            minZoomRatio = zoomState?.minZoomRatio ?: 1f,
            proCaps = proCaps,
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun readProCaps(boundCamera: Camera): ProHardwareCaps {
        return try {
            val info = Camera2CameraInfo.from(boundCamera.cameraInfo)
            val caps = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            val supportsManual = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
            val isoRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val expRange = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val minFocus = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f

            ProHardwareCaps(
                supportsManualSensor = supportsManual,
                minIso = isoRange?.lower ?: 50,
                maxIso = isoRange?.upper ?: 800,
                minExposureNs = expRange?.lower ?: 100_000L,
                maxExposureNs = (expRange?.upper ?: 250_000_000L).coerceAtMost(1_000_000_000L),
                minFocusDistance = minFocus,
            )
        } catch (_: Throwable) {
            ProHardwareCaps()
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyProSettings(pro: ProSettings, caps: ProHardwareCaps) {
        val cam = camera ?: return
        try {
            val c2 = Camera2CameraControl.from(cam.cameraControl)
            val builder = CaptureRequestOptions.Builder()

            if (caps.supportsManualSensor && (!pro.isoAuto || !pro.shutterAuto)) {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                val iso = pro.iso.coerceIn(caps.minIso, caps.maxIso)
                val expNs = pro.shutterNs.coerceIn(caps.minExposureNs, caps.maxExposureNs)
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, expNs)
            } else {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }

            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, pro.wb.awbMode)

            if (caps.minFocusDistance > 0f && !pro.focusAuto) {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                val clamped = pro.focusDistance.coerceIn(0f, caps.minFocusDistance)
                builder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, clamped)
            } else {
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                )
            }

            c2.setCaptureRequestOptions(builder.build())
        } catch (_: Throwable) {
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun resetAutoControls() {
        val cam = camera ?: return
        try {
            val c2 = Camera2CameraControl.from(cam.cameraControl)
            c2.clearCaptureRequestOptions()
        } catch (_: Throwable) {
        }
    }

    fun setFlashMode(flashMode: Int) {
        imageCapture?.flashMode = flashMode
        if (videoCapture != null) {
            camera?.cameraControl?.enableTorch(flashMode == ImageCapture.FLASH_MODE_ON)
        }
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
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        control.startFocusAndMetering(action)
    }

    suspend fun captureToFile(outputFile: File): File {
        val capture = imageCapture ?: throw IllegalStateException("Camera is not ready for photo capture")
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

    @SuppressLint("MissingPermission")
    fun startRecording(
        withAudio: Boolean,
        onDurationSec: (Long) -> Unit,
        onFinalized: (Uri?, String?) -> Unit,
    ) {
        val vCapture = videoCapture ?: run {
            onFinalized(null, "Video capture unavailable")
            return
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "AetherCam_$stamp.mp4"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/AetherCam")
            }
        }

        val mediaOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        )
            .setContentValues(values)
            .build()

        var pending = vCapture.output.prepareRecording(context, mediaOptions)
        if (withAudio) {
            pending = pending.withAudioEnabled()
        }

        val executor = ContextCompat.getMainExecutor(context)
        activeRecording = pending.start(executor) { event ->
            when (event) {
                is VideoRecordEvent.Status -> {
                    val secs = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                    onDurationSec(secs)
                }

                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onFinalized(null, event.cause?.message ?: "Video error ${event.error}")
                    } else {
                        onFinalized(event.outputResults.outputUri, null)
                    }
                }
            }
        }
    }

    fun stopRecording() {
        activeRecording?.stop()
        activeRecording = null
    }

    fun unbind() {
        activeRecording?.stop()
        activeRecording = null
        cameraProvider?.unbindAll()
        camera = null
        imageCapture = null
        videoCapture = null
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
