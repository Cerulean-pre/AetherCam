package com.aethercam.app.ui

import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aethercam.app.camera.CameraBindingInfo
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun PermissionRequestScreen(onGrantClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = AetherBackground,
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
                color = AetherInk,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AetherInk,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(24.dp),
            ) {
                Text(
                    text = "Allow Camera",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun CameraScreen(
    bindingInfo: CameraBindingInfo,
    exposureIndex: Int,
    flashMode: Int,
    isProcessing: Boolean,
    shutterFlashTick: Int,
    thumbnailBitmap: Bitmap?,
    errorMessage: String?,
    onPreviewViewReady: (PreviewView) -> Unit,
    onExposureChange: (Int) -> Unit,
    onToggleFlash: () -> Unit,
    onSwitchCamera: () -> Unit,
    onTapFocus: (PreviewView, Float, Float) -> Unit,
    onZoomChange: (Float) -> Unit,
    onShutterClick: () -> Unit,
    onThumbnailClick: () -> Unit,
) {
    var focusRingOffset by remember { mutableStateOf<Offset?>(null) }
    var currentZoom by remember(bindingInfo.minZoomRatio) { mutableFloatStateOf(1f) }
    var showExposureSlider by remember { mutableStateOf(false) }
    var showShutterFlash by remember { mutableStateOf(false) }
    val latestBindingInfo by rememberUpdatedState(bindingInfo)
    val density = LocalDensity.current

    LaunchedEffect(focusRingOffset) {
        if (focusRingOffset != null) {
            delay(1000)
            focusRingOffset = null
        }
    }

    LaunchedEffect(shutterFlashTick) {
        if (shutterFlashTick > 0) {
            showShutterFlash = true
            delay(120)
            showShutterFlash = false
        }
    }

    val evValue = exposureIndex * bindingInfo.exposureStepEv
    val hasExposureSupport = bindingInfo.maxExposureIndex > bindingInfo.minExposureIndex

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AetherBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onToggleFlash,
                modifier = Modifier.size(44.dp),
            ) {
                val icon = when (flashMode) {
                    ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
                    ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                    else -> Icons.Rounded.FlashOff
                }
                Icon(
                    imageVector = icon,
                    contentDescription = "Flash",
                    tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) AetherMutedInk else AetherAccent,
                    modifier = Modifier.size(22.dp),
                )
            }

            if (hasExposureSupport) {
                Surface(
                    color = if (showExposureSlider || exposureIndex != 0) AetherSurface else Color.Transparent,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.clickable { showExposureSlider = !showExposureSlider },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Exposure,
                            contentDescription = "Exposure",
                            tint = if (exposureIndex != 0 || showExposureSlider) AetherAccent else AetherMutedInk,
                            modifier = Modifier.size(20.dp),
                        )
                        if (exposureIndex != 0) {
                            Text(
                                text = String.format(Locale.US, "%+.1f", evValue),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AetherAccent,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1A1D21)),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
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
                        if (event.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress) {
                            focusRingOffset = Offset(event.x, event.y)
                            onTapFocus(previewView, event.x, event.y)
                            v.performClick()
                        }
                        true
                    }
                    onPreviewViewReady(previewView)
                    previewView
                },
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = focusRingOffset != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val offset = focusRingOffset ?: Offset.Zero
                val ringPx = with(density) { 64.dp.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (offset.x - ringPx / 2f).roundToInt(),
                                (offset.y - ringPx / 2f).roundToInt(),
                            )
                        }
                        .size(64.dp)
                        .border(1.5.dp, Color(0xFFFFD166), RoundedCornerShape(8.dp)),
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showExposureSlider && hasExposureSupport,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 24.dp, end = 24.dp),
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Slider(
                        value = exposureIndex.toFloat(),
                        onValueChange = { onExposureChange(it.roundToInt()) },
                        valueRange = bindingInfo.minExposureIndex.toFloat()..bindingInfo.maxExposureIndex.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFFFFD166),
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                    )
                }
            }

            if (bindingInfo.maxZoomRatio >= 2f) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.36f))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(1f, 2f).forEach { target ->
                        val active = kotlin.math.abs(currentZoom - target) < 0.35f
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable {
                                    currentZoom = target
                                    onZoomChange(target)
                                },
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
                                color = if (active) Color(0xFFFFD166) else Color.White,
                            )
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showShutterFlash,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.55f)),
                )
            }
        }

        if (!errorMessage.isNullOrEmpty()) {
            Text(
                text = errorMessage,
                fontSize = 11.sp,
                color = Color(0xFFB43F2F),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        Text(
            text = "PHOTO",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.sp,
            color = AetherAccent,
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AetherSurface)
                    .border(BorderStroke(1.dp, AetherOutline), RoundedCornerShape(14.dp))
                    .clickable(enabled = thumbnailBitmap != null || !isProcessing) {
                        if (thumbnailBitmap != null) {
                            onThumbnailClick()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnailBitmap != null) {
                    Image(
                        bitmap = thumbnailBitmap.asImageBitmap(),
                        contentDescription = "Last photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                if (isProcessing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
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
                    .border(3.dp, AetherInk, CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(if (isProcessing) AetherOutline else AetherInk)
                    .clickable(enabled = !isProcessing, onClick = onShutterClick),
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(AetherSurface)
                    .clickable(onClick = onSwitchCamera),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cameraswitch,
                    contentDescription = "Switch camera",
                    tint = AetherInk,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(34.dp))
    }
}
