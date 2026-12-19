package com.aethercam.app.ui

import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aethercam.app.ColorPresetOption
import com.aethercam.app.R
import com.aethercam.app.camera.AspectRatioOption
import com.aethercam.app.camera.CameraBindingInfo
import com.aethercam.app.camera.CameraMode
import com.aethercam.app.camera.ProSettings
import com.aethercam.app.camera.TimerOption
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun PermissionRequestScreen(onGrantClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = CamBlack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "AetherCam",
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CamAccentYellow,
                    contentColor = CamBlack,
                ),
                shape = RoundedCornerShape(24.dp),
            ) {
                Text(
                    text = "Allow Camera",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun CameraScreen(
    bindingInfo: CameraBindingInfo,
    mode: CameraMode,
    aspectRatio: AspectRatioOption,
    timerOption: TimerOption,
    showGrid: Boolean,
    showLevel: Boolean,
    rollDegrees: Float,
    isDrawerOpen: Boolean,
    proSettings: ProSettings,
    selectedPreset: ColorPresetOption,
    lutStrength: Float,
    exposureIndex: Int,
    flashMode: Int,
    isProcessing: Boolean,
    isRecording: Boolean,
    recordingSeconds: Long,
    countdownRemaining: Int,
    shutterFlashTick: Int,
    thumbnailBitmap: Bitmap?,
    thumbnailIsVideo: Boolean,
    errorMessage: String?,
    onPreviewViewReady: (PreviewView) -> Unit,
    onSelectMode: (CameraMode) -> Unit,
    onSelectAspectRatio: (AspectRatioOption) -> Unit,
    onCycleTimer: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onSetDrawerOpen: (Boolean) -> Unit,
    onProSettingsChange: (ProSettings) -> Unit,
    onSelectPreset: (ColorPresetOption) -> Unit,
    onLutStrengthChange: (Float) -> Unit,
    onExposureChange: (Int) -> Unit,
    onToggleFlash: () -> Unit,
    onSwitchCamera: () -> Unit,
    onTapFocus: (PreviewView, Float, Float) -> Unit,
    onZoomChange: (Float) -> Unit,
    onShutterClick: () -> Unit,
    onThumbnailClick: () -> Unit,
) {
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var isDraggingEv by remember { mutableStateOf(false) }
    var focusPing by remember { mutableStateOf(0) }
    var currentZoom by remember(mode, bindingInfo.minZoomRatio) {
        mutableFloatStateOf(if (mode == CameraMode.PORTRAIT && bindingInfo.maxZoomRatio >= 2f) 2f else 1f)
    }
    var showShutterFlash by remember { mutableStateOf(false) }

    val latestBindingInfo by rememberUpdatedState(bindingInfo)
    val latestExposureIndex by rememberUpdatedState(exposureIndex)

    val isFullEdge = aspectRatio == AspectRatioOption.FULL || mode == CameraMode.VIDEO
    val chromeColor = if (isFullEdge) CamOverlayDark else CamBlack

    LaunchedEffect(focusPing, isDraggingEv) {
        if (focusPoint != null && !isDraggingEv) {
            delay(2200)
            focusPoint = null
        }
    }

    LaunchedEffect(shutterFlashTick) {
        if (shutterFlashTick > 0) {
            showShutterFlash = true
            delay(110)
            showShutterFlash = false
        }
    }

    val evRange = (bindingInfo.maxExposureIndex - bindingInfo.minExposureIndex).coerceAtLeast(1)
    val evFraction = ((exposureIndex - bindingInfo.minExposureIndex).toFloat() / evRange.toFloat())
        .coerceIn(0f, 1f)

    val previewContent: @Composable (Modifier) -> Unit = { mod ->
        Box(modifier = mod.background(CamBlack)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop
                    var downX = 0f
                    var downY = 0f
                    var startEv = 0
                    var dragging = false

                    val previewView = PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val scaleDetector = ScaleGestureDetector(
                        ctx,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                val info = latestBindingInfo
                                val nextZoom = (currentZoom * detector.scaleFactor)
                                    .coerceIn(info.minZoomRatio, info.maxZoomRatio)
                                currentZoom = nextZoom
                                onZoomChange(nextZoom)
                                return true
                            }
                        },
                    )
                    previewView.setOnTouchListener { v, event ->
                        scaleDetector.onTouchEvent(event)
                        val info = latestBindingInfo
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                downX = event.x
                                downY = event.y
                                startEv = latestExposureIndex
                                dragging = false
                            }

                            MotionEvent.ACTION_MOVE -> {
                                if (!scaleDetector.isInProgress && info.maxExposureIndex > info.minExposureIndex) {
                                    val dy = downY - event.y
                                    val dx = abs(event.x - downX)
                                    if (!dragging && abs(dy) > touchSlop && abs(dy) > dx) {
                                        dragging = true
                                        isDraggingEv = true
                                        if (focusPoint == null) {
                                            focusPoint = Offset(downX, downY)
                                        }
                                    }
                                    if (dragging) {
                                        val span = (previewView.height * 0.42f).coerceAtLeast(180f)
                                        val range = info.maxExposureIndex - info.minExposureIndex
                                        val deltaIdx = (dy / span * range).roundToInt()
                                        val nextEv = (startEv + deltaIdx)
                                            .coerceIn(info.minExposureIndex, info.maxExposureIndex)
                                        if (nextEv != latestExposureIndex) {
                                            onExposureChange(nextEv)
                                        }
                                    }
                                }
                            }

                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                if (dragging) {
                                    isDraggingEv = false
                                    focusPing += 1
                                } else if (event.actionMasked == MotionEvent.ACTION_UP && !scaleDetector.isInProgress) {
                                    focusPoint = Offset(event.x, event.y)
                                    focusPing += 1
                                    onTapFocus(previewView, event.x, event.y)
                                    v.performClick()
                                }
                                dragging = false
                            }
                        }
                        true
                    }
                    onPreviewViewReady(previewView)
                    previewView
                },
            )

            val overlayModifier = if (isFullEdge) {
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 48.dp, bottom = 186.dp)
            } else {
                Modifier.fillMaxSize()
            }

            if (showGrid) {
                GridOverlay(modifier = overlayModifier)
            }

            if (showLevel) {
                HorizonLevelOverlay(rollDegrees = rollDegrees, modifier = overlayModifier)
            }

            val fp = focusPoint
            if (fp != null) {
                FocusExposureIndicator(
                    offset = fp,
                    evFraction = evFraction,
                    showSlider = isDraggingEv || exposureIndex != 0,
                )
            }

            if (countdownRemaining > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = countdownRemaining.toString(),
                        fontSize = 84.sp,
                        fontWeight = FontWeight.Light,
                        color = Color.White,
                    )
                }
            }

            AnimatedVisibility(
                visible = showShutterFlash,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.5f)),
                )
            }

            if (!isFullEdge && bindingInfo.maxZoomRatio >= 2f) {
                ZoomPills(
                    currentZoom = currentZoom,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    onSelectZoom = { target ->
                        currentZoom = target
                        onZoomChange(target)
                    },
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CamBlack),
    ) {
        if (isFullEdge) {
            previewContent(Modifier.fillMaxSize())
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 48.dp, bottom = 186.dp),
                contentAlignment = Alignment.Center,
            ) {
                val frameRatio = when (aspectRatio) {
                    AspectRatioOption.SQUARE -> 1f
                    AspectRatioOption.RATIO_9_16 -> 9f / 16f
                    else -> 3f / 4f
                }
                previewContent(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(frameRatio),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(chromeColor)
                .statusBarsPadding()
                .pointerInput(isDrawerOpen) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount > 14f && !isDrawerOpen) {
                            onSetDrawerOpen(true)
                        } else if (dragAmount < -14f && isDrawerOpen) {
                            onSetDrawerOpen(false)
                        }
                    }
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
                    IconButton(
                        onClick = onToggleFlash,
                        modifier = Modifier.size(38.dp),
                    ) {
                        val icon = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
                            ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                            else -> Icons.Rounded.FlashOff
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = "Flash",
                            tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) Color.White.copy(alpha = 0.72f) else CamAccentYellow,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onSetDrawerOpen(!isDrawerOpen) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isRecording) {
                        Surface(
                            color = CamRecordRed,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = formatDuration(recordingSeconds),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    } else {
                        Icon(
                            imageVector = if (isDrawerOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Options",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
                    if (!isRecording && mode != CameraMode.VIDEO && timerOption != TimerOption.OFF) {
                        Text(
                            text = timerOption.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CamAccentYellow,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(chromeColor)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isFullEdge && bindingInfo.maxZoomRatio >= 2f && !isDrawerOpen && mode != CameraMode.PRO) {
                ZoomPills(
                    currentZoom = currentZoom,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    onSelectZoom = { target ->
                        currentZoom = target
                        onZoomChange(target)
                    },
                )
            }

            if (!errorMessage.isNullOrEmpty()) {
                Text(
                    text = errorMessage,
                    fontSize = 11.sp,
                    color = CamRecordRed,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }

            if (isDrawerOpen) {
                DrawerOptionsTray(
                    flashMode = flashMode,
                    aspectRatio = aspectRatio,
                    timerOption = timerOption,
                    showGrid = showGrid,
                    showLevel = showLevel,
                    isVideoMode = mode == CameraMode.VIDEO,
                    onCycleFlash = onToggleFlash,
                    onSelectAspectRatio = onSelectAspectRatio,
                    onCycleTimer = onCycleTimer,
                    onToggleGrid = onToggleGrid,
                    onToggleLevel = onToggleLevel,
                )
            } else if (mode == CameraMode.PRO) {
                ProControlsTray(
                    proSettings = proSettings,
                    proCaps = bindingInfo.proCaps,
                    selectedPreset = selectedPreset,
                    lutStrength = lutStrength,
                    onProSettingsChange = onProSettingsChange,
                    onSelectPreset = onSelectPreset,
                    onLutStrengthChange = onLutStrengthChange,
                )
            }

            if (!isRecording) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CameraMode.entries.forEach { item ->
                        val active = item == mode
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            letterSpacing = 1.2.sp,
                            color = if (active) CamAccentYellow else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectMode(item) }
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(22.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .padding(bottom = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CamPillDark)
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                        .clickable(enabled = thumbnailBitmap != null && !isRecording) {
                            onThumbnailClick()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumbnailBitmap != null) {
                        Image(
                            bitmap = thumbnailBitmap.asImageBitmap(),
                            contentDescription = "Last capture",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        if (thumbnailIsVideo) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Video",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .background(Color.Black.copy(alpha = 0.4f), CircleShape),
                            )
                        }
                    }
                    if (isProcessing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.4f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .border(3.5.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clickable(enabled = !isProcessing && countdownRemaining == 0, onClick = onShutterClick),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        mode == CameraMode.VIDEO && isRecording -> {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CamRecordRed),
                            )
                        }

                        mode == CameraMode.VIDEO -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(CamRecordRed),
                            )
                        }

                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(if (isProcessing) Color.White.copy(alpha = 0.45f) else Color.White),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(CamPillDark.copy(alpha = 0.85f))
                        .clickable(enabled = !isRecording, onClick = onSwitchCamera),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_flip_camera),
                        contentDescription = "Flip camera",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomPills(
    currentZoom: Float,
    modifier: Modifier = Modifier,
    onSelectZoom: (Float) -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.38f))
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(1f, 2f).forEach { target ->
            val active = abs(currentZoom - target) < 0.35f
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (active) Color.White.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelectZoom(target) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (active) {
                        if (target == 1f) "1×" else "2×"
                    } else {
                        target.toInt().toString()
                    },
                    fontSize = if (active) 11.sp else 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) CamAccentYellow else Color.White,
                )
            }
        }
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}
