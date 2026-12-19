package com.aethercam.app

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.aethercam.app.imaging.PhotoIO
import com.aethercam.app.ui.AetherTheme
import com.aethercam.app.ui.EditorScreen
import com.aethercam.app.ui.HomeScreen
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val version = NativePhotoEngine.safeEngineVersion()
        Log.i(TAG, "Engine initialized: $version")

        setContent {
            AetherTheme {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()

                var recentUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
                var sourceFile by remember { mutableStateOf<File?>(null) }
                var rotationDegrees by remember { mutableIntStateOf(0) }
                var beforeFile by remember { mutableStateOf<File?>(null) }
                var afterFile by remember { mutableStateOf<File?>(null) }
                var beforeBitmap by remember { mutableStateOf<Bitmap?>(null) }
                var afterBitmap by remember { mutableStateOf<Bitmap?>(null) }
                var editState by remember { mutableStateOf(EditState()) }
                var isRendering by remember { mutableStateOf(false) }
                var isSaving by remember { mutableStateOf(false) }
                var savedFlash by remember { mutableStateOf(false) }
                var refreshRecentTick by remember { mutableIntStateOf(0) }

                fun clearEditorSession() {
                    sourceFile?.delete()
                    beforeFile?.delete()
                    afterFile?.delete()
                    sourceFile = null
                    beforeFile = null
                    afterFile = null
                    beforeBitmap = null
                    afterBitmap = null
                    editState = EditState()
                    savedFlash = false
                }

                fun openUri(uri: Uri) {
                    scope.launch {
                        clearEditorSession()
                        try {
                            val (copied, rot) = PhotoIO.copyUriToCache(context, uri, cacheDir)
                            val origPreview = PhotoIO.prepareOriginalPreview(cacheDir, copied, rot)
                            val origBmp = PhotoIO.decodeBitmap(origPreview)
                            sourceFile = copied
                            rotationDegrees = rot
                            beforeFile = origPreview
                            beforeBitmap = origBmp
                            afterBitmap = origBmp
                        } catch (t: Throwable) {
                            Log.e(TAG, "Failed to open photo", t)
                        }
                    }
                }

                val pickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                ) { uri ->
                    if (uri != null) {
                        openUri(uri)
                    }
                }

                LaunchedEffect(refreshRecentTick) {
                    recentUris = PhotoIO.queryRecentEditedPhotos(context, limit = 12)
                }

                LaunchedEffect(sourceFile, editState) {
                    val src = sourceFile ?: return@LaunchedEffect
                    isRendering = true
                    delay(70)
                    try {
                        val (rendered, ms) = PhotoIO.renderPreview(
                            cacheDir = cacheDir,
                            sourceFile = src,
                            rotationDegrees = rotationDegrees,
                            edit = editState,
                        )
                        val bmp = PhotoIO.decodeBitmap(rendered)
                        afterFile?.delete()
                        afterFile = rendered
                        afterBitmap = bmp
                        Log.i(TAG, "Preview rendered: style=${editState.style.label}, hd=${editState.hdMode}, ${ms}ms")
                    } catch (t: Throwable) {
                        Log.e(TAG, "Preview render failed", t)
                    } finally {
                        isRendering = false
                    }
                }

                if (sourceFile == null) {
                    HomeScreen(
                        recentUris = recentUris,
                        onPickPhoto = {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onSelectRecent = { uri -> openUri(uri) },
                    )
                } else {
                    EditorScreen(
                        beforeBitmap = beforeBitmap,
                        afterBitmap = afterBitmap,
                        edit = editState,
                        isRendering = isRendering,
                        isSaving = isSaving,
                        savedFlash = savedFlash,
                        onBack = { clearEditorSession() },
                        onEditChange = { next ->
                            savedFlash = false
                            editState = next
                        },
                        onReset = {
                            savedFlash = false
                            editState = EditState(
                                style = PhotoStyleOption.ORIGINAL,
                                intensity = 0f,
                                clarity = 0f,
                                light = 0f,
                                warmth = 0f,
                                hdMode = false,
                            )
                        },
                        onShare = {
                            val src = sourceFile ?: return@EditorScreen
                            scope.launch {
                                isSaving = true
                                try {
                                    val (uri, ms) = PhotoIO.exportFullRes(
                                        context = context,
                                        cacheDir = cacheDir,
                                        sourceFile = src,
                                        rotationDegrees = rotationDegrees,
                                        edit = editState,
                                    )
                                    if (uri != null) {
                                        refreshRecentTick += 1
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/jpeg"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        startActivity(Intent.createChooser(shareIntent, "Share"))
                                        Log.i(TAG, "Exported & shared in ${ms}ms: $uri")
                                    }
                                } catch (t: Throwable) {
                                    Log.e(TAG, "Share failed", t)
                                } finally {
                                    isSaving = false
                                }
                            }
                        },
                        onSave = {
                            val src = sourceFile ?: return@EditorScreen
                            scope.launch {
                                isSaving = true
                                try {
                                    val (uri, ms) = PhotoIO.exportFullRes(
                                        context = context,
                                        cacheDir = cacheDir,
                                        sourceFile = src,
                                        rotationDegrees = rotationDegrees,
                                        edit = editState,
                                    )
                                    if (uri != null) {
                                        savedFlash = true
                                        refreshRecentTick += 1
                                        Log.i(TAG, "Saved full-res in ${ms}ms: $uri")
                                        delay(1400)
                                        savedFlash = false
                                    }
                                } catch (t: Throwable) {
                                    Log.e(TAG, "Save failed", t)
                                } finally {
                                    isSaving = false
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "Aether"
    }
}
