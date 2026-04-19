package com.fieldexplorer.ui.components

import android.content.Context
import android.view.OrientationEventListener
import android.view.Surface as AndroidSurface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

internal enum class CameraFrameOrientation {
    PORTRAIT,
    LANDSCAPE,
}

data class CameraPreviewItem(
    val id: String,
    val file: File,
    val contentDescription: String,
)

@Composable
fun FieldExplorerCameraCapture(
    previewCoordinates: Pair<Double, Double>?,
    createOutputFile: () -> File,
    previewItems: List<CameraPreviewItem> = emptyList(),
    onOpenGallery: () -> Unit = {},
    onDismiss: () -> Unit,
    onCaptureSaved: (File, Instant, Int) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    val targetRotation = rememberCameraTargetRotation()
    val frameOrientation = targetRotation.toCameraFrameOrientation()
    val resolutionSelector = rememberFieldExplorerResolutionSelector()
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
        }
    }

    LaunchedEffect(lifecycleOwner, lensFacing, previewView, targetRotation) {
        val activePreviewView = previewView ?: return@LaunchedEffect
        runCatching {
            val provider = context.awaitCameraProvider()
            val preview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .setTargetRotation(targetRotation)
                .build()
                .also { it.setSurfaceProvider(activePreviewView.surfaceProvider) }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setResolutionSelector(resolutionSelector)
                .setTargetRotation(targetRotation)
                .build()

            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                preview,
                capture,
            )
            imageCapture = capture
        }.onFailure {
            imageCapture = null
            if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                lensFacing = CameraSelector.LENS_FACING_BACK
                onError("Kamera depan tidak tersedia pada perangkat ini.")
            } else {
                onError("Kamera internal tidak dapat dibuka.")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            CameraPreviewStage(
                frameOrientation = frameOrientation,
                onPreviewViewReady = { previewView = it },
                modifier = Modifier.fillMaxSize(),
                overlayContent = {
                    CameraLocationOverlay(
                        frameOrientation = frameOrientation,
                        statusText = if (previewCoordinates != null) "GPS ready" else "GPS waiting",
                        coordinates = previewCoordinates,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                    )
                },
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .zIndex(2f),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Tutup kamera",
                    tint = Color.White,
                )
            }

            CameraControlsOverlay(
                frameOrientation = frameOrientation,
                leading = {
                    CameraGalleryButton(
                        latestPreview = previewItems.firstOrNull(),
                        onClick = onOpenGallery,
                        modifier = Modifier.size(72.dp),
                    )
                },
                shutter = {
                    IconButton(
                        onClick = {
                            val capture = imageCapture ?: return@IconButton
                            if (isCapturing) return@IconButton
                            val outputFile = createOutputFile()
                            val capturedAt = Instant.now()
                            val captureRotationDegrees = capture.targetRotation.toCaptureRotationDegrees()
                            val metadata = ImageCapture.Metadata().apply {
                                isReversedHorizontal = lensFacing == CameraSelector.LENS_FACING_FRONT
                            }
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile)
                                .setMetadata(metadata)
                                .build()
                            isCapturing = true
                            capture.takePicture(
                                outputOptions,
                                executor,
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        isCapturing = false
                                        onCaptureSaved(outputFile, capturedAt, captureRotationDegrees)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isCapturing = false
                                        if (outputFile.exists()) {
                                            outputFile.delete()
                                        }
                                        onError("Pengambilan foto gagal. Coba lagi.")
                                    }
                                },
                            )
                        },
                        enabled = imageCapture != null && !isCapturing,
                        modifier = Modifier.size(92.dp),
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = CircleShape,
                            color = Color.White,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.RadioButtonChecked,
                                    contentDescription = "Ambil foto",
                                    tint = Color(0xFF1F1F1F),
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }
                    }
                },
                trailing = {
                    IconButton(
                        onClick = { lensFacing = toggleLensFacing(lensFacing) },
                        enabled = !isCapturing,
                        modifier = Modifier.size(72.dp),
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.15f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Ganti kamera",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }
                },
            )

            if (isCapturing) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
