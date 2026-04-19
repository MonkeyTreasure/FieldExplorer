package com.fieldexplorer.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.CameraWatermark
import com.fieldexplorer.domain.model.LocationSnapshot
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
import com.fieldexplorer.domain.repository.SettingsRepository
import com.fieldexplorer.location.FieldLocationStore
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.CameraPreviewItem
import com.fieldexplorer.ui.components.FieldExplorerCameraCapture
import com.fieldexplorer.ui.components.FieldExplorerHeader
import com.fieldexplorer.ui.components.FieldExplorerSearchBar
import com.fieldexplorer.ui.components.MAP_STYLE_SATELLITE
import com.fieldexplorer.ui.components.MAP_STYLE_STREET
import com.fieldexplorer.ui.components.MapCameraRequest
import com.fieldexplorer.ui.components.PhotoSourceDialog
import com.fieldexplorer.ui.components.ReportActionCard
import com.fieldexplorer.ui.components.ReportPhotoPreviewDialog
import com.fieldexplorer.ui.components.ReportsMapLibreView
import com.fieldexplorer.ui.components.defaultMapCameraRequest
import com.fieldexplorer.ui.components.locationCameraRequest
import com.fieldexplorer.ui.components.reportCameraRequest
import com.fieldexplorer.ui.components.statusColor
import com.fieldexplorer.ui.theme.FieldSurface
import com.fieldexplorer.util.JakartaFallback
import com.fieldexplorer.util.toDisplayDate
import coil.compose.AsyncImage
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class MapCardSwipeAction { EDIT, DELETE }
private data class MapPendingAction(val report: ReportWithPhotos, val action: MapCardSwipeAction)
private enum class MapPhotoInputSource { GALLERY, CAMERA }
private data class MapPhotoRequest(val report: ReportWithPhotos, val kind: PhotoKind, val source: MapPhotoInputSource)
private data class MapNearbySourceState(
    val reports: List<ReportWithPhotos>,
    val selectedFilter: ReportStatus?,
    val selectedReportId: String?,
    val currentLocation: Pair<Double, Double>,
    val hasCurrentLocation: Boolean,
    val currentLocationSnapshot: LocationSnapshot?,
    val currentLocationValid: Boolean,
    val nearbyReports: List<NearbyReportUi>,
)

data class NearbyReportUi(
    val reportId: String,
    val title: String,
    val dateLabel: String,
    val distanceMeters: Int,
    val thumbnailFile: File?,
    val latitude: Double,
    val longitude: Double,
)

data class MapScreenUiState(
    val reports: List<ReportWithPhotos> = emptyList(),
    val selectedFilter: ReportStatus? = null,
    val selectedReport: ReportWithPhotos? = null,
    val currentLocation: Pair<Double, Double> = JakartaFallback,
    val hasCurrentLocation: Boolean = false,
    val currentLocationSnapshot: LocationSnapshot? = null,
    val currentLocationValid: Boolean = false,
    val nearbyReports: List<NearbyReportUi> = emptyList(),
    val searchQuery: String = "",
    val displayName: String = "",
)

