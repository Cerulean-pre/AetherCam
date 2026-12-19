package com.aethercam.app.ui

import androidx.camera.core.ImageCapture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aethercam.app.ColorPresetOption
import com.aethercam.app.camera.AspectRatioOption
import com.aethercam.app.camera.ProHardwareCaps
import com.aethercam.app.camera.ProSettings
import com.aethercam.app.camera.TimerOption
import com.aethercam.app.camera.WhiteBalanceOption
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun GridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val shadowColor = Color.Black.copy(alpha = 0.28f)
        val lineColor = Color.White.copy(alpha = 0.62f)
        val shadowStroke = 1.2.dp.toPx()
        val lineStroke = 0.6.dp.toPx()
        val thirdW = size.width / 3f
        val thirdH = size.height / 3f

        val lines = listOf(
            Offset(thirdW, 0f) to Offset(thirdW, size.height),
            Offset(thirdW * 2f, 0f) to Offset(thirdW * 2f, size.height),
            Offset(0f, thirdH) to Offset(size.width, thirdH),
            Offset(0f, thirdH * 2f) to Offset(size.width, thirdH * 2f),
        )
        for ((start, end) in lines) {
            drawLine(shadowColor, start, end, shadowStroke)
            drawLine(lineColor, start, end, lineStroke)
        }
    }
}

@Composable
fun HorizonLevelOverlay(
    rollDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val isLevel = abs(rollDegrees) <= 1.2f
    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val activeColor = if (isLevel) CamAccentYellow else Color.White.copy(alpha = 0.85f)
        val tickColor = if (isLevel) CamAccentYellow.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.4f)
        val outerHalf = 86.dp.toPx()
        val innerGap = 52.dp.toPx()
        val stroke = if (isLevel) 2.dp.toPx() else 1.5.dp.toPx()

        drawLine(tickColor, Offset(center.x - outerHalf, center.y), Offset(center.x - innerGap, center.y), stroke, StrokeCap.Round)
        drawLine(tickColor, Offset(center.x + innerGap, center.y), Offset(center.x + outerHalf, center.y), stroke, StrokeCap.Round)

        rotate(degrees = rollDegrees, pivot = center) {
            val barHalf = 46.dp.toPx()
            drawLine(activeColor, Offset(center.x - barHalf, center.y), Offset(center.x + barHalf, center.y), stroke, StrokeCap.Round)
        }
    }
}

@Composable
fun FocusExposureIndicator(
    offset: Offset,
    evFraction: Float,
    showSlider: Boolean,
) {
    val density = LocalDensity.current
    val boxSizePx = with(density) { 68.dp.toPx() }
    val trackHeight = 104.dp
    val sunOffsetY = ((0.5f - evFraction.coerceIn(0f, 1f)) * 78f).dp

    Row(
        modifier = Modifier.offset {
            IntOffset(
                (offset.x - boxSizePx / 2f).roundToInt(),
                (offset.y - boxSizePx / 2f).roundToInt(),
            )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .border(1.5.dp, CamAccentYellow, RoundedCornerShape(4.dp)),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .height(trackHeight)
                .width(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (showSlider) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .height(82.dp)
                        .background(CamAccentYellow.copy(alpha = 0.55f)),
                )
            }
            Icon(
                imageVector = Icons.Rounded.WbSunny,
                contentDescription = "Exposure",
                tint = CamAccentYellow,
                modifier = Modifier
                    .offset(y = sunOffsetY)
                    .size(20.dp),
            )
        }
    }
}

