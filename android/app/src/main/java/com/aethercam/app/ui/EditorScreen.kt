package com.aethercam.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aethercam.app.EditState
import com.aethercam.app.PhotoStyleOption
import kotlin.math.roundToInt

private enum class EditorTab(val label: String) {
    STYLE("Style"),
    TUNE("Tune"),
}

@Composable
fun EditorScreen(
    beforeBitmap: Bitmap?,
    afterBitmap: Bitmap?,
    edit: EditState,
    isRendering: Boolean,
    isSaving: Boolean,
    savedFlash: Boolean,
    onBack: () -> Unit,
    onEditChange: (EditState) -> Unit,
    onReset: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(EditorTab.STYLE) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = if (edit.hdMode) AccentMint else BgCard,
                    shape = RoundedCornerShape(16.dp),
                    border = if (edit.hdMode) null else BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.clickable {
                        onEditChange(edit.copy(hdMode = !edit.hdMode))
                    },
                ) {
                    Text(
                        text = "HD",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (edit.hdMode) Color.White else TextMuted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                IconButton(
                    onClick = onShare,
                    enabled = !isSaving,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (savedFlash) AccentMint else TextPrimary,
                        contentColor = Color.White,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Text(
                            text = if (savedFlash) "Saved" else "Save",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(BgStage),
            contentAlignment = Alignment.Center,
        ) {
            BeforeAfterSlider(
                beforeBitmap = beforeBitmap,
                afterBitmap = afterBitmap,
                modifier = Modifier.fillMaxSize(),
            )

            if (isRendering) {
                Surface(
                    color = BgCard.copy(alpha = 0.9f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(8.dp)
                            .size(16.dp),
                        strokeWidth = 2.dp,
                        color = AccentLavender,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            color = BgCard,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = BorderSubtle, thickness = 1.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (tab in EditorTab.entries) {
                            val active = tab == activeTab
                            Surface(
                                color = if (active) BgStage else Color.Transparent,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.clickable { activeTab = tab },
                            ) {
                                Text(
                                    text = tab.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) TextPrimary else TextMuted,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onReset,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset",
                            tint = TextMuted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                if (activeTab == EditorTab.STYLE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (style in PhotoStyleOption.entries) {
                            val active = edit.style == style
                            val dotColor = when (style) {
                                PhotoStyleOption.ORIGINAL -> TextMuted
                                PhotoStyleOption.NATURAL -> AccentMint
                                PhotoStyleOption.GLOW -> AccentAmber
                                PhotoStyleOption.RICH -> AccentCoral
                                PhotoStyleOption.COOL -> AccentSky
                            }
                            Surface(
                                color = if (active) TextPrimary else BgCanvas,
                                shape = RoundedCornerShape(14.dp),
                                border = if (active) null else BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.clickable {
                                    onEditChange(edit.copy(style = style))
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor),
                                    )
                                    Text(
                                        text = style.label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (active) Color.White else TextPrimary,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    TuneSliderRow(
                        label = "Strength",
                        value = edit.intensity,
                        valueRange = 0f..1f,
                        displayText = "${(edit.intensity * 100f).roundToInt()}%",
                        enabled = edit.style != PhotoStyleOption.ORIGINAL,
                        accent = AccentLavender,
                        onValueChange = { onEditChange(edit.copy(intensity = it)) },
                    )
                } else {
                    TuneSliderRow(
                        label = "Clarity",
                        value = edit.clarity,
                        valueRange = 0f..1f,
                        displayText = "${(edit.clarity * 100f).roundToInt()}",
                        enabled = true,
                        accent = AccentMint,
                        onValueChange = { onEditChange(edit.copy(clarity = it)) },
                    )
                    TuneSliderRow(
                        label = "Light",
                        value = edit.light,
                        valueRange = -1f..1f,
                        displayText = "${(edit.light * 100f).roundToInt()}",
                        enabled = true,
                        accent = AccentLavender,
                        onValueChange = { onEditChange(edit.copy(light = it)) },
                    )
                    TuneSliderRow(
                        label = "Warmth",
                        value = edit.warmth,
                        valueRange = -1f..1f,
                        displayText = "${(edit.warmth * 100f).roundToInt()}",
                        enabled = true,
                        accent = AccentAmber,
                        onValueChange = { onEditChange(edit.copy(warmth = it)) },
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun TuneSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayText: String,
    enabled: Boolean,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) TextPrimary else TextMuted,
            modifier = Modifier.width(62.dp),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = BorderSubtle,
            ),
        )
        Text(
            text = displayText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted,
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp),
        )
    }
}
