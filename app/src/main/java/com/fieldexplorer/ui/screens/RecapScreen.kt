package com.fieldexplorer.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.CameraWatermark
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.ReportDraft
import com.fieldexplorer.domain.model.ReportPhotoDraft
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.domain.model.UserProfile
import com.fieldexplorer.domain.model.matchesFilter
import com.fieldexplorer.domain.model.selectableReportStatuses
import com.fieldexplorer.domain.repository.LocationService
import com.fieldexplorer.domain.repository.PhotoStorageService
import com.fieldexplorer.domain.repository.ReportRepository
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.CameraPreviewItem
import com.fieldexplorer.ui.components.FieldExplorerCameraIcon
import com.fieldexplorer.ui.components.FieldExplorerCameraCapture
import com.fieldexplorer.ui.components.FieldExplorerHeader
import com.fieldexplorer.ui.components.PhotoSourceDialog
import com.fieldexplorer.ui.components.ReportActionCard
import com.fieldexplorer.ui.components.ReportPhotoPreviewDialog
import com.fieldexplorer.ui.components.StatusChip
import com.fieldexplorer.ui.components.statusColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction

private enum class CardSwipeAction {
    EDIT,
    DELETE,
}

private fun ReportStatus.toFilterLabel(): String = when (this) {
    ReportStatus.OPEN -> "Open"
    ReportStatus.PROGRESS -> "Open"
    ReportStatus.CLOSE -> "Close"
}

private data class PendingRecapAction(
    val report: ReportWithPhotos,
    val action: CardSwipeAction,
)

private enum class RecapPhotoInputSource {
    GALLERY,
    CAMERA,
}

private data class PendingRecapPhotoRequest(
    val report: ReportWithPhotos,
    val kind: PhotoKind,
    val source: RecapPhotoInputSource,
)

data class RecapUiState(
    val filter: ReportStatus? = null,
    val reports: List<ReportWithPhotos> = emptyList(),
)