class MapScreenViewModel(
    private val reportRepository: ReportRepository,
    private val locationService: LocationService,
    private val settingsRepository: SettingsRepository,
    private val photoStorageService: PhotoStorageService,
) : ViewModel() {
    private val filter = MutableStateFlow<ReportStatus?>(null)
    private val selectedId = MutableStateFlow<String?>(null)
    private val manualLocation = MutableStateFlow<Pair<Double, Double>?>(null)
    private val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<MapScreenUiState> = combine(
        combine(
            reportRepository.observeCompletedReports(),
            filter,
            selectedId,
            FieldLocationStore.location,
            manualLocation,
        ) { reports, activeFilter, selectedReportId, locationSnapshot, manualLocationValue ->
            val resolvedLocation = locationSnapshot?.let { it.latitude to it.longitude } ?: manualLocationValue ?: JakartaFallback
            val currentLocationValid = locationSnapshot?.isAccepted() == true
            MapNearbySourceState(
                reports = reports,
                selectedFilter = activeFilter,
                currentLocation = resolvedLocation,
                hasCurrentLocation = locationSnapshot != null || manualLocationValue != null,
                currentLocationSnapshot = locationSnapshot,
                currentLocationValid = currentLocationValid,
                nearbyReports = locationSnapshot?.takeIf { currentLocationValid }?.let { location ->
                    reports
                        .asSequence()
                        .filter { it.report.status != ReportStatus.CLOSE }
                        .mapNotNull { report ->
                            report.toNearbyReportUi(
                                location = location,
                                imageResolver = photoStorageService::resolveRelativePath,
                            )
                        }
                        .sortedBy { it.distanceMeters }
                        .toList()
                } ?: emptyList(),
                selectedReportId = selectedReportId,
            )
        },
        searchQuery,
        settingsRepository.userProfile,
    ) { baseState, query, profile ->
        val filtered = baseState.selectedFilter?.let { status ->
            baseState.reports.filter { it.report.status.matchesFilter(status) }
        } ?: baseState.reports
        val searchFiltered = query.trim().takeIf { it.isNotBlank() }?.let { search ->
            filtered.filter { report ->
                report.report.blockCode.contains(search, true) ||
                    report.report.findingTitle.contains(search, true) ||
                    report.report.inspectorName.contains(search, true) ||
                    report.report.id.contains(search, true) ||
                    "${report.report.latitude}, ${report.report.longitude}".contains(search, true)
            }
        } ?: filtered
        MapScreenUiState(
            reports = searchFiltered,
            selectedFilter = baseState.selectedFilter,
            selectedReport = searchFiltered.firstOrNull { it.report.id == baseState.selectedReportId }
                ?: baseState.reports.firstOrNull { it.report.id == baseState.selectedReportId },
            currentLocation = baseState.currentLocation,
            hasCurrentLocation = baseState.hasCurrentLocation,
            currentLocationSnapshot = baseState.currentLocationSnapshot,
            currentLocationValid = baseState.currentLocationValid,
            nearbyReports = baseState.nearbyReports,
            searchQuery = query,
            displayName = profile.displayName,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MapScreenUiState(),
    )

    init {
        viewModelScope.launch { refreshLocation() }
    }

    fun onFilterSelected(status: ReportStatus?) { filter.value = status }
    fun updateSearchQuery(query: String) { searchQuery.value = query }
    fun onReportSelected(reportId: String?) { selectedId.value = reportId }
    fun updateStatus(reportId: String, status: ReportStatus) { viewModelScope.launch { reportRepository.updateReportStatus(reportId, status) } }
    fun deleteReport(reportId: String) { viewModelScope.launch { reportRepository.deleteReport(reportId) } }
    fun refreshLocation() {
        viewModelScope.launch {
            manualLocation.value = locationService.getCurrentLocation() ?: locationService.getLastKnownLocation()
        }
    }
    fun createTemporaryCameraCaptureFile(reportId: String, kind: PhotoKind) = photoStorageService.createTemporaryCaptureFile(reportId, kind)

    fun updateActionPlan(report: ReportWithPhotos, actionPlan: String) {
        viewModelScope.launch {
            val latest = reportRepository.getReport(report.report.id) ?: report
            reportRepository.updateReport(latest.toDraft(actionPlan = actionPlan))
        }
    }

    fun replacePendingGalleryPhoto(report: ReportWithPhotos, kind: PhotoKind, pendingReportId: String, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val latest = reportRepository.getReport(report.report.id) ?: report
                val pendingReport = requireNotNull(reportRepository.getReport(pendingReportId)) {
                    "Pending report $pendingReportId not found."
                }
                val sourcePhoto = requireNotNull(
                    pendingReport.photoFor(PhotoKind.BEFORE_MAIN)?.relativePath?.takeIf { it.isNotBlank() },
                ) { "Pending report $pendingReportId does not have a source photo." }
                val targetRelativePath = photoStorageService.buildPhotoRelativePath(latest.report.id, kind)
                if (sourcePhoto != targetRelativePath) {
                    val targetFile = photoStorageService.resolveRelativePath(targetRelativePath).apply {
                        parentFile?.mkdirs()
                    }
                    photoStorageService.copyRelativeFileTo(sourcePhoto, targetFile)
                }
                reportRepository.updateReport(latest.withUpdatedPhoto(kind, targetRelativePath, PhotoSource.IMPORT, Instant.now()))
                if (pendingReportId != latest.report.id) {
                    reportRepository.deleteReport(pendingReportId)
                }
            }
            onComplete(result)
        }
    }

    fun replaceCameraPhoto(report: ReportWithPhotos, kind: PhotoKind, sourceFile: File, capturedAt: Instant, rotationDegrees: Int, jobTitle: String, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val latest = reportRepository.getReport(report.report.id) ?: report
                val coordinates = locationService.getCurrentLocation() ?: locationService.getLastKnownLocation()
                val relativePath = photoStorageService.finalizeCameraCapture(
                    reportId = latest.report.id,
                    kind = kind,
                    sourceFile = sourceFile,
                    watermark = CameraWatermark(jobTitle = jobTitle, capturedAt = capturedAt, coordinates = coordinates),
                    rotationDegrees = rotationDegrees,
                )
                reportRepository.updateReport(latest.withUpdatedPhoto(kind, relativePath, PhotoSource.CAMERA, capturedAt))
            }
            onComplete(result)
        }
    }

    private fun ReportWithPhotos.toDraft(actionPlan: String = report.actionPlan): ReportDraft = ReportDraft(
        id = report.id,
        blockCode = report.blockCode,
        criteria = report.criteria,
        findingTitle = report.findingTitle,
        actionPlan = actionPlan,
        latitude = report.latitude,
        longitude = report.longitude,
        reportDate = report.reportDate,
        inspectorName = report.inspectorName,
        photos = photos.map { photo -> ReportPhotoDraft(photo.kind, photo.relativePath, photo.source, photo.capturedAt) },
    )

    private fun ReportWithPhotos.withUpdatedPhoto(kind: PhotoKind, relativePath: String, source: PhotoSource, capturedAt: Instant): ReportDraft =
        toDraft().copy(
            photos = photos.filterNot { it.kind == kind }.map { photo ->
                ReportPhotoDraft(photo.kind, photo.relativePath, photo.source, photo.capturedAt)
            } + ReportPhotoDraft(kind, relativePath, source, capturedAt),
        )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MapReportsScreen(
    container: AppContainer,
    selectedPendingReportId: String? = null,
    selectedPendingPhotoKind: PhotoKind? = null,
    onPendingSelectionConsumed: () -> Unit = {},
    onOpenGallery: (PhotoKind) -> Unit = {},
    onOpenEdit: (String, PhotoKind?) -> Unit,
) {
    val viewModel: MapScreenViewModel = viewModel(
        factory = SimpleViewModelFactory {
            MapScreenViewModel(
                reportRepository = container.reportRepository,
                locationService = container.locationService,
                settingsRepository = container.settingsRepository,
                photoStorageService = container.photoStorageService,
            )
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profile by container.settingsRepository.userProfile.collectAsStateWithLifecycle(
        initialValue = UserProfile(displayName = "", jobTitle = ""),
    )
    val context = LocalContext.current
    var satelliteMode by remember { mutableStateOf(true) }
    var cameraSequence by remember { mutableStateOf(0L) }
    var mapCameraRequest by remember { mutableStateOf<MapCameraRequest?>(null) }
    var pendingLocationCenter by remember { mutableStateOf(false) }
    var zoomInClicks by remember { mutableStateOf(0) }
    var zoomOutClicks by remember { mutableStateOf(0) }
    var didSetInitialCamera by remember { mutableStateOf(false) }
    var didAutoCenterToLiveLocation by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<MapPendingAction?>(null) }
    var dismissedNearbySignature by remember { mutableStateOf<String?>(null) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var activePhotoRequest by remember { mutableStateOf<MapPhotoRequest?>(null) }
    var previewPhotoRequest by remember { mutableStateOf<MapPhotoRequest?>(null) }
    var cameraCaptureRequest by remember { mutableStateOf<MapPhotoRequest?>(null) }
    var pendingPhotoRequest by remember { mutableStateOf<MapPhotoRequest?>(null) }
    var cameraPreviewCoordinates by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var cameraPreviewItems by remember { mutableStateOf<List<CameraPreviewItem>>(emptyList()) }
    val permissionGranted = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED,
        )
    }

    fun locationPermissions(): Array<String> = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    fun hasPermission(permission: String): Boolean = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun hasAnyPermission(permissions: Array<String>): Boolean = permissions.any(::hasPermission)

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        val request = pendingPhotoRequest
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true || hasPermission(Manifest.permission.CAMERA)
        val locationGranted = hasAnyPermission(locationPermissions())
        when {
            request?.source != MapPhotoInputSource.CAMERA -> pendingPhotoRequest = null
            cameraGranted -> {
                if (!locationGranted) {
                    Toast.makeText(context, "Izin lokasi belum tersedia. Foto tetap diambil, tetapi koordinat bisa kosong.", Toast.LENGTH_SHORT).show()
                }
                pendingPhotoRequest = null
                cameraPreviewItems = emptyList()
                cameraCaptureRequest = request
            }
            else -> {
                pendingPhotoRequest = null
                Toast.makeText(context, "Izin kamera diperlukan untuk mengambil foto.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun requestGalleryPhoto(report: ReportWithPhotos, kind: PhotoKind) {
        val request = MapPhotoRequest(report, kind, MapPhotoInputSource.GALLERY)
        pendingPhotoRequest = request
        onOpenGallery(kind)
    }

    fun requestCameraPhoto(report: ReportWithPhotos, kind: PhotoKind) {
        val request = MapPhotoRequest(report, kind, MapPhotoInputSource.CAMERA)
        val missingPermissions = buildList {
            if (!hasPermission(Manifest.permission.CAMERA)) add(Manifest.permission.CAMERA)
            if (!hasAnyPermission(locationPermissions())) addAll(locationPermissions().toList())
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
        previewPhotoRequest = MapPhotoRequest(report, kind, MapPhotoInputSource.GALLERY)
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

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        permissionGranted.value = granted
        if (granted) {
            pendingLocationCenter = true
            viewModel.refreshLocation()
        }
    }

    LaunchedEffect(uiState.reports.size, uiState.currentLocationValid) {
        if (pendingLocationCenter || uiState.selectedReport != null) return@LaunchedEffect
        when {
            !didSetInitialCamera -> {
                cameraSequence += 1
                mapCameraRequest = defaultMapCameraRequest(uiState.reports, uiState.currentLocation, cameraSequence)
                didSetInitialCamera = true
                didAutoCenterToLiveLocation = uiState.currentLocationValid
            }

            uiState.currentLocationValid && !didAutoCenterToLiveLocation -> {
                cameraSequence += 1
                mapCameraRequest = defaultMapCameraRequest(uiState.reports, uiState.currentLocation, cameraSequence)
                didAutoCenterToLiveLocation = true
            }
        }
    }

    LaunchedEffect(uiState.currentLocation, pendingLocationCenter) {
        if (!pendingLocationCenter) return@LaunchedEffect
        cameraSequence += 1
        mapCameraRequest = locationCameraRequest(uiState.currentLocation, cameraSequence)
        pendingLocationCenter = false
    }

    LaunchedEffect(cameraCaptureRequest) {
        cameraPreviewCoordinates = if (cameraCaptureRequest != null) container.locationService.getLastKnownLocation() else null
    }

    LaunchedEffect(selectedPendingReportId, selectedPendingPhotoKind, pendingPhotoRequest) {
        val sourceReportId = selectedPendingReportId
        val sourceKind = selectedPendingPhotoKind
        val targetRequest = pendingPhotoRequest
        if (sourceReportId != null && sourceKind != null && targetRequest?.source == MapPhotoInputSource.GALLERY) {
            viewModel.replacePendingGalleryPhoto(targetRequest.report, targetRequest.kind, sourceReportId) { result ->
                result.exceptionOrNull()?.let {
                    Toast.makeText(context, "Foto gagal diperbarui dari galeri aplikasi.", Toast.LENGTH_SHORT).show()
                }
            }
            pendingPhotoRequest = null
            onPendingSelectionConsumed()
        }
    }

    val nearbySignature = remember(uiState.nearbyReports) {
        uiState.nearbyReports.joinToString(separator = "|") { it.reportId }
    }

    LaunchedEffect(nearbySignature) {
        if (nearbySignature.isBlank()) {
            dismissedNearbySignature = null
        }
    }

    val searchExpanded = isSearchExpanded || uiState.searchQuery.isNotBlank()

    fun centerOnReport(report: ReportWithPhotos) {
        viewModel.onReportSelected(report.report.id)
        cameraSequence += 1
        mapCameraRequest = reportCameraRequest(report, cameraSequence)
    }

    fun centerOnNearbyReport(report: NearbyReportUi) {
        viewModel.onReportSelected(report.reportId)
        cameraSequence += 1
        mapCameraRequest = MapCameraRequest(
            latitude = report.latitude,
            longitude = report.longitude,
            zoom = 16.0,
            sequence = cameraSequence,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ReportsMapLibreView(
            modifier = Modifier.fillMaxSize(),
            reports = uiState.reports,
            selectedReportId = uiState.selectedReport?.report?.id,
            mapStyleUri = if (satelliteMode) MAP_STYLE_SATELLITE else MAP_STYLE_STREET,
            cameraRequest = mapCameraRequest,
            currentLocation = uiState.currentLocation,
            showUserLocation = permissionGranted.value && uiState.hasCurrentLocation,
            zoomInClicks = zoomInClicks,
            zoomOutClicks = zoomOutClicks,
            onReportSelected = viewModel::onReportSelected,
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            FieldExplorerHeader(
                displayName = uiState.displayName,
                modifier = Modifier.alpha(0.9f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (
                uiState.selectedReport == null &&
                uiState.nearbyReports.isNotEmpty() &&
                dismissedNearbySignature != nearbySignature
            ) {
                NearbyReportsPopup(
                    nearbyReports = uiState.nearbyReports,
                    onReportClick = ::centerOnNearbyReport,
                    onDismiss = { dismissedNearbySignature = nearbySignature },
                )
            }

            if (uiState.searchQuery.isNotBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 62.dp)
                        .heightIn(max = 220.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = FieldSurface.copy(alpha = 0.93f),
                    tonalElevation = 4.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val results = uiState.reports.take(5)
                        if (results.isEmpty()) {
                            Text(
                                text = "Tidak ada hasil pencarian.",
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            results.forEach { report ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { centerOnReport(report) }
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(report.report.blockCode, fontWeight = FontWeight.Bold)
                                        Text(
                                            report.report.findingTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        report.report.reportDate.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .animateContentSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (searchExpanded) {
                        FieldExplorerSearchBar(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::updateSearchQuery,
                            placeholder = "",
                            collapsible = true,
                            expanded = true,
                            onExpandedChange = { isSearchExpanded = it },
                            leadingSearchIcon = true,
                            modifier = Modifier.weight(1f),
                        )

                        MapSelectedStatusCircle(
                            selectedFilter = uiState.selectedFilter,
                            modifier = Modifier.size(52.dp),
                        )
                    } else {
                        Surface(
                            modifier = Modifier
                                .size(52.dp)
                                .clickable { isSearchExpanded = true },
                            shape = RoundedCornerShape(999.dp),
                            color = FieldSurface.copy(alpha = 0.92f),
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Buka pencarian",
                                    tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.82f),
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            color = FieldSurface.copy(alpha = 0.88f),
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MapFilterButton(
                                    label = "All",
                                    selected = uiState.selectedFilter == null,
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    onClick = { viewModel.onFilterSelected(null) },
                                    modifier = Modifier.weight(1f),
                                )
                                MapFilterButton(
                                    label = "Open",
                                    selected = uiState.selectedFilter == ReportStatus.OPEN,
                                    containerColor = statusColor(ReportStatus.OPEN),
                                    onClick = { viewModel.onFilterSelected(ReportStatus.OPEN) },
                                    modifier = Modifier.weight(1f),
                                )
                                MapFilterButton(
                                    label = "Close",
                                    selected = uiState.selectedFilter == ReportStatus.CLOSE,
                                    containerColor = statusColor(ReportStatus.CLOSE),
                                    onClick = { viewModel.onFilterSelected(ReportStatus.CLOSE) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = FieldSurface.copy(alpha = 0.88f),
                        tonalElevation = 4.dp,
                        shadowElevation = 4.dp,
                    ) {
                        Column {
                            IconButton(onClick = { zoomInClicks += 1 }) { Icon(Icons.Default.Add, contentDescription = "Zoom in") }
                            IconButton(onClick = { zoomOutClicks += 1 }) { Icon(Icons.Default.Remove, contentDescription = "Zoom out") }
                        }
                    }
                    MapControlButton(
                        onClick = {
                            if (permissionGranted.value) {
                                pendingLocationCenter = true
                                viewModel.refreshLocation()
                            } else {
                                locationLauncher.launch(locationPermissions())
                            }
                        },
                        icon = Icons.Default.LocationSearching,
                        contentDescription = "My location",
                        selected = true,
                    )
                    MapControlButton(
                        onClick = { satelliteMode = !satelliteMode },
                        icon = Icons.Default.Layers,
                        contentDescription = "Gaya peta",
                        selected = satelliteMode,
                    )
                }
            }
        }
    }

    uiState.selectedReport?.let { report ->
        ModalBottomSheet(onDismissRequest = { viewModel.onReportSelected(null) }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                ReportActionCard(
                    report = report,
                    imageResolver = container.photoStorageService::resolveRelativePath,
                    onPhotoPreviewRequested = { kind -> onReportPhotoPreviewRequested(report, kind) },
                    onMissingPhotoTapped = { kind -> onReportMissingPhotoTapped(report, kind) },
                    onDeleteRequested = { pendingAction = MapPendingAction(report, MapCardSwipeAction.DELETE) },
                    onEditRequested = { pendingAction = MapPendingAction(report, MapCardSwipeAction.EDIT) },
                    onActionPlanUpdated = { updatedActionPlan -> viewModel.updateActionPlan(report, updatedActionPlan) },
                    onStatusSelected = { status -> viewModel.updateStatus(report.report.id, status) },
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    pendingAction?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text(if (pending.action == MapCardSwipeAction.EDIT) "Edit temuan?" else "Hapus temuan?") },
            text = {
                Text(
                    if (pending.action == MapCardSwipeAction.EDIT) {
                        "Buka modul edit untuk temuan ${pending.report.report.blockCode}?"
                    } else {
                        "Temuan ${pending.report.report.blockCode} beserta seluruh foto terkait akan dihapus permanen."
                    },
                )
            },
            dismissButton = { TextButton(onClick = { pendingAction = null }) { Text("Batal") } },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (pending.action) {
                            MapCardSwipeAction.EDIT -> onOpenEdit(pending.report.report.id, null)
                            MapCardSwipeAction.DELETE -> {
                                viewModel.deleteReport(pending.report.report.id)
                                viewModel.onReportSelected(null)
                            }
                        }
                        pendingAction = null
                    },
                ) {
                    Text(if (pending.action == MapCardSwipeAction.EDIT) "Edit" else "Hapus")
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
        request.report.photoFor(request.kind)?.relativePath?.let(container.photoStorageService::resolveRelativePath)?.takeIf { it.exists() }?.let { file ->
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
        } ?: run { previewPhotoRequest = null }
    }

    cameraCaptureRequest?.let { request ->
        FieldExplorerCameraCapture(
            previewCoordinates = cameraPreviewCoordinates,
            previewItems = cameraPreviewItems,
            onOpenGallery = { onOpenGallery(request.kind) },
            createOutputFile = { viewModel.createTemporaryCameraCaptureFile(request.report.report.id, request.kind) },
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
                                    container.photoStorageService.buildPhotoRelativePath(request.report.report.id, request.kind),
                                ),
                                contentDescription = request.kind.name,
                            ),
                        )
                    }
                }
            },
            onError = { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() },
        )
    }
}

private fun ReportWithPhotos.toNearbyReportUi(
    location: LocationSnapshot,
    imageResolver: (String) -> File,
): NearbyReportUi? {
    val result = FloatArray(1)
    Location.distanceBetween(
        location.latitude,
        location.longitude,
        report.latitude,
        report.longitude,
        result,
    )
    val distanceMeters = result.firstOrNull()?.roundToInt() ?: return null
    if (distanceMeters > 500) return null

    val thumbnailFile = sequenceOf(PhotoKind.BEFORE_MAIN, PhotoKind.BEFORE_DETAIL)
        .mapNotNull { kind -> photoFor(kind)?.relativePath }
        .map(imageResolver)
        .firstOrNull { it.exists() && it.isFile }

    return NearbyReportUi(
        reportId = report.id,
        title = report.findingTitle.ifBlank {
            report.criteria.ifBlank { report.blockCode }
        },
        dateLabel = report.reportDate.toDisplayDate(),
        distanceMeters = distanceMeters,
        thumbnailFile = thumbnailFile,
        latitude = report.latitude,
        longitude = report.longitude,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NearbyReportsPopup(
    nearbyReports: List<NearbyReportUi>,
    onReportClick: (NearbyReportUi) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState { nearbyReports.size }

    LaunchedEffect(nearbyReports.size) {
        val maxPage = (nearbyReports.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > maxPage) {
            pagerState.scrollToPage(maxPage)
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = FieldSurface.copy(alpha = 0.92f),
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        NearbyReportCard(
                            item = nearbyReports[page],
                            onClick = { onReportClick(nearbyReports[page]) },
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tutup popup temuan terdekat",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.74f),
                    )
                }
            }
        }

        if (nearbyReports.size > 1) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 42.dp),
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f),
            ) {
                Text(
                    text = "${pagerState.currentPage + 1}/${nearbyReports.size}",
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun NearbyReportCard(
    item: NearbyReportUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 72.dp, height = 58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center,
        ) {
            if (item.thumbnailFile != null) {
                AsyncImage(
                    model = item.thumbnailFile,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.dateLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Jarak ${item.distanceMeters} m",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun ReportStatus.toFilterLabel(): String = when (this) {
    ReportStatus.OPEN -> "Open"
    ReportStatus.PROGRESS -> "Open"
    ReportStatus.CLOSE -> "Close"
}

@Composable
private fun MapFilterButton(
    label: String,
    selected: Boolean,
    containerColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val backgroundColor = if (selected) {
        containerColor
    } else {
        androidx.compose.ui.graphics.Color.Transparent
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        containerColor.copy(alpha = 0.82f)
    }

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = backgroundColor,
        contentColor = contentColor,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 6.dp else 10.dp,
                    vertical = if (compact) 8.dp else 9.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MapSelectedStatusCircle(
    selectedFilter: ReportStatus?,
    modifier: Modifier = Modifier,
) {
    val backgroundColor = when (selectedFilter) {
        null -> MaterialTheme.colorScheme.primary
        ReportStatus.CLOSE -> statusColor(ReportStatus.CLOSE)
        else -> statusColor(ReportStatus.OPEN)
    }
    val label = when (selectedFilter) {
        null -> "A"
        ReportStatus.CLOSE -> "C"
        else -> "O"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = backgroundColor,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

@Composable
private fun MapControlButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = FieldSurface.copy(alpha = 0.88f),
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(52.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
