package com.fieldexplorer.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fieldexplorer.AppContainer
import com.fieldexplorer.FieldExplorerApplication
import com.fieldexplorer.MainActivity
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PendingCaptureDraft
import com.fieldexplorer.location.AcceptedLocation
import com.fieldexplorer.location.ForegroundLocationService
import com.fieldexplorer.location.SharedLocationProvider
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.CameraGalleryButton
import com.fieldexplorer.ui.components.CameraFrameOrientation
import com.fieldexplorer.ui.components.CameraLocationOverlay
import com.fieldexplorer.ui.components.CameraPreviewItem
import com.fieldexplorer.ui.components.CameraControlsOverlay
import com.fieldexplorer.ui.components.CameraPreviewStage
import com.fieldexplorer.ui.components.rememberFieldExplorerResolutionSelector
import com.fieldexplorer.ui.components.rememberCameraTargetRotation
import com.fieldexplorer.ui.components.toCameraFrameOrientation
import com.fieldexplorer.ui.components.toCaptureRotationDegrees
import com.fieldexplorer.ui.theme.FieldExplorerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

class CameraActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as FieldExplorerApplication).container
        setContent {
            FieldExplorerTheme(useDarkTheme = false) {
                CameraRoute(container = container, onClose = { finish() })
            }
        }
    }

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, CameraActivity::class.java)
    }
}

data class CameraUiState(
    val location: AcceptedLocation? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val previewItems: List<CameraPreviewItem> = emptyList(),
) {
    val shutterEnabled: Boolean = location?.isAccepted() == true && !isSaving
}

class CameraViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val state = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = state

    init {
        viewModelScope.launch {
            container.reportRepository.observePendingReports().collect { reports ->
                val latestPreview = reports.firstNotNullOfOrNull { report ->
                    report.photoFor(PhotoKind.BEFORE_MAIN)
                        ?.relativePath
                        ?.takeIf { it.isNotBlank() }
                        ?.let(container.photoStorageService::resolveRelativePath)
                        ?.takeIf(File::exists)
                        ?.let { file ->
                            CameraPreviewItem(
                                id = report.report.id,
                                file = file,
                                contentDescription = "Pending capture ${report.report.id}",
                            )
                        }
                }
                state.update { current ->
                    current.copy(previewItems = latestPreview?.let(::listOf) ?: emptyList())
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                updateLocation()
                delay(if (state.value.location?.isAccepted() == true) 4_000 else 2_000)
            }
        }
    }

    fun refreshLocation() {
        viewModelScope.launch {
            updateLocation()
        }
    }

    private suspend fun updateLocation() {
        state.update { current ->
            current.copy(
                location = SharedLocationProvider.getAcceptedLocation(container.appContext),
            )
        }
    }

    fun onCaptured(sourceFile: File, capturedAt: Long, rotationDegrees: Int) {
        viewModelScope.launch {
            val acceptedLocation = SharedLocationProvider.getAcceptedLocation(container.appContext)
            if (acceptedLocation == null || !acceptedLocation.isAccepted()) {
                if (sourceFile.exists()) sourceFile.delete()
                state.update { current ->
                    current.copy(errorMessage = "GPS accuracy must be 15 meters or better.")
                }
                return@launch
            }

            state.update { current ->
                current.copy(isSaving = true, errorMessage = null)
            }
            runCatching {
                val reportId = UUID.randomUUID().toString()
                val profile = container.settingsRepository.userProfile.first()
                val savedCapture = container.pendingCaptureStorageService.savePendingCapture(
                    reportId = reportId,
                    sourceFile = sourceFile,
                    capturedAt = capturedAt,
                    location = acceptedLocation,
                    jobTitle = profile.jobTitle,
                    rotationDegrees = rotationDegrees,
                )
                container.reportRepository.createPendingCapture(
                    PendingCaptureDraft(
                        id = reportId,
                        imagePath = savedCapture.mediaStoreUri,
                        internalPhotoPath = savedCapture.internalPhotoPath,
                        latitude = acceptedLocation.latitude,
                        longitude = acceptedLocation.longitude,
                        timestamp = capturedAt,
                        accuracy = acceptedLocation.accuracy,
                        inspectorName = profile.displayName,
                    )
                )
                val previewFile = container.photoStorageService.resolveRelativePath(savedCapture.internalPhotoPath)
                state.update { current ->
                    current.copy(
                        previewItems = listOf(
                            CameraPreviewItem(
                                id = reportId,
                                file = previewFile,
                                contentDescription = "Pending capture $reportId",
                            ),
                        ),
                    )
                }
            }.onFailure { error ->
                state.update { current ->
                    current.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "Failed to save capture.",
                    )
                }
            }.onSuccess {
                state.update { current ->
                    current.copy(isSaving = false)
                }
            }
        }
    }

    fun clearError() {
        state.update { current ->
            current.copy(errorMessage = null)
        }
    }

    fun createTemporaryCaptureFile(): File = container.pendingCaptureStorageService.createTemporaryCaptureFile()
}

