package com.fieldexplorer.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.domain.model.matchesFilter
import com.fieldexplorer.domain.model.selectableReportStatuses
import com.fieldexplorer.domain.model.toEffectiveStatus
import com.fieldexplorer.domain.repository.LocationService
import com.fieldexplorer.domain.repository.ReportRepository
import com.fieldexplorer.domain.repository.SettingsRepository
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.FieldExplorerHeader
import com.fieldexplorer.ui.components.FieldExplorerSearchBar
import com.fieldexplorer.ui.components.MAP_STYLE_SATELLITE
import com.fieldexplorer.ui.components.MAP_STYLE_STREET
import com.fieldexplorer.ui.components.MapCameraRequest
import com.fieldexplorer.ui.components.ReportsMapLibreView
import com.fieldexplorer.ui.components.StatusChip
import com.fieldexplorer.ui.components.defaultMapCameraRequest
import com.fieldexplorer.ui.components.locationCameraRequest
import com.fieldexplorer.ui.components.reportCameraRequest
import com.fieldexplorer.ui.components.statusColor
import com.fieldexplorer.ui.theme.FieldSurface
import com.fieldexplorer.util.JakartaFallback
import com.fieldexplorer.util.toDisplayDate
import com.fieldexplorer.util.toDisplayDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class HomeUiState(
    val reports: List<ReportWithPhotos> = emptyList(),
    val selectedFilter: ReportStatus? = null,
    val selectedReport: ReportWithPhotos? = null,
    val currentLocation: Pair<Double, Double> = JakartaFallback,
    val searchQuery: String = "",
    val displayName: String = "",
)

