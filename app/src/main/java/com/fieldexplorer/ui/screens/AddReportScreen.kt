package com.fieldexplorer.ui.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.CaptureStatus
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.ReportDraft
import com.fieldexplorer.domain.model.ReportPhotoDraft
import com.fieldexplorer.domain.repository.DatasetRepository
import com.fieldexplorer.domain.repository.PhotoStorageService
import com.fieldexplorer.domain.repository.ReportRepository
import com.fieldexplorer.domain.repository.SettingsRepository
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.bringIntoViewOnFocus
import com.fieldexplorer.ui.components.FieldExplorerHeader
import com.fieldexplorer.util.toDisplayDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val beforePhotoFieldKinds = listOf(PhotoKind.BEFORE_MAIN, PhotoKind.BEFORE_DETAIL)
private val afterPhotoFieldKinds = listOf(PhotoKind.AFTER_MAIN, PhotoKind.AFTER_DETAIL)

private data class AddPhotoStackItem(
    val kind: PhotoKind,
    val file: File,
)

data class AddReportUiState(
    val draftId: String = UUID.randomUUID().toString(),
    val editingReportId: String? = null,
    val blockCode: String = "",
    val blockOptions: List<String> = emptyList(),
    val criteria: String = "",
    val findingTitle: String = "",
    val actionPlan: String = "",
    val reportDate: LocalDate? = null,
    val coordinates: Pair<Double, Double>? = null,
    val inspectorName: String = "",
    val inspectorJobTitle: String = "",
    val photoPaths: Map<PhotoKind, String> = emptyMap(),
    val photoSources: Map<PhotoKind, PhotoSource> = emptyMap(),
    val isReadingPhotoMetadata: Boolean = false,
    val isLoadingReport: Boolean = false,
    val dateSourceLabel: String? = null,
    val coordinateSourceLabel: String? = null,
    val showManualDatePicker: Boolean = false,
    val showBlockPicker: Boolean = false,
    val saveCompleteCount: Int = 0,
    val lastSubmissionWasEdit: Boolean = false,
) {
    val isEditMode: Boolean
        get() = editingReportId != null

    val canSave: Boolean
        get() = !isReadingPhotoMetadata &&
            !isLoadingReport &&
            (blockOptions.isEmpty() || blockCode.isNotBlank()) &&
            criteria.isNotBlank() &&
            findingTitle.isNotBlank() &&
            reportDate != null &&
            coordinates != null
}

