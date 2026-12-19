package com.aethercam.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aethercam.app.imaging.GradedResult
import com.aethercam.app.imaging.PhotoProcessor
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ReviewScreen(
    result: GradedResult,
    onBack: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var gradedBitmap by remember(result.gradedFile?.absolutePath, result.savedUri) { mutableStateOf<Bitmap?>(null) }
    var originalBitmap by remember(result.rawFile?.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var showingOriginal by remember { mutableStateOf(false) }

    LaunchedEffect(result.gradedFile?.absolutePath, result.savedUri, result.isVideo) {
        gradedBitmap = if (result.isVideo) {
            result.savedUri?.let { PhotoProcessor.extractVideoFrame(context, it) }
        } else {
            withContext(Dispatchers.IO) {
                result.gradedFile?.let {
                    PhotoProcessor.decodeSampledBitmap(
                        file = it,
                        maxDimension = 2048,
                        applyExifRotation = false,
                    )
                }
            }
        }
    }

    LaunchedEffect(result.rawFile?.absolutePath, result.isVideo) {
        if (!result.isVideo) {
            originalBitmap = withContext(Dispatchers.IO) {
                result.rawFile?.let {
                    PhotoProcessor.decodeSampledBitmap(
                        file = it,
                        maxDimension = 2048,
                        applyExifRotation = true,
                    )
                }
            }
        }
    }

    val activeBitmap = if (showingOriginal && !result.isVideo) {
        originalBitmap ?: gradedBitmap
    } else {
        gradedBitmap ?: originalBitmap
    }
    val megapixels = ((result.width.toLong() * result.height.toLong()) / 1_000_000.0).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CamBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete",
                    tint = CamTextMuted,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CamBlack)
                .pointerInput(result.isVideo) {
                    if (!result.isVideo) {
                        detectTapGestures(
                            onPress = {
                                showingOriginal = true
                                tryAwaitRelease()
                                showingOriginal = false
                            },
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (activeBitmap != null) {
                Image(
                    bitmap = activeBitmap.asImageBitmap(),
                    contentDescription = "Media",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = CamAccentYellow,
                )
            }

            if (result.isVideo && activeBitmap != null) {
                Icon(
                    imageVector = Icons.Rounded.PlayCircleOutline,
                    contentDescription = "Video",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(64.dp),
                )
            }

            if (showingOriginal && !result.isVideo) {
                Surface(
                    color = Color.Black.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp),
                ) {
                    Text(
                        text = "ORIGINAL",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.4.sp,
                        color = CamAccentYellow,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.size(14.dp))

        Text(
            text = if (result.isVideo) "VIDEO" else "${megapixels}MP · ${result.rustMs}ms",
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            color = CamTextMuted,
        )

        Spacer(modifier = Modifier.size(20.dp))
    }
}