class HomeViewModel(
    private val reportRepository: ReportRepository,
    private val locationService: LocationService,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val filter = MutableStateFlow<ReportStatus?>(null)
    private val selectedId = MutableStateFlow<String?>(null)
    private val currentLocation = MutableStateFlow(JakartaFallback)
    private val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<HomeUiState> = combine(
        combine(
            reportRepository.observeCompletedReports(),
            filter,
            selectedId,
            currentLocation,
            searchQuery,
        ) { reports, activeFilter, selectedReportId, location, query ->
            val filtered = activeFilter?.let { status ->
                reports.filter { it.report.status.matchesFilter(status) }
            } ?: reports
            val searchFiltered = query.trim().takeIf { it.isNotBlank() }?.let { search ->
                filtered.filter { report ->
                    report.report.blockCode.contains(search, ignoreCase = true) ||
                        report.report.findingTitle.contains(search, ignoreCase = true) ||
                        report.report.inspectorName.contains(search, ignoreCase = true) ||
                        report.report.id.contains(search, ignoreCase = true) ||
                        "${report.report.latitude}, ${report.report.longitude}".contains(search, ignoreCase = true)
                }
            } ?: filtered
            HomeUiState(
                reports = searchFiltered,
                selectedFilter = activeFilter,
                selectedReport = searchFiltered.firstOrNull { it.report.id == selectedReportId }
                    ?: reports.firstOrNull { it.report.id == selectedReportId },
                currentLocation = location,
                searchQuery = query,
            )
        },
        settingsRepository.userProfile,
    ) { baseState, profile ->
        baseState.copy(displayName = profile.displayName)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    init {
        viewModelScope.launch {
            refreshLocation()
        }
    }

    fun onFilterSelected(status: ReportStatus?) {
        filter.value = status
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun onReportSelected(reportId: String?) {
        selectedId.value = reportId
    }

    fun updateStatus(reportId: String, status: ReportStatus) {
        viewModelScope.launch {
            reportRepository.updateReportStatus(reportId, status)
        }
    }

    fun refreshLocation() {
        viewModelScope.launch {
            currentLocation.value = locationService.getLastKnownLocation() ?: JakartaFallback
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    container: AppContainer,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = SimpleViewModelFactory {
            HomeViewModel(
                reportRepository = container.reportRepository,
                locationService = container.locationService,
                settingsRepository = container.settingsRepository,
            )
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var satelliteMode by remember { mutableStateOf(true) }
    var filterExpanded by remember { mutableStateOf(false) }
    var cameraSequence by remember { mutableStateOf(0L) }
    var mapCameraRequest by remember { mutableStateOf<MapCameraRequest?>(null) }
    var pendingLocationCenter by remember { mutableStateOf(false) }
    var zoomInClicks by remember { mutableStateOf(0) }
    var zoomOutClicks by remember { mutableStateOf(0) }
    val permissionGranted = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        permissionGranted.value = granted
        if (granted) {
            pendingLocationCenter = true
            viewModel.refreshLocation()
        }
    }

    LaunchedEffect(uiState.currentLocation, uiState.reports.size) {
        if (pendingLocationCenter || uiState.selectedReport != null) return@LaunchedEffect
        cameraSequence += 1
        mapCameraRequest = defaultMapCameraRequest(
            reports = uiState.reports,
            currentLocation = uiState.currentLocation,
            sequence = cameraSequence,
        )
    }

    LaunchedEffect(uiState.currentLocation, pendingLocationCenter) {
        if (!pendingLocationCenter) return@LaunchedEffect
        cameraSequence += 1
        mapCameraRequest = locationCameraRequest(
            currentLocation = uiState.currentLocation,
            sequence = cameraSequence,
        )
        pendingLocationCenter = false
    }

    fun centerOnReport(report: ReportWithPhotos) {
        viewModel.onReportSelected(report.report.id)
        cameraSequence += 1
        mapCameraRequest = reportCameraRequest(
            report = report,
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
            showUserLocation = permissionGranted.value,
            zoomInClicks = zoomInClicks,
            zoomOutClicks = zoomOutClicks,
            onReportSelected = viewModel::onReportSelected,
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            FieldExplorerHeader(displayName = uiState.displayName)

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Spacer(modifier = Modifier.height(18.dp))

                FieldExplorerSearchBar(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = "Cari blok, temuan, inspector...",
                    modifier = Modifier.fillMaxWidth(),
                )

                if (uiState.searchQuery.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = FieldSurface.copy(alpha = 0.96f),
                        tonalElevation = 6.dp,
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
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                        StatusChip(status = report.report.status)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Spacer(modifier = Modifier.width(52.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (uiState.selectedFilter == null) {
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
                            text = uiState.selectedFilter?.toFilterLabel() ?: "All",
                            color = if (uiState.selectedFilter == null) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = if (uiState.selectedFilter == null) {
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
                                viewModel.onFilterSelected(status)
                            },
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = FieldSurface.copy(alpha = 0.92f),
                ) {
                    Column {
                        IconButton(onClick = {
                            zoomInClicks += 1
                        }) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom in")
                        }
                        IconButton(onClick = {
                            zoomOutClicks += 1
                        }) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                        }
                    }
                }
                IconButton(
                    onClick = {
                        if (permissionGranted.value) {
                            pendingLocationCenter = true
                            viewModel.refreshLocation()
                        } else {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(FieldSurface.copy(alpha = 0.92f)),
                ) {
                    Icon(Icons.Default.LocationSearching, contentDescription = "My location", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(
                    onClick = { satelliteMode = !satelliteMode },
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(FieldSurface.copy(alpha = 0.92f)),
                ) {
                    Icon(
                        Icons.Default.Layers,
                        contentDescription = "Gaya peta",
                        tint = if (satelliteMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

    }

    uiState.selectedReport?.let { report ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.onReportSelected(null) },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(report.report.blockCode, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${report.report.findingTitle} • ${report.report.reportDate.toDisplayDate()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PreviewImage(
                        file = report.photos.firstOrNull()
                            ?.relativePath
                            ?.takeIf { it.isNotBlank() }
                            ?.let(container.photoStorageService::resolveRelativePath),
                        modifier = Modifier.weight(1f),
                    )
                    PreviewImage(
                        file = report.photos.getOrNull(1)
                            ?.relativePath
                            ?.takeIf { it.isNotBlank() }
                            ?.let(container.photoStorageService::resolveRelativePath),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text("Action Plan", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(report.report.actionPlan, style = MaterialTheme.typography.bodyLarge)
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private fun ReportStatus.toFilterLabel(): String = when (this) {
    ReportStatus.OPEN -> "Open"
    ReportStatus.PROGRESS -> "Open"
    ReportStatus.CLOSE -> "Close"
}

@Composable
private fun PreviewImage(
    file: File?,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
    ) {
        if (file != null && file.exists() && file.isFile) {
            AsyncImage(
                model = file,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
            )
        }
    }
}