class AddReportViewModel(
    private val reportRepository: ReportRepository,
    private val settingsRepository: SettingsRepository,
    private val datasetRepository: DatasetRepository,
    private val photoStorageService: PhotoStorageService,
    private val editingReportId: String? = null,
) : ViewModel() {
    companion object {
        private const val TAG = "AddReportViewModel"
    }

    private fun logDebug(message: String) {
        runCatching { Log.d(TAG, message) }
            .onFailure { println("$TAG: $message") }
    }

    private fun logError(message: String, error: Throwable) {
        runCatching { Log.e(TAG, message, error) }
            .onFailure {
                println("$TAG ERROR: $message")
                error.printStackTrace()
            }
    }

    private val state = MutableStateFlow(AddReportUiState())
    val uiState: StateFlow<AddReportUiState> = state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AddReportUiState(),
    )

    init {
        viewModelScope.launch {
            settingsRepository.userProfile.collect { profile ->
                val current = state.value
                state.value = current.copy(
                    inspectorName = if (current.editingReportId != null && current.inspectorName.isNotBlank()) {
                        current.inspectorName
                    } else {
                        profile.displayName
                    },
                    inspectorJobTitle = profile.jobTitle,
                )
            }
        }
        viewModelScope.launch {
            datasetRepository.observeBlockOptions().collect { blockOptions ->
                state.value = state.value.copy(blockOptions = blockOptions)
            }
        }
        state.value = state.value.copy(isLoadingReport = editingReportId != null)
        editingReportId?.let { reportId ->
            viewModelScope.launch {
                loadReportForEditing(reportId)
            }
        }
    }

    fun updateBlockCode(value: String) {
        state.value = state.value.copy(blockCode = value)
    }

    fun updateCriteria(value: String) {
        state.value = state.value.copy(criteria = value)
    }

    fun updateFindingTitle(value: String) {
        state.value = state.value.copy(findingTitle = value)
    }

    fun updateActionPlan(value: String) {
        state.value = state.value.copy(actionPlan = value)
    }

    fun openManualDatePicker() {
        state.value = state.value.copy(showManualDatePicker = true)
    }

    fun dismissManualDatePicker() {
        state.value = state.value.copy(showManualDatePicker = false)
    }

    fun setManualReportDate(date: LocalDate) {
        state.value = state.value.copy(
            reportDate = date,
            dateSourceLabel = "Sumber: Manual",
            showManualDatePicker = false,
        )
    }

    fun openBlockPicker() {
        if (state.value.blockOptions.isNotEmpty()) {
            state.value = state.value.copy(showBlockPicker = true)
        }
    }

    fun dismissBlockPicker() {
        state.value = state.value.copy(showBlockPicker = false)
    }

    fun importPendingGalleryPhoto(kind: PhotoKind, pendingReportId: String) {
        viewModelScope.launch {
            runCatching {
                val currentDraftId = state.value.draftId
                val pendingReport = requireNotNull(reportRepository.getReport(pendingReportId)) {
                    "Pending report $pendingReportId not found."
                }
                val sourcePhoto = requireNotNull(
                    pendingReport.photoFor(PhotoKind.BEFORE_MAIN)?.relativePath?.takeIf { it.isNotBlank() },
                ) {
                    "Pending report $pendingReportId does not have a source photo."
                }
                val targetRelativePath = photoStorageService.buildPhotoRelativePath(currentDraftId, kind)
                if (sourcePhoto != targetRelativePath) {
                    val targetFile = photoStorageService.resolveRelativePath(targetRelativePath).apply {
                        parentFile?.mkdirs()
                    }
                    photoStorageService.copyRelativeFileTo(sourcePhoto, targetFile)
                }
                if (pendingReportId != currentDraftId) {
                    reportRepository.deleteReport(pendingReportId)
                }
                ImportedPendingPhoto(
                    relativePath = targetRelativePath,
                    reportDate = pendingReport.report.reportDate,
                    coordinates = pendingReport.report.latitude to pendingReport.report.longitude,
                )
            }.onSuccess { imported ->
                onPhotoStored(kind, imported.relativePath, PhotoSource.IMPORT)
                if (kind.supportsMetadataAutofill()) {
                    applyImportedPhotoMetadata(imported.reportDate, imported.coordinates)
                }
            }.onFailure { error ->
                logError("importPendingGalleryPhoto failed for kind=$kind", error)
            }
        }
    }

    fun saveReport() {
        viewModelScope.launch {
            val current = state.value
            if (!current.canSave) return@launch
            val coordinates = current.coordinates ?: return@launch
            val reportDate = current.reportDate ?: return@launch
            val draft = ReportDraft(
                id = current.draftId,
                blockCode = current.blockCode.trim(),
                criteria = current.criteria.trim(),
                findingTitle = current.findingTitle.trim(),
                actionPlan = current.actionPlan.trim(),
                imagePath = current.photoPaths[PhotoKind.BEFORE_MAIN].orEmpty(),
                latitude = coordinates.first,
                longitude = coordinates.second,
                timestamp = Instant.now().toEpochMilli(),
                accuracy = 0f,
                captureStatus = CaptureStatus.COMPLETED,
                reportDate = reportDate,
                inspectorName = current.inspectorName,
                photos = current.photoPaths.map { (kind, path) ->
                    ReportPhotoDraft(
                        kind = kind,
                        relativePath = path,
                        source = current.photoSources[kind] ?: PhotoSource.GALLERY,
                        capturedAt = Instant.now(),
                    )
                },
            )
            if (current.isEditMode) {
                reportRepository.updateReport(draft)
            } else {
                reportRepository.createReport(draft)
            }
            state.value = AddReportUiState(
                inspectorName = current.inspectorName,
                inspectorJobTitle = current.inspectorJobTitle,
                saveCompleteCount = current.saveCompleteCount + 1,
                lastSubmissionWasEdit = current.isEditMode,
            )
        }
    }

    private suspend fun loadReportForEditing(reportId: String) {
        val report = reportRepository.getReport(reportId)
        state.value = if (report == null) {
            state.value.copy(
                editingReportId = reportId,
                draftId = reportId,
                isLoadingReport = false,
            )
        } else {
            AddReportUiState(
                draftId = report.report.id,
                editingReportId = report.report.id,
                blockCode = report.report.blockCode,
                blockOptions = state.value.blockOptions,
                criteria = report.report.criteria,
                findingTitle = report.report.findingTitle,
                actionPlan = report.report.actionPlan,
                reportDate = report.report.reportDate,
                coordinates = report.report.latitude to report.report.longitude,
                inspectorName = report.report.inspectorName,
                inspectorJobTitle = state.value.inspectorJobTitle,
                photoPaths = report.photos.associate { it.kind to it.relativePath },
                photoSources = report.photos.associate { it.kind to it.source },
                isLoadingReport = false,
            )
        }
    }

    internal fun onPhotoStored(
        kind: PhotoKind,
        relativePath: String,
        source: PhotoSource,
    ) {
        val previousState = state.value
        state.value = previousState.copy(
            photoPaths = state.value.photoPaths + (kind to relativePath),
            photoSources = state.value.photoSources + (kind to source),
        )
        logDebug(
            "onPhotoStored(kind=$kind, source=$source, relativePath=$relativePath, photoPaths=${state.value.photoPaths.keys})",
        )
    }

    private fun applyImportedPhotoMetadata(
        reportDate: LocalDate,
        coordinates: Pair<Double, Double>,
    ) {
        state.value = state.value.copy(
            reportDate = reportDate,
            coordinates = coordinates,
            dateSourceLabel = "Sumber: Galeri Aplikasi",
            coordinateSourceLabel = "Sumber: Galeri Aplikasi",
        )
    }

    private fun PhotoKind.supportsMetadataAutofill(): Boolean =
        this == PhotoKind.BEFORE_MAIN || this == PhotoKind.AFTER_MAIN
}

