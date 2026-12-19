package com.aethercam.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aethercam.app.ColorPresetOption
import com.aethercam.app.camera.IspExtensionOption
import com.aethercam.app.imaging.GradedResult
import com.aethercam.app.imaging.PhotoProcessor
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ReviewScreen(
    result: GradedResult,
    activeExtension: IspExtensionOption,
    isRegrading: Boolean,
    isSaving: Boolean,
    isSaved: Boolean,
    onSelectPreset: (ColorPresetOption) -> Unit,
    onStrengthChangeFinished: (Float) -> Unit,
    onRetake: () -> Unit,
    onSave: () -> Unit,
) {
    var gradedBitmap by remember(result.gradedFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var originalBitmap by remember(result.rawFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var showingOriginal by remember { mutableStateOf(false) }
    var sliderStrength by remember(result.strength) { mutableStateOf(result.strength) }

    LaunchedEffect(result.gradedFile.absolutePath) {
        gradedBitmap = withContext(Dispatchers.IO) {
            PhotoProcessor.decodeSampledBitmap(
                file = result.gradedFile,
                maxDimension = 2048,
                applyExifRotation = result.preset == ColorPresetOption.ORIGINAL,
            )
        }
    }

    LaunchedEffect(result.rawFile.absolutePath) {
        originalBitmap = withContext(Dispatchers.IO) {
            PhotoProcessor.decodeSampledBitmap(
                file = result.rawFile,
                maxDimension = 2048,
                applyExifRotation = true,
            )
        }
    }

    val activeBitmap = if (showingOriginal) originalBitmap ?: gradedBitmap else gradedBitmap ?: originalBitmap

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
            Text(
                text = "Preview",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = AetherInk,
            )
            Surface(
                color = AetherSurface,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, AetherOutline),
            ) {
                val rustText = if (result.preset == ColorPresetOption.ORIGINAL) {
                    "ISP Direct"
                } else {
                    "Rust ${result.rustMs} ms"
                }
                Text(
                    text = "$rustText | ${result.width}x${result.height} | ${activeExtension.label}",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = AetherSecondary,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(AetherSurface)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            showingOriginal = true
                            tryAwaitRelease()
                            showingOriginal = false
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            if (activeBitmap != null) {
                Image(
                    bitmap = activeBitmap.asImageBitmap(),
                    contentDescription = "Captured photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                CircularProgressIndicator(color = AetherAccent)
            }

            Surface(
                color = Color.Black.copy(alpha = 0.56f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp),
            ) {
                val badgeText = when {
                    showingOriginal -> "ORIGINAL ISP"
                    result.preset == ColorPresetOption.ORIGINAL -> "ORIGINAL ISP"
                    else -> "${result.preset.label.uppercase()} ${(result.strength * 100f).roundToInt()}%"
                }
                Text(
                    text = badgeText,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }

            Surface(
                color = Color.Black.copy(alpha = 0.42f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            ) {
                Text(
                    text = "Tahan foto untuk bandingkan Original ISP",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    fontSize = 11.sp,
                    color = Color.White,
                )
            }

            if (isRegrading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (preset in ColorPresetOption.entries) {
                    FilterChip(
                        selected = result.preset == preset,
                        enabled = !isRegrading && !isSaving,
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

            if (result.preset != ColorPresetOption.ORIGINAL) {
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
                        value = sliderStrength,
                        onValueChange = { sliderStrength = it },
                        onValueChangeFinished = { onStrengthChangeFinished(sliderStrength) },
                        valueRange = 0f..1f,
                        enabled = !isRegrading && !isSaving,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = AetherSecondary,
                            activeTrackColor = AetherSecondary,
                            inactiveTrackColor = AetherOutline,
                        ),
                    )
                    Text(
                        text = "${(sliderStrength * 100f).roundToInt()}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = AetherInk,
                        modifier = Modifier.width(54.dp),
                        textAlign = TextAlign.End,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onRetake,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    enabled = !isSaving,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = AetherInk,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Retake", color = AetherInk)
                }

                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    enabled = !isSaving && !isRegrading && !isSaved,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSaved) AetherSecondary else AetherAccent,
                        contentColor = Color.White,
                        disabledContainerColor = if (isSaved) AetherSecondary else AetherOutline,
                        disabledContentColor = Color.White,
                    ),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.Check else Icons.Rounded.SaveAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = if (isSaved) "Tersimpan" else "Simpan")
                }
            }

            if (isSaved) {
                Text(
                    text = "Tersimpan di DCIM/AetherCam",
                    fontSize = 12.sp,
                    color = AetherSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
