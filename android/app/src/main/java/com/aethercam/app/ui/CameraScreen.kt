package com.aethercam.app.ui

import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aethercam.app.ColorPresetOption
import com.aethercam.app.camera.CameraBindingInfo
import com.aethercam.app.camera.IspExtensionOption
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
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "AetherCam",
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = AetherInk,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Izinkan akses kamera untuk mengambil foto lewat ISP perangkat dan memproses warna secara lokal di Rust.",
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = AetherMutedInk,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AetherAccent,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "Izinkan Kamera",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun CameraScreen(
    engineVersion: String,
    bindingInfo: CameraBindingInfo,
    selectedExtension: IspExtensionOption,
    selectedPreset: ColorPresetOption,
    strength: Float,
    exposureIndex: Int,
    flashMode: Int,
    isProcessing: Boolean,
    errorMessage: String?,
    onPreviewViewReady: (PreviewView) -> Unit,
    onSelectExtension: (IspExtensionOption) -> Unit,
    onSelectPreset: (ColorPresetOption) -> Unit,
    onStrengthChange: (Float) -> Unit,
    onExposureChange: (Int) -> Unit,
    onToggleFlash: () -> Unit,
    onSwitchCamera: () -> Unit,
    onTapFocus: (PreviewView, Float, Float) -> Unit,
    onZoomChange: (Float) -> Unit,
    onShutterClick: () -> Unit,
) {
    var focusRingOffset by remember { mutableStateOf<Offset?>(null) }
    var currentZoom by remember(bindingInfo.minZoomRatio) { mutableFloatStateOf(1f) }
    val latestBindingInfo by rememberUpdatedState(bindingInfo)
    val density = LocalDensity.current

    LaunchedEffect(focusRingOffset) {
        if (focusRingOffset != null) {
            delay(1100)
            focusRingOffset = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AetherBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                color = AetherSurface,
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, AetherOutline),
            ) {
                Text(
                    text = engineVersion,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = AetherSecondary,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleFlash) {
                    val icon = when (flashMode) {
                        ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
                        ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                        else -> Icons.Rounded.FlashOff
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = "Flash",
                        tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) AetherMutedInk else AetherAccent,
                    )
                }
                IconButton(onClick = onSwitchCamera) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Switch camera",
                        tint = AetherInk,
                    )
                }
            }
        }

        if (bindingInfo.availableExtensions.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (ext in bindingInfo.availableExtensions) {
                    val active = ext == selectedExtension
                    Surface(
                        color = if (active) AetherSecondary else AetherSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.clickable { onSelectExtension(ext) },
                    ) {
                        Text(
                            text = ext.label,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color.White else AetherInk,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(22.dp))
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
                val ringPx = with(density) { 58.dp.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (offset.x - ringPx / 2f).roundToInt(),
                                (offset.y - ringPx / 2f).roundToInt(),
                            )
                        }
                        .size(58.dp)
                        .border(2.dp, AetherAccent, CircleShape),
                )
            }

            if (currentZoom > 1.05f) {
                Surface(
                    color = Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx", currentZoom),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }

            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.38f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        color = AetherSurfaceElevated,
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = AetherAccent,
                            )
                            Text(
                                text = "Grading in Rust...",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = AetherInk,
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            if (!errorMessage.isNullOrEmpty()) {
                Text(
                    text = errorMessage,
                    fontSize = 12.sp,
                    color = Color(0xFFB43F2F),
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }

            if (bindingInfo.maxExposureIndex > bindingInfo.minExposureIndex) {
                val evValue = exposureIndex * bindingInfo.exposureStepEv
                val evText = String.format(Locale.US, "%+.1f EV", evValue)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "EV",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AetherMutedInk,
                        modifier = Modifier.width(42.dp),
                    )
                    Slider(
                        value = exposureIndex.toFloat(),
                        onValueChange = { onExposureChange(it.roundToInt()) },
                        valueRange = bindingInfo.minExposureIndex.toFloat()..bindingInfo.maxExposureIndex.toFloat(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = AetherAccent,
                            activeTrackColor = AetherAccent,
                            inactiveTrackColor = AetherOutline,
                        ),
                    )
                    Text(
                        text = evText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = AetherInk,
                        modifier = Modifier.width(54.dp),
                        textAlign = TextAlign.End,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (preset in ColorPresetOption.entries) {
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { onSelectPreset(preset) },
                        label = {
                            Text(
                                text = preset.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AetherInk,
                            selectedLabelColor = Color.White,
                            containerColor = AetherSurface,
                            labelColor = AetherInk,
                        ),
                        border = null,
                    )
                }
            }

            if (selectedPreset != ColorPresetOption.ORIGINAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "LUT",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AetherMutedInk,
                        modifier = Modifier.width(42.dp),
                    )
                    Slider(
                        value = strength,
                        onValueChange = onStrengthChange,
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = AetherSecondary,
                            activeTrackColor = AetherSecondary,
                            inactiveTrackColor = AetherOutline,
                        ),
                    )
                    Text(
                        text = "${(strength * 100f).roundToInt()}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = AetherInk,
                        modifier = Modifier.width(54.dp),
                        textAlign = TextAlign.End,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .border(3.dp, AetherInk, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (isProcessing) AetherOutline else AetherAccent)
                        .clickable(enabled = !isProcessing, onClick = onShutterClick),
                )
            }
        }
    }
}
