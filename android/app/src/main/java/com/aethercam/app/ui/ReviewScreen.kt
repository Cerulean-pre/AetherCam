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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
    var gradedBitmap by remember(result.gradedFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var originalBitmap by remember(result.rawFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var showingOriginal by remember { mutableStateOf(false) }

    LaunchedEffect(result.gradedFile.absolutePath) {
        gradedBitmap = withContext(Dispatchers.IO) {
            PhotoProcessor.decodeSampledBitmap(
                file = result.gradedFile,
                maxDimension = 2048,
                applyExifRotation = false,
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
    val megapixels = ((result.width.toLong() * result.height.toLong()) / 1_000_000.0).roundToInt()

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
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    tint = AetherInk,
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete",
                    tint = AetherMutedInk,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(20.dp))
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
                    contentDescription = "Photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = AetherAccent,
                )
            }

            if (showingOriginal) {
                Surface(
                    color = Color.Black.copy(alpha = 0.54f),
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
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.size(16.dp))

        Text(
            text = "${megapixels}MP · ${result.rustMs}ms",
            fontSize = 11.sp,
            letterSpacing = 0.8.sp,
            color = AetherMutedInk,
        )

        Spacer(modifier = Modifier.size(22.dp))
    }
}