class RecapViewModel(
    private val reportRepository: ReportRepository,
    private val photoStorageService: PhotoStorageService,
    private val locationService: LocationService,
) : ViewModel() {
    private val filter = MutableStateFlow<ReportStatus?>(null)

    val uiState: StateFlow<RecapUiState> = combine(
        reportRepository.observeCompletedReports(),
        filter,
    ) { reports, activeFilter ->
        RecapUiState(
            filter = activeFilter,
            reports = activeFilter?.let { status -> reports.filter { it.report.status.matchesFilter(status) } } ?: reports,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecapUiState(),
    )

    fun updateFilter(status: ReportStatus?) {
        filter.value = status
    }

    fun updateStatus(reportId: String, status: ReportStatus) {
        viewModelScope.launch {
            reportRepository.updateReportStatus(reportId, status)
        }
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            reportRepository.deleteReport(reportId)
        }
    }

    fun updateActionPlan(report: ReportWithPhotos, actionPlan: String) {
        viewModelScope.launch {
            val latest = reportRepository.getReport(report.report.id) ?: report
            reportRepository.updateReport(
                latest.toDraft(actionPlan = actionPlan),
            )
        }
    }

    fun createTemporaryCameraCaptureFile(reportId: String, kind: PhotoKind) =
        photoStorageService.createTemporaryCaptureFile(reportId, kind)

    fun replacePendingGalleryPhoto(
        report: ReportWithPhotos,
        kind: PhotoKind,
        pendingReportId: String,
        onComplete: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                val latest = reportRepository.getReport(report.report.id) ?: report
                val pendingReport = requireNotNull(reportRepository.getReport(pendingReportId)) {
                    "Pending report $pendingReportId not found."
                }
                val sourcePhoto = requireNotNull(
                    pendingReport.photoFor(PhotoKind.BEFORE_MAIN)?.relativePath?.takeIf { it.isNotBlank() },
                ) { "Pending report $pendingReportId does not have a source photo." }
                val relativePath = photoStorageService.buildPhotoRelativePath(latest.report.id, kind)
                if (sourcePhoto != relativePath) {
                    val targetFile = photoStorageService.resolveRelativePath(relativePath).apply {
                        parentFile?.mkdirs()
                    }
                    photoStorageService.copyRelativeFileTo(sourcePhoto, targetFile)
                }
                reportRepository.updateReport(
                    latest.withUpdatedPhoto(
                        kind = kind,
                        relativePath = relativePath,
                        source = PhotoSource.IMPORT,
                        capturedAt = java.time.Instant.now(),
                    ),
                )
                if (pendingReportId != latest.report.id) {
                    reportRepository.deleteReport(pendingReportId)
                }
            }
            onComplete(result)
        }
    }

    fun replaceCameraPhoto(
        report: ReportWithPhotos,
        kind: PhotoKind,
        sourceFile: java.io.File,
        capturedAt: java.time.Instant,
        rotationDegrees: Int,
        jobTitle: String,
        onComplete: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                val latest = reportRepository.getReport(report.report.id) ?: report
                val coordinates = locationService.getCurrentLocation() ?: locationService.getLastKnownLocation()
                val relativePath = photoStorageService.finalizeCameraCapture(
                    reportId = latest.report.id,
                    kind = kind,
                    sourceFile = sourceFile,
                    watermark = CameraWatermark(
                        jobTitle = jobTitle,
                        capturedAt = capturedAt,
                        coordinates = coordinates,
                    ),
                    rotationDegrees = rotationDegrees,
                )
                reportRepository.updateReport(
                    latest.withUpdatedPhoto(
                        kind = kind,
                        relativePath = relativePath,
                        source = PhotoSource.CAMERA,
                        capturedAt = capturedAt,
                    ),
                )
            }
            onComplete(result)
        }
    }

    private fun ReportWithPhotos.toDraft(actionPlan: String = report.actionPlan): ReportDraft =
        ReportDraft(
            id = report.id,
            blockCode = report.blockCode,
            criteria = report.criteria,
            findingTitle = report.findingTitle,
            actionPlan = actionPlan,
            latitude = report.latitude,
            longitude = report.longitude,
            reportDate = report.reportDate,
            inspectorName = report.inspectorName,
            photos = photos.map { photo ->
                ReportPhotoDraft(
                    kind = photo.kind,
                    relativePath = photo.relativePath,
                    source = photo.source,
                    capturedAt = photo.capturedAt,
                )
            },
        )

    private fun ReportWithPhotos.withUpdatedPhoto(
        kind: PhotoKind,
        relativePath: String,
        source: PhotoSource,
        capturedAt: java.time.Instant,
    ): ReportDraft = toDraft().copy(
        photos = photos
            .filterNot { it.kind == kind }
            .map { photo ->
                ReportPhotoDraft(
                    kind = photo.kind,
                    relativePath = photo.relativePath,
                    source = photo.source,
                    capturedAt = photo.capturedAt,
                )
            } + ReportPhotoDraft(
            kind = kind,
            relativePath = relativePath,
            source = source,
            capturedAt = capturedAt,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecapScreen(
    container: AppContainer,
    selectedPendingReportId: String? = null,
    selectedPendingPhotoKind: PhotoKind? = null,
    onPendingSelectionConsumed: () -> Unit = {},
    onOpenGallery: (PhotoKind) -> Unit = {},
    onOpenEdit: (String, PhotoKind?) -> Unit,
) {
    val viewModel: RecapViewModel = viewModel(
        factory = SimpleViewModelFactory {
            RecapViewModel(
                reportRepository = container.reportRepository,
                photoStorageService = container.photoStorageService,
                locationService = container.locationService,
            )
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profile by container.settingsRepository.userProfile.collectAsStateWithLifecycle(
        initialValue = UserProfile(displayName = "", jobTitle = ""),
    )
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<PendingRecapAction?>(null) }
    var filterExpanded by remember { mutableStateOf(false) }
    var activePhotoRequest by remember { mutableStateOf<PendingRecapPhotoRequest?>(null) }
    var previewPhotoRequest by remember { mutableStateOf<PendingRecapPhotoRequest?>(null) }
    var cameraCaptureRequest by remember { mutableStateOf<PendingRecapPhotoRequest?>(null) }
    var pendingPhotoRequest by remember { mutableStateOf<PendingRecapPhotoRequest?>(null) }
    var cameraPreviewCoordinates by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var cameraPreviewItems by remember { mutableStateOf<List<CameraPreviewItem>>(emptyList()) }

    fun locationPermissions(): Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasAnyPermission(permissions: Array<String>): Boolean =
        permissions.any(::hasPermission)

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val request = pendingPhotoRequest
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true || hasPermission(Manifest.permission.CAMERA)
        val locationGranted = hasAnyPermission(locationPermissions())
        when {
            request?.source != RecapPhotoInputSource.CAMERA -> pendingPhotoRequest = null
            cameraGranted -> {
                if (!locationGranted) {
                    Toast.makeText(
                        context,
                        "Izin lokasi belum tersedia. Foto tetap diambil, tetapi koordinat bisa kosong.",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                pendingPhotoRequest = null
                cameraCaptureRequest = request
            }

            else -> {
                pendingPhotoRequest = null
                Toast.makeText(context, "Izin kamera diperlukan untuk mengambil foto.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun requestGalleryPhoto(report: ReportWithPhotos, kind: PhotoKind) {
        val request = PendingRecapPhotoRequest(
            report = report,
            kind = kind,
            source = RecapPhotoInputSource.GALLERY,
        )
        pendingPhotoRequest = request
        onOpenGallery(kind)
    }

    fun requestCameraPhoto(report: ReportWithPhotos, kind: PhotoKind) {
        val request = PendingRecapPhotoRequest(
            report = report,
            kind = kind,
            source = RecapPhotoInputSource.CAMERA,
        )
        val missingPermissions = buildList {
            if (!hasPermission(Manifest.permission.CAMERA)) {
                add(Manifest.permission.CAMERA)
            }
            if (!hasAnyPermission(locationPermissions())) {
                addAll(locationPermissions().toList())
            }
        }
        if (missingPermissions.isEmpty()) {
            cameraPreviewItems = emptyList()
            cameraCaptureRequest = request
        } else {
            pendingPhotoRequest = request
            cameraPermissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    fun onReportPhotoPreviewRequested(report: ReportWithPhotos, kind: PhotoKind) {
        previewPhotoRequest = PendingRecapPhotoRequest(
            report = report,
            kind = kind,
            source = RecapPhotoInputSource.GALLERY,
        )
    }

    fun onReportMissingPhotoTapped(report: ReportWithPhotos, kind: PhotoKind) {
        val canOpenGallery = when (kind) {
            PhotoKind.BEFORE_MAIN,
            PhotoKind.BEFORE_DETAIL,
            -> true

            PhotoKind.AFTER_MAIN,
            PhotoKind.AFTER_DETAIL,
            -> report.report.status.matchesFilter(ReportStatus.OPEN)
        }
        if (canOpenGallery) {
            requestGalleryPhoto(report, kind)
        }
    }

    androidx.compose.runtime.LaunchedEffect(cameraCaptureRequest) {
        cameraPreviewCoordinates = if (cameraCaptureRequest != null) {
            container.locationService.getLastKnownLocation()
        } else {
            null
        }
    }

    LaunchedEffect(selectedPendingReportId, selectedPendingPhotoKind, pendingPhotoRequest) {
        val sourceReportId = selectedPendingReportId
        val sourceKind = selectedPendingPhotoKind
        val targetRequest = pendingPhotoRequest
        if (sourceReportId != null && sourceKind != null && targetRequest?.source == RecapPhotoInputSource.GALLERY) {
            viewModel.replacePendingGalleryPhoto(
                report = targetRequest.report,
                kind = targetRequest.kind,
                pendingReportId = sourceReportId,
            ) { result ->
                result.exceptionOrNull()?.let {
                    Toast.makeText(context, "Foto gagal diperbarui dari galeri aplikasi.", Toast.LENGTH_SHORT).show()
                }
            }
            pendingPhotoRequest = null
            onPendingSelectionConsumed()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FieldExplorerHeader(displayName = profile.displayName)

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Rekap Temuan",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Summary of field inspections and progress",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (uiState.filter == null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.clickable { filterExpanded = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = uiState.filter?.toFilterLabel() ?: "All",
                            color = if (uiState.filter == null) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = if (uiState.filter == null) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                DropdownMenu(
                    expanded = filterExpanded,
                    onDismissRequest = { filterExpanded = false },
                ) {
                    (listOf<ReportStatus?>(null) + selectableReportStatuses).forEach { status ->
                        DropdownMenuItem(
                            text = { Text(status?.toFilterLabel() ?: "All") },
                            onClick = {
                                filterExpanded = false
                                viewModel.updateFilter(status)
                            },
                        )
                    }
                }
            }
            items(uiState.reports, key = { it.report.id }) { report ->
                ReportActionCard(
                    report = report,
                    imageResolver = container.photoStorageService::resolveRelativePath,
                    onPhotoPreviewRequested = { kind -> onReportPhotoPreviewRequested(report, kind) },
                    onMissingPhotoTapped = { kind -> onReportMissingPhotoTapped(report, kind) },
                    onDeleteRequested = { pendingAction = PendingRecapAction(report, CardSwipeAction.DELETE) },
                    onEditRequested = { pendingAction = PendingRecapAction(report, CardSwipeAction.EDIT) },
                    onActionPlanUpdated = { updatedActionPlan ->
                        viewModel.updateActionPlan(report, updatedActionPlan)
                    },
                    onStatusSelected = { status ->
                        viewModel.updateStatus(report.report.id, status)
                    },
                )
            }
        }
    }

    pendingAction?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = {
                Text(
                    if (pending.action == CardSwipeAction.EDIT) "Edit temuan?"
                    else "Hapus temuan?",
                )
            },
            text = {
                Text(
                    if (pending.action == CardSwipeAction.EDIT) {
                        "Buka modul edit untuk temuan ${pending.report.report.blockCode}?"
                    } else {
                        "Temuan ${pending.report.report.blockCode} beserta seluruh foto terkait akan dihapus permanen."
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) {
                    Text("Batal")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (pending.action) {
                            CardSwipeAction.EDIT -> onOpenEdit(pending.report.report.id, null)
                            CardSwipeAction.DELETE -> viewModel.deleteReport(pending.report.report.id)
                        }
                        pendingAction = null
                    },
                ) {
                    Text(if (pending.action == CardSwipeAction.EDIT) "Edit" else "Hapus")
                }
            },
        )
    }

    activePhotoRequest?.let { request ->
        PhotoSourceDialog(
            visible = true,
            onDismiss = { activePhotoRequest = null },
            onGalleryClick = {
                activePhotoRequest = null
                requestGalleryPhoto(request.report, request.kind)
            },
            onCameraClick = {
                activePhotoRequest = null
                requestCameraPhoto(request.report, request.kind)
            },
            title = "Tambah Foto",
        )
    }

    previewPhotoRequest?.let { request ->
        request.report.photoFor(request.kind)
            ?.relativePath
            ?.let(container.photoStorageService::resolveRelativePath)
            ?.takeIf { it.exists() }?.let { file ->
                ReportPhotoPreviewDialog(
                    title = when (request.kind) {
                        PhotoKind.BEFORE_MAIN -> "Foto Sebelum"
                        PhotoKind.BEFORE_DETAIL -> "Foto Sebelum Detail"
                        PhotoKind.AFTER_MAIN -> "Foto Sesudah"
                        PhotoKind.AFTER_DETAIL -> "Foto Sesudah Detail"
                    },
                    file = file,
                    onDismiss = { previewPhotoRequest = null },
                    onGalleryClick = {
                        previewPhotoRequest = null
                        requestGalleryPhoto(request.report, request.kind)
                    },
                    onCameraClick = {
                        previewPhotoRequest = null
                        requestCameraPhoto(request.report, request.kind)
                    },
                )
            } ?: run {
            previewPhotoRequest = null
        }
    }

    cameraCaptureRequest?.let { request ->
        FieldExplorerCameraCapture(
            previewCoordinates = cameraPreviewCoordinates,
            previewItems = cameraPreviewItems,
            onOpenGallery = { onOpenGallery(request.kind) },
            createOutputFile = {
                viewModel.createTemporaryCameraCaptureFile(
                    reportId = request.report.report.id,
                    kind = request.kind,
                )
            },
            onDismiss = {
                cameraCaptureRequest = null
                cameraPreviewItems = emptyList()
            },
            onCaptureSaved = { file, capturedAt, rotationDegrees ->
                viewModel.replaceCameraPhoto(
                    report = request.report,
                    kind = request.kind,
                    sourceFile = file,
                    capturedAt = capturedAt,
                    rotationDegrees = rotationDegrees,
                    jobTitle = profile.jobTitle,
                ) { result ->
                    result.exceptionOrNull()?.let {
                        Toast.makeText(context, "Foto gagal diproses. Coba lagi.", Toast.LENGTH_SHORT).show()
                    } ?: run {
                        cameraPreviewItems = listOf(
                            CameraPreviewItem(
                                id = "${request.report.report.id}-${request.kind.name}-${capturedAt.toEpochMilli()}",
                                file = container.photoStorageService.resolveRelativePath(
                                    container.photoStorageService.buildPhotoRelativePath(
                                        request.report.report.id,
                                        request.kind,
                                    ),
                                ),
                                contentDescription = request.kind.name,
                            ),
                        )
                    }
                }
            },
            onError = { message ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecapCard(
    report: ReportWithPhotos,
    imageResolver: (String) -> java.io.File,
    onPhotoTapped: (PhotoKind) -> Unit,
    onEditRequested: () -> Unit,
    onDeleteRequested: () -> Unit,
    onActionPlanUpdated: (String) -> Unit,
    onStatusSelected: (ReportStatus) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var actionPlanText by remember(report.report.id, report.report.actionPlan) {
        mutableStateOf(report.report.actionPlan)
    }
    var isEditingActionPlan by remember(report.report.id) { mutableStateOf(false) }
    val actionPlanFocusRequester = remember { FocusRequester() }

    fun commitActionPlan() {
        val normalized = actionPlanText.trim()
        actionPlanText = normalized
        if (normalized != report.report.actionPlan) {
            onActionPlanUpdated(normalized)
        }
        isEditingActionPlan = false
    }

    LaunchedEffect(isEditingActionPlan) {
        if (isEditingActionPlan) {
            actionPlanFocusRequester.requestFocus()
        }
    }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onEditRequested()
                SwipeToDismissBoxValue.EndToStart -> onDeleteRequested()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
        positionalThreshold = { it * 0.35f },
    )
    val swipeVisualState = when {
        dismissState.targetValue != SwipeToDismissBoxValue.Settled -> dismissState.targetValue
        else -> dismissState.currentValue
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        color = when (swipeVisualState) {
                            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            SwipeToDismissBoxValue.EndToStart -> statusColor(ReportStatus.OPEN).copy(alpha = 0.14f)
                            SwipeToDismissBoxValue.Settled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.12f)
                        },
                        shape = RoundedCornerShape(24.dp),
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = when (swipeVisualState) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                    SwipeToDismissBoxValue.Settled -> Alignment.Center
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (swipeVisualState) {
                        SwipeToDismissBoxValue.StartToEnd -> {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Edit",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        SwipeToDismissBoxValue.EndToStart -> {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = statusColor(ReportStatus.OPEN),
                            )
                            Text(
                                text = "Hapus",
                                color = statusColor(ReportStatus.OPEN),
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        SwipeToDismissBoxValue.Settled -> Unit
                    }
                }
            }
        },
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val before = report.photoFor(PhotoKind.BEFORE_MAIN)
                    val after = report.photoFor(PhotoKind.AFTER_MAIN)
                    ReportImage(
                        file = before?.relativePath?.takeIf { it.isNotBlank() }?.let(imageResolver),
                        label = "SEBELUM",
                        modifier = Modifier.weight(1f),
                        onClick = { onPhotoTapped(PhotoKind.BEFORE_MAIN) },
                    )
                    ReportImage(
                        file = after?.relativePath?.takeIf { it.isNotBlank() }?.let(imageResolver),
                        label = "SESUDAH",
                        modifier = Modifier.weight(1f),
                        onClick = { onPhotoTapped(PhotoKind.AFTER_MAIN) },
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = report.report.blockCode,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        TextButton(onClick = { expanded = true }) {
                            StatusChip(status = report.report.status)
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            ReportStatus.entries.forEach { status ->
                                DropdownMenuItem(
                                    text = { Text(status.name) },
                                    onClick = {
                                        expanded = false
                                        onStatusSelected(status)
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TEMUAN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(report.report.findingTitle, fontWeight = FontWeight.Medium)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("INSPECTOR", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(report.report.inspectorName, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box {
                    OutlinedTextField(
                        value = actionPlanText,
                        onValueChange = { actionPlanText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(actionPlanFocusRequester)
                            .onFocusChanged { focusState ->
                                if (isEditingActionPlan && !focusState.isFocused) {
                                    commitActionPlan()
                                }
                            },
                        readOnly = !isEditingActionPlan,
                        minLines = 3,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        label = { Text("Aktion Plan") },
                        placeholder = { Text("Tambahkan action plan") },
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = { commitActionPlan() },
                        ),
                    )
                    IconButton(
                        onClick = { isEditingActionPlan = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit action plan",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportImage(
    file: java.io.File?,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column {
            if (file != null && file.exists() && file.isFile) {
                AsyncImage(
                    model = file,
                    contentDescription = label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
            Text(
                text = label,
                modifier = Modifier.padding(10.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PhotoPreviewDialog(
    title: String,
    file: java.io.File,
    onDismiss: () -> Unit,
    onGalleryClick: () -> Unit,
    onCameraClick: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f))
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Tutup preview foto",
                            )
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        ),
                    ) {
                        AsyncImage(
                            model = file,
                            contentDescription = title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 220.dp, max = 420.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = onGalleryClick,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Ganti Galeri")
                        }
                        Button(
                            onClick = onCameraClick,
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FieldExplorerCameraIcon(
                                    contentDescription = "Ganti Kamera",
                                    modifier = Modifier.size(18.dp),
                                )
                                Text("Ganti Kamera")
                            }
                        }
                    }
                }
            }
        }
    }
}