@Composable
fun DrawerOptionsTray(
    flashMode: Int,
    aspectRatio: AspectRatioOption,
    timerOption: TimerOption,
    showGrid: Boolean,
    showLevel: Boolean,
    isVideoMode: Boolean,
    onCycleFlash: () -> Unit,
    onSelectAspectRatio: (AspectRatioOption) -> Unit,
    onCycleTimer: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
) {
    var showRatioPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedVisibility(
            visible = showRatioPicker && !isVideoMode,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Surface(
                color = CamPillDark,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        AspectRatioOption.SQUARE,
                        AspectRatioOption.RATIO_4_3,
                        AspectRatioOption.RATIO_9_16,
                        AspectRatioOption.FULL,
                    ).forEach { opt ->
                        val active = opt == aspectRatio
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable {
                                    onSelectAspectRatio(opt)
                                    showRatioPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = opt.label,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) CamAccentYellow else Color.White,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DrawerCircleButton(
                active = flashMode != ImageCapture.FLASH_MODE_OFF,
                onClick = onCycleFlash,
            ) {
                val icon = when (flashMode) {
                    ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
                    ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                    else -> Icons.Rounded.FlashOff
                }
                Icon(
                    imageVector = icon,
                    contentDescription = "Flash",
                    tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) Color.White else CamAccentYellow,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (!isVideoMode) {
                DrawerCircleButton(
                    active = showRatioPicker || aspectRatio != AspectRatioOption.RATIO_4_3,
                    onClick = { showRatioPicker = !showRatioPicker },
                ) {
                    Text(
                        text = aspectRatio.shortLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showRatioPicker || aspectRatio != AspectRatioOption.RATIO_4_3) CamAccentYellow else Color.White,
                    )
                }
            }

            if (!isVideoMode) {
                DrawerCircleButton(
                    active = timerOption != TimerOption.OFF,
                    onClick = onCycleTimer,
                ) {
                    if (timerOption == TimerOption.OFF) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Timer",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = timerOption.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CamAccentYellow,
                        )
                    }
                }
            }

            DrawerCircleButton(
                active = showGrid,
                onClick = onToggleGrid,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridOn,
                    contentDescription = "Grid",
                    tint = if (showGrid) CamAccentYellow else Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            DrawerCircleButton(
                active = showLevel,
                onClick = onToggleLevel,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Straighten,
                    contentDescription = "Level",
                    tint = if (showLevel) CamAccentYellow else Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DrawerCircleButton(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(CamPillDark)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) CamAccentYellow else CamOutlineDark,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private enum class ProTab(val label: String) {
    ISO("ISO"),
    SHUTTER("S"),
    WB("WB"),
    FOCUS("MF"),
    LUT("LUT"),
}

@Composable
fun ProControlsTray(
    proSettings: ProSettings,
    proCaps: ProHardwareCaps,
    selectedPreset: ColorPresetOption,
    lutStrength: Float,
    onProSettingsChange: (ProSettings) -> Unit,
    onSelectPreset: (ColorPresetOption) -> Unit,
    onLutStrengthChange: (Float) -> Unit,
) {
    var activeTab by remember { mutableStateOf(ProTab.ISO) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (activeTab) {
                ProTab.ISO -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AutoChip(
                            label = "A",
                            selected = proSettings.isoAuto,
                            onClick = { onProSettingsChange(proSettings.copy(isoAuto = !proSettings.isoAuto)) },
                        )
                        Slider(
                            value = proSettings.iso.coerceIn(proCaps.minIso, proCaps.maxIso).toFloat(),
                            onValueChange = {
                                onProSettingsChange(
                                    proSettings.copy(isoAuto = false, iso = it.roundToInt()),
                                )
                            },
                            valueRange = proCaps.minIso.toFloat()..proCaps.maxIso.toFloat(),
                            modifier = Modifier.weight(1f),
                            colors = proSliderColors(),
                        )
                        Text(
                            text = if (proSettings.isoAuto) "AUTO" else "${proSettings.iso}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CamAccentYellow,
                            modifier = Modifier.width(44.dp),
                        )
                    }
                }

                ProTab.SHUTTER -> {
                    val minLog = ln(proCaps.minExposureNs.coerceAtLeast(10_000L).toDouble())
                    val maxLog = ln(proCaps.maxExposureNs.coerceAtLeast(100_000L).toDouble())
                    val curNorm = ((ln(proSettings.shutterNs.coerceIn(proCaps.minExposureNs, proCaps.maxExposureNs).toDouble()) - minLog) /
                        (maxLog - minLog).coerceAtLeast(0.01)).toFloat().coerceIn(0f, 1f)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AutoChip(
                            label = "A",
                            selected = proSettings.shutterAuto,
                            onClick = { onProSettingsChange(proSettings.copy(shutterAuto = !proSettings.shutterAuto)) },
                        )
                        Slider(
                            value = curNorm,
                            onValueChange = { norm ->
                                val ns = Math.E.pow(minLog + norm * (maxLog - minLog)).toLong()
                                    .coerceIn(proCaps.minExposureNs, proCaps.maxExposureNs)
                                onProSettingsChange(
                                    proSettings.copy(shutterAuto = false, shutterNs = ns),
                                )
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f),
                            colors = proSliderColors(),
                        )
                        Text(
                            text = if (proSettings.shutterAuto) "AUTO" else formatShutter(proSettings.shutterNs),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CamAccentYellow,
                            modifier = Modifier.width(52.dp),
                        )
                    }
                }

                ProTab.WB -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (wb in WhiteBalanceOption.entries) {
                            val active = proSettings.wb == wb
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) CamAccentYellow.copy(alpha = 0.2f) else CamPillDark)
                                    .border(
                                        1.dp,
                                        if (active) CamAccentYellow else CamOutlineDark,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .clickable { onProSettingsChange(proSettings.copy(wb = wb)) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = wb.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (active) CamAccentYellow else Color.White,
                                )
                            }
                        }
                    }
                }

                ProTab.FOCUS -> {
                    val maxD = proCaps.minFocusDistance.coerceAtLeast(1f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AutoChip(
                            label = "AF",
                            selected = proSettings.focusAuto,
                            onClick = { onProSettingsChange(proSettings.copy(focusAuto = !proSettings.focusAuto)) },
                        )
                        Slider(
                            value = proSettings.focusDistance.coerceIn(0f, maxD),
                            onValueChange = { dist ->
                                onProSettingsChange(
                                    proSettings.copy(focusAuto = false, focusDistance = dist),
                                )
                            },
                            valueRange = 0f..maxD,
                            modifier = Modifier.weight(1f),
                            colors = proSliderColors(),
                        )
                        Text(
                            text = if (proSettings.focusAuto) "AF" else String.format(Locale.US, "%.1f", proSettings.focusDistance),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CamAccentYellow,
                            modifier = Modifier.width(40.dp),
                        )
                    }
                }

                ProTab.LUT -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (preset in ColorPresetOption.entries) {
                                val active = selectedPreset == preset
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (active) CamAccentYellow.copy(alpha = 0.2f) else CamPillDark)
                                        .clickable { onSelectPreset(preset) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = preset.label,
                                        fontSize = 11.sp,
                                        color = if (active) CamAccentYellow else Color.White,
                                    )
                                }
                            }
                            if (selectedPreset != ColorPresetOption.ORIGINAL) {
                                Slider(
                                    value = lutStrength,
                                    onValueChange = onLutStrengthChange,
                                    valueRange = 0f..1f,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(24.dp),
                                    colors = proSliderColors(),
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for (tab in ProTab.entries) {
                val active = tab == activeTab
                Text(
                    text = tab.label,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) CamAccentYellow else CamTextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { activeTab = tab }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AutoChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (selected) CamAccentYellow else CamPillDark)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) CamBlack else Color.White,
        )
    }
}

@Composable
private fun proSliderColors() = SliderDefaults.colors(
    thumbColor = CamAccentYellow,
    activeTrackColor = CamAccentYellow,
    inactiveTrackColor = Color.White.copy(alpha = 0.28f),
)

private fun formatShutter(ns: Long): String {
    val sec = ns / 1_000_000_000.0
    return if (sec >= 0.5) {
        String.format(Locale.US, "%.1fs", sec)
    } else {
        "1/${(1.0 / sec).roundToInt()}"
    }
}