@Composable
private fun CameraRoute(
    container: AppContainer,
    onClose: () -> Unit,
) {
    val viewModel: CameraViewModel = viewModel(
        factory = SimpleViewModelFactory { CameraViewModel(container) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locationGranted) {
            ForegroundLocationService.start(context)
        }
        if (!cameraGranted || !locationGranted) {
            onClose()
        }
    }

    LaunchedEffect(Unit) {
        val missingPermissions = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        if (missingPermissions.isNotEmpty()) {
            permissionsLauncher.launch(missingPermissions.toTypedArray())
        } else {
            ForegroundLocationService.start(context)
        }
    }

    CameraScreen(
        uiState = uiState,
        createOutputFile = viewModel::createTemporaryCaptureFile,
        onCaptured = viewModel::onCaptured,
        onRefreshLocation = viewModel::refreshLocation,
        onClose = onClose,
    )

    uiState.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::clearError,
            title = { Text("Capture blocked") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::clearError) {
                    Text("OK")
                }
            },
        )
    }
}

@Composable
private fun CameraScreen(
    uiState: CameraUiState,
    createOutputFile: () -> File,
    onCaptured: (File, Long, Int) -> Unit,
    onRefreshLocation: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var cameraErrorMessage by remember { mutableStateOf<String?>(null) }
    val targetRotation = rememberCameraTargetRotation()
    val frameOrientation: CameraFrameOrientation = targetRotation.toCameraFrameOrientation()
    val resolutionSelector = rememberFieldExplorerResolutionSelector()

    LaunchedEffect(previewView, targetRotation, lensFacing) {
        val currentPreview = previewView ?: return@LaunchedEffect
        runCatching {
            val provider = context.awaitCameraProvider()
            val preview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .setTargetRotation(targetRotation)
                .build()
                .also { it.setSurfaceProvider(currentPreview.surfaceProvider) }
            val capture = ImageCapture.Builder()
                .setResolutionSelector(resolutionSelector)
                .setTargetRotation(targetRotation)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                preview,
                capture,
            )
            capture
        }.onSuccess { capture ->
            imageCapture = capture
        }.onFailure {
            imageCapture = null
            if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                lensFacing = CameraSelector.LENS_FACING_BACK
                cameraErrorMessage = "Front camera is not available on this device."
            } else {
                cameraErrorMessage = "Unable to open the internal camera."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        CameraPreviewStage(
            frameOrientation = frameOrientation,
            onPreviewViewReady = { previewView = it },
            modifier = Modifier.fillMaxSize(),
            showGridOverlay = true,
            overlayContent = {
                CameraLocationOverlay(
                    frameOrientation = frameOrientation,
                    statusText = uiState.location?.let {
                        if (it.isAccepted()) "GPS ready ±${it.accuracy.toInt()} m"
                        else "GPS waiting ±${it.accuracy.toInt()} m"
                    } ?: "GPS waiting",
                    coordinates = uiState.location?.let { it.latitude to it.longitude },
                    onRefresh = onRefreshLocation,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                )
            },
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
        }

        CameraControlsOverlay(
            frameOrientation = frameOrientation,
            leading = {
                WidgetSideButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            },
            shutter = {
                IconButton(
                    onClick = {
                        val capture = imageCapture ?: return@IconButton
                        if (!uiState.shutterEnabled) return@IconButton
                        val outputFile = createOutputFile()
                        val capturedAt = System.currentTimeMillis()
                        val rotationDegrees = capture.targetRotation.toCaptureRotationDegrees()
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
                        capture.takePicture(
                            outputOptions,
                            executor,
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    onCaptured(outputFile, capturedAt, rotationDegrees)
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    if (outputFile.exists()) outputFile.delete()
                                }
                            },
                        )
                    },
                    modifier = Modifier.size(92.dp),
                    enabled = uiState.shutterEnabled,
                ) {
                    WidgetShutterButton(enabled = uiState.shutterEnabled)
                }
            },
            trailing = {
                CameraGalleryButton(
                    latestPreview = uiState.previewItems.firstOrNull(),
                    onClick = { context.startActivity(MainActivity.createGalleryIntent(context)) },
                    modifier = Modifier.size(72.dp),
                )
            },
        )

        if (uiState.isSaving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        }
    }

    cameraErrorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { cameraErrorMessage = null },
            title = { Text("Camera unavailable") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { cameraErrorMessage = null }) {
                    Text("OK")
                }
            },
        )
    }

}

@Composable
private fun WidgetSideButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(72.dp)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(2.dp, Color.White.copy(alpha = if (enabled) 0.92f else 0.3f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Color.Transparent)
                .padding(0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun WidgetShutterButton(
    enabled: Boolean,
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .border(
                width = 3.dp,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.45f),
                shape = CircleShape,
            ),
        shape = CircleShape,
        color = Color.Transparent,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .clip(CircleShape)
                .background(if (enabled) Color.White else Color.Gray),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.RadioButtonChecked,
                contentDescription = "Capture",
                tint = Color(0xFF1F1F1F),
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            { continuation.resume(future.get()) },
            ContextCompat.getMainExecutor(this),
        )
    }