internal fun CameraPreviewFrame(
    onPreviewViewReady: (PreviewView) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { context ->
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    onPreviewViewReady(this)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = {
                it.scaleType = PreviewView.ScaleType.FILL_CENTER
                onPreviewViewReady(it)
            },
        )
    }
}

@Composable
internal fun CameraStage(
    onPreviewViewReady: (PreviewView) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        CameraPreviewFrame(
            onPreviewViewReady = onPreviewViewReady,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun CameraPreviewStage(
    frameOrientation: CameraFrameOrientation,
    onPreviewViewReady: (PreviewView) -> Unit,
    modifier: Modifier = Modifier,
    showGridOverlay: Boolean = false,
    overlayContent: @Composable BoxScope.() -> Unit = {},
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val isLandscape = frameOrientation == CameraFrameOrientation.LANDSCAPE
        val targetAspectRatio = if (isLandscape) 4f / 3f else 3f / 4f
        val density = LocalDensity.current
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val containerRatio = containerWidthPx / containerHeightPx
        val fitByHeight = containerRatio > targetAspectRatio
        val stageModifier = if (fitByHeight) {
            Modifier
                .fillMaxHeight()
                .aspectRatio(targetAspectRatio, matchHeightConstraintsFirst = true)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(targetAspectRatio)
        }

        Box(
            modifier = stageModifier
                .clip(RoundedCornerShape(28.dp))
                .background(Color.Black),
        ) {
            CameraPreviewFrame(
                onPreviewViewReady = onPreviewViewReady,
                modifier = Modifier.fillMaxSize(),
            )
            if (showGridOverlay) {
                CameraGridOverlay(modifier = Modifier.fillMaxSize())
            }
            overlayContent()
        }
    }
}

@Composable
internal fun rememberFieldExplorerResolutionSelector(): ResolutionSelector =
    remember {
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
    }

@Composable
private fun CameraGridOverlay(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val gridColor = Color.White.copy(alpha = 0.28f)
        val firstVertical = size.width / 3f
        val secondVertical = firstVertical * 2f
        val firstHorizontal = size.height / 3f
        val secondHorizontal = firstHorizontal * 2f

        drawLine(
            color = gridColor,
            start = androidx.compose.ui.geometry.Offset(firstVertical, 0f),
            end = androidx.compose.ui.geometry.Offset(firstVertical, size.height),
            strokeWidth = 1f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = gridColor,
            start = androidx.compose.ui.geometry.Offset(secondVertical, 0f),
            end = androidx.compose.ui.geometry.Offset(secondVertical, size.height),
            strokeWidth = 1f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = gridColor,
            start = androidx.compose.ui.geometry.Offset(0f, firstHorizontal),
            end = androidx.compose.ui.geometry.Offset(size.width, firstHorizontal),
            strokeWidth = 1f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = gridColor,
            start = androidx.compose.ui.geometry.Offset(0f, secondHorizontal),
            end = androidx.compose.ui.geometry.Offset(size.width, secondHorizontal),
            strokeWidth = 1f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun CameraLocationOverlay(
    frameOrientation: CameraFrameOrientation,
    statusText: String,
    coordinates: Pair<Double, Double>?,
    modifier: Modifier = Modifier,
    onRefresh: (() -> Unit)? = null,
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (coordinates != null) Icons.Default.MyLocation else Icons.Default.LocationSearching,
                contentDescription = null,
                tint = Color.White,
            )

            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = statusText,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = coordinates?.let { (latitude, longitude) ->
                        String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
                    } ?: "Menunggu titik koordinat",
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            onRefresh?.let { refresh ->
                IconButton(
                    onClick = refresh,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = "Refresh GPS",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CameraGalleryButton(
    latestPreview: CameraPreviewItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.15f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (latestPreview != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(latestPreview.file)
                        .memoryCacheKey(latestPreview.id)
                        .diskCacheKey(latestPreview.id)
                        .crossfade(false)
                        .build(),
                    contentDescription = "Buka galeri",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Collections,
                    contentDescription = "Buka galeri",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
internal fun BoxScope.CameraControlsOverlay(
    frameOrientation: CameraFrameOrientation,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
    shutter: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    when (frameOrientation) {
        CameraFrameOrientation.PORTRAIT -> {
            Row(
                modifier = modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                leading()
                shutter()
                trailing()
            }
        }

        CameraFrameOrientation.LANDSCAPE -> {
            Column(
                modifier = modifier
                    .align(Alignment.CenterEnd)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(end = 20.dp, top = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                leading()
                shutter()
                trailing()
            }
        }
    }
}

@Composable
internal fun rememberCameraTargetRotation(): Int {
    val context = LocalContext.current
    var targetRotation by remember { mutableIntStateOf(AndroidSurface.ROTATION_0) }

    DisposableEffect(context) {
        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                targetRotation = orientation.toSurfaceRotation()
            }
        }
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
        onDispose {
            orientationListener.disable()
        }
    }

    return targetRotation
}
private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            {
                continuation.resume(future.get())
            },
            ContextCompat.getMainExecutor(this),
        )
    }

private fun toggleLensFacing(current: Int): Int =
    if (current == CameraSelector.LENS_FACING_BACK) {
        CameraSelector.LENS_FACING_FRONT
    } else {
        CameraSelector.LENS_FACING_BACK
    }

internal fun Int.toCameraFrameOrientation(): CameraFrameOrientation =
    when (this) {
        AndroidSurface.ROTATION_90 -> CameraFrameOrientation.LANDSCAPE
        else -> CameraFrameOrientation.PORTRAIT
    }

internal fun Int.toCaptureRotationDegrees(): Int = when (this) {
    AndroidSurface.ROTATION_90 -> 90
    else -> 0
}

private fun Int.toSurfaceRotation(): Int = when {
    this in 45..134 -> AndroidSurface.ROTATION_90
    this in 225..314 -> AndroidSurface.ROTATION_90
    else -> AndroidSurface.ROTATION_0
}

private fun CameraFrameOrientation.isLandscape(): Boolean = this != CameraFrameOrientation.PORTRAIT

@Composable
internal fun CameraWatermarkOverlay(
    frameOrientation: CameraFrameOrientation,
    jobTitle: String,
    coordinates: Pair<Double, Double>?,
    timestamp: Instant,
    modifier: Modifier = Modifier,
) {
    val normalizedJobTitle = jobTitle.trim().ifBlank { "Field Explorer" }
    val formattedTimestamp = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH.mm.ss", Locale.US)
        .format(timestamp.atZone(ZoneId.systemDefault()))
    val formattedCoordinates = coordinates?.let { (latitude, longitude) ->
        String.format(Locale.US, "%+.5f\u00B0 %+.5f\u00B0", latitude, longitude)
    } ?: "-"

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier.background(Color.White.copy(alpha = 0.96f)),
    ) {
        val footerHeight = if (frameOrientation.isLandscape()) {
            maxOf(92.dp, maxWidth * 0.16f)
        } else {
            maxOf(100.dp, maxWidth * 0.18f)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(footerHeight)
                .padding(
                    start = 16.dp,
                    top = 12.dp,
                    end = 16.dp,
                    bottom = 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            WatermarkTextContent(
                jobTitle = normalizedJobTitle,
                timestamp = formattedTimestamp,
                coordinates = formattedCoordinates,
            )
        }
    }
}

@Composable
private fun WatermarkTextContent(
    jobTitle: String,
    timestamp: String,
    coordinates: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = jobTitle, color = Color(0xFF202124))
        Text(text = timestamp, color = Color(0xFF202124))
        Text(text = coordinates, color = Color(0xFF202124))
    }
}