private data class ImportedPendingPhoto(
    val relativePath: String,
    val reportDate: LocalDate,
    val coordinates: Pair<Double, Double>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddReportScreen(
    container: AppContainer,
    reportId: String? = null,
    initialPhotoKind: PhotoKind? = null,
    selectedPendingReportId: String? = null,
    selectedPendingPhotoKind: PhotoKind? = null,
    onPendingSelectionConsumed: () -> Unit = {},
    onOpenGallery: (PhotoKind) -> Unit = {},
    onSaved: (Boolean) -> Unit,
) {
    val viewModel: AddReportViewModel = viewModel(
        factory = SimpleViewModelFactory {
            AddReportViewModel(
                reportRepository = container.reportRepository,
                settingsRepository = container.settingsRepository,
                datasetRepository = container.datasetRepository,
                photoStorageService = container.photoStorageService,
                editingReportId = reportId,
            )
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    var previewPhotoKind by remember { mutableStateOf<PhotoKind?>(null) }
    var pendingInitialPhotoKind by remember(reportId, initialPhotoKind) { mutableStateOf(initialPhotoKind) }
    var savePanelContentHeightPx by remember { mutableIntStateOf(0) }
    val criteriaFocusRequester = remember { FocusRequester() }
    val findingFocusRequester = remember { FocusRequester() }
    val actionPlanFocusRequester = remember { FocusRequester() }
    val hasMainPhoto = listOf(PhotoKind.BEFORE_MAIN, PhotoKind.AFTER_MAIN).any { kind ->
        uiState.photoPaths.containsKey(kind)
    }
    val hasImportedBlockDataset = uiState.blockOptions.isNotEmpty()
    val selectableBlockOptions = remember(uiState.blockOptions, uiState.blockCode) {
        buildList {
            if (uiState.blockCode.isNotBlank() && uiState.blockCode !in uiState.blockOptions) {
                add(uiState.blockCode)
            }
            addAll(uiState.blockOptions)
        }
    }
    val blockMissingFromActiveDataset =
        uiState.blockCode.isNotBlank() &&
            uiState.blockOptions.isNotEmpty() &&
            uiState.blockCode !in uiState.blockOptions
    val saveDisabledReason = when {
        uiState.isLoadingReport -> "Memuat data laporan..."
        uiState.isReadingPhotoMetadata -> "Memproses foto utama..."
        uiState.coordinates == null && hasMainPhoto ->
            "Koordinat belum tersedia. Pilih foto pending dari galeri aplikasi atau isi tanggal secara manual."
        uiState.reportDate == null || uiState.coordinates == null ->
            "Tanggal dan koordinat akan terisi dari galeri aplikasi atau dipilih manual."
        uiState.blockOptions.isNotEmpty() && uiState.blockCode.isBlank() -> "Blok Temuan wajib diisi."
        uiState.criteria.isBlank() -> "Kriteria wajib diisi."
        uiState.findingTitle.isBlank() -> "Temuan Dilapangan wajib diisi."
        else -> null
    }
    val photoFiles = remember(uiState.photoPaths) {
        uiState.photoPaths.mapValues { (_, path) -> container.photoStorageService.resolveRelativePath(path) }
    }
    val savePanelBottomPadding = with(density) { savePanelContentHeightPx.toDp() } + 24.dp

    fun onPhotoSlotTapped(kind: PhotoKind) {
        val file = photoFiles[kind]
        if (file != null && file.exists()) {
            previewPhotoKind = kind
        } else {
            onOpenGallery(kind)
        }
    }

    LaunchedEffect(uiState.saveCompleteCount) {
        if (uiState.saveCompleteCount > 0) {
            onSaved(uiState.lastSubmissionWasEdit)
        }
    }

    LaunchedEffect(uiState.isLoadingReport, pendingInitialPhotoKind) {
        if (!uiState.isLoadingReport && pendingInitialPhotoKind != null) {
            onOpenGallery(pendingInitialPhotoKind!!)
            pendingInitialPhotoKind = null
        }
    }

    LaunchedEffect(selectedPendingReportId, selectedPendingPhotoKind) {
        if (selectedPendingReportId != null && selectedPendingPhotoKind != null) {
            viewModel.importPendingGalleryPhoto(selectedPendingPhotoKind, selectedPendingReportId)
            onPendingSelectionConsumed()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            FieldExplorerHeader(displayName = uiState.inspectorName)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 16.dp,
                    end = 16.dp,
                    bottom = savePanelBottomPadding,
                ),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Tambah Laporan",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (uiState.isEditMode) "Mode edit temuan" else uiState.inspectorName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        PhotoSectionColumn(
                            title = "Foto Sebelum",
                            kinds = beforePhotoFieldKinds,
                            photoFiles = photoFiles,
                            modifier = Modifier.weight(1f),
                            onPhotoRequested = ::onPhotoSlotTapped,
                        )
                        PhotoSectionColumn(
                            title = "Foto Sesudah",
                            kinds = afterPhotoFieldKinds,
                            photoFiles = photoFiles,
                            modifier = Modifier.weight(1f),
                            onPhotoRequested = ::onPhotoSlotTapped,
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        InfoCard(
                            modifier = Modifier.weight(1f),
                            title = "Tanggal",
                            value = uiState.reportDate?.toDisplayDate() ?: "Belum terbaca",
                            sourceLabel = uiState.dateSourceLabel,
                            isPlaceholder = uiState.reportDate == null,
                            icon = {
                                androidx.compose.material3.Icon(Icons.Default.CalendarMonth, contentDescription = null)
                            },
                            onClick = viewModel::openManualDatePicker,
                        )
                        InfoCard(
                            modifier = Modifier.weight(1f),
                            title = "Koordinat",
                            value = uiState.coordinates?.let { "${it.first}, ${it.second}" } ?: "Belum terbaca",
                            sourceLabel = uiState.coordinateSourceLabel,
                            isPlaceholder = uiState.coordinates == null,
                            icon = {
                                androidx.compose.material3.Icon(Icons.Default.LocationOn, contentDescription = null)
                            },
                        )
                    }
                }
                if (hasImportedBlockDataset) {
                    item {
                        BlockSelectionStack(
                            selectedBlock = uiState.blockCode,
                            blocks = selectableBlockOptions,
                            blockMissingFromActiveDataset = blockMissingFromActiveDataset,
                            onBlockSelected = viewModel::updateBlockCode,
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = uiState.criteria,
                        onValueChange = viewModel::updateCriteria,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .focusRequester(criteriaFocusRequester),
                        label = { Text("Kriteria") },
                        placeholder = { Text("Standar atau acuan yang harus dipenuhi...") },
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { findingFocusRequester.requestFocus() },
                        ),
                    )
                }
                item {
                    OutlinedTextField(
                        value = uiState.findingTitle,
                        onValueChange = viewModel::updateFindingTitle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .focusRequester(findingFocusRequester),
                        label = { Text("Temuan Dilapangan") },
                        placeholder = { Text("Kondisi aktual singkat...") },
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { actionPlanFocusRequester.requestFocus() },
                        ),
                    )
                }
                item {
                    OutlinedTextField(
                        value = uiState.actionPlan,
                        onValueChange = viewModel::updateActionPlan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
                            .focusRequester(actionPlanFocusRequester),
                        label = { Text("Aktion Plan Temuan") },
                        placeholder = { Text("Langkah-langkah perbaikan atau pencegahan...") },
                        minLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Default,
                        ),
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter),
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { savePanelContentHeightPx = it.height }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    saveDisabledReason?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = viewModel::saveReport,
                        enabled = uiState.canSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                    ) {
                        Text(
                            if (uiState.isReadingPhotoMetadata) "Membaca Metadata Foto..."
                            else if (uiState.isEditMode) "Update Laporan" else "Simpan Laporan",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    previewPhotoKind?.let { kind ->
        photoFiles[kind]?.takeIf(File::exists)?.let { file ->
            PhotoPreviewDialog(
                title = when (kind) {
                    PhotoKind.BEFORE_MAIN -> "Foto Sebelum Utama"
                    PhotoKind.BEFORE_DETAIL -> "Foto Sebelum Detail"
                    PhotoKind.AFTER_MAIN -> "Foto Sesudah Utama"
                    PhotoKind.AFTER_DETAIL -> "Foto Sesudah Detail"
                },
                file = file,
                onDismiss = { previewPhotoKind = null },
                onReplaceFromGallery = {
                    previewPhotoKind = null
                    onOpenGallery(kind)
                },
            )
        } ?: run {
            previewPhotoKind = null
        }
    }

    if (uiState.showManualDatePicker) {
        val initialSelectedDateMillis = remember(uiState.reportDate) {
            uiState.reportDate?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialSelectedDateMillis,
        )
        Dialog(
            onDismissRequest = viewModel::dismissManualDatePicker,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(28.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Pilih Tanggal",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = viewModel::dismissManualDatePicker) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Tutup popup tanggal",
                            )
                        }
                    }
                    DatePicker(state = datePickerState)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = viewModel::dismissManualDatePicker) {
                            Text("Batal")
                        }
                        TextButton(
                            onClick = {
                                datePickerState.selectedDateMillis
                                    ?.let { millis ->
                                        Instant.ofEpochMilli(millis)
                                            .atZone(ZoneId.systemDefault())
                                            .toLocalDate()
                                    }
                                    ?.let(viewModel::setManualReportDate)
                            },
                            enabled = datePickerState.selectedDateMillis != null,
                        ) {
                            Text("Pilih")
                        }
                    }
                }
            }
        }
    }

}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PhotoSectionColumn(
    title: String,
    kinds: List<PhotoKind>,
    photoFiles: Map<PhotoKind, File>,
    modifier: Modifier = Modifier,
    onPhotoRequested: (PhotoKind) -> Unit,
) {
    val photos = remember(photoFiles) {
        kinds.mapNotNull { kind ->
            photoFiles[kind]
                ?.takeIf { it.exists() && it.isFile }
                ?.let { file -> AddPhotoStackItem(kind = kind, file = file) }
        }
    }
    val nextKind = remember(photoFiles) {
        kinds.firstOrNull { kind ->
            photoFiles[kind]?.exists() != true
        }
    }
    val pagerState = rememberPagerState { maxOf(photos.size, 1) }
    LaunchedEffect(photos.size) {
        val maxPage = (photos.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > maxPage) {
            pagerState.scrollToPage(maxPage)
        }
    }
    val currentVisibleKind = photos.getOrNull(pagerState.currentPage)?.kind
    val targetKind = nextKind ?: currentVisibleKind
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .then(
                    if (targetKind != null) {
                        Modifier.clickable { onPhotoRequested(targetKind) }
                    } else {
                        Modifier
                    },
                ),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (photos.isNotEmpty()) {
                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = photos.size > 1,
                    ) { page ->
                        AsyncImage(
                            model = photos[page].file,
                            contentDescription = "$title ${page + 1}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Pilih dari Galeri",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (photos.size > 1) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1}/${photos.size}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                if (nextKind != null && photos.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                    ) {
                        Text(
                            text = "+ Foto",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoPreviewDialog(
    title: String,
    file: File,
    onDismiss: () -> Unit,
    onReplaceFromGallery: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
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
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = onReplaceFromGallery,
                        ) {
                            Text("Pilih dari Galeri")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    sourceLabel: String? = null,
    isPlaceholder: Boolean = false,
    icon: @Composable () -> Unit,
    onClick: (() -> Unit)? = null,
) {
    Card(
        modifier = if (onClick != null) {
            modifier.clickable(onClick = onClick)
        } else {
            modifier
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(modifier = Modifier.padding(10.dp)) { icon() }
            }
            Column {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isPlaceholder) FontWeight.Medium else FontWeight.Bold,
                    color = if (isPlaceholder) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                sourceLabel?.let {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockSelectionStack(
    selectedBlock: String,
    blocks: List<String>,
    blockMissingFromActiveDataset: Boolean,
    onBlockSelected: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Blok Temuan",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (blockMissingFromActiveDataset) {
            Text(
                text = "Blok tersimpan tidak ada di dataset aktif. Pilih ulang dari daftar blok yang tersedia.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        blocks.chunked(5).forEach { rowBlocks ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowBlocks.forEach { block ->
                    BlockSelectionChip(
                        block = block,
                        selected = block == selectedBlock,
                        modifier = Modifier.weight(1f),
                        onClick = { onBlockSelected(block) },
                    )
                }
                repeat(5 - rowBlocks.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BlockSelectionChip(
    block: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = block,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}
