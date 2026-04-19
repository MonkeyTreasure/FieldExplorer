package com.fieldexplorer.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.Report
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportPhoto
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.storage.writeReportCollageJpeg
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.FieldExplorerHeader
import com.fieldexplorer.util.toDisplayDate
import com.fieldexplorer.util.toExportFileStamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class GalleryTab {
    Pending,
    Complete,
}

private data class GalleryDownloadItem(
    val id: String,
    val exportName: String,
    val prepareFile: suspend (Context) -> File?,
)

private data class PreparedGalleryDownloadItem(
    val id: String,
    val exportName: String,
    val photoFile: File,
)

data class GalleryUiState(
    val pendingReports: List<ReportWithPhotos> = emptyList(),
    val completedReports: List<ReportWithPhotos> = emptyList(),
    val displayName: String = "",
)

class GalleryViewModel(container: AppContainer) : ViewModel() {
    private val reportFlows = combine(
        container.reportRepository.observePendingReports(),
        container.reportRepository.observeCompletedReports(),
    ) { pendingReports, completedReports ->
        pendingReports.sortedByDescending { it.report.createdAt } to
            completedReports
                .filter { it.report.status == ReportStatus.CLOSE }
                .sortedByDescending { it.report.createdAt }
    }

    val uiState: StateFlow<GalleryUiState> = combine(
        reportFlows,
        container.settingsRepository.userProfile,
    ) { reports, profile ->
        GalleryUiState(
            pendingReports = reports.first,
            completedReports = reports.second,
            displayName = profile.displayName,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GalleryUiState(),
    )
}

@Composable
fun GalleryScreen(
    container: AppContainer,
    selectionPhotoKind: PhotoKind? = null,
    onOpenPendingReport: (String) -> Unit,
    onSelectPendingPhoto: (String, PhotoKind) -> Unit = { _, _ -> },
) {
    val viewModel: GalleryViewModel = viewModel(
        factory = SimpleViewModelFactory { GalleryViewModel(container) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val showCompleteTab = selectionPhotoKind == null
    var selectedPendingIndex by remember { mutableIntStateOf(-1) }
    var selectedTab by remember(showCompleteTab) { mutableStateOf(GalleryTab.Pending) }
    val selectionEnabled = showCompleteTab && selectedTab == GalleryTab.Complete
    var isSelectionMode by remember(showCompleteTab) { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var pendingPermissionDownloadItems by remember { mutableStateOf<List<GalleryDownloadItem>>(emptyList()) }
    val selectedDownloads = remember { mutableStateMapOf<String, GalleryDownloadItem>() }

    fun resetSelection(keepMode: Boolean = false) {
        selectedDownloads.clear()
        if (!keepMode) {
            isSelectionMode = false
        }
    }

    fun toggleSelection(item: GalleryDownloadItem) {
        if (selectedDownloads.containsKey(item.id)) {
            selectedDownloads.remove(item.id)
        } else {
            selectedDownloads[item.id] = item
        }
    }

    fun performDownload(items: List<GalleryDownloadItem>) {
        if (items.isEmpty() || isDownloading) return
        scope.launch {
            isDownloading = true
            runCatching {
                val preparedItems = prepareGalleryDownloadItems(context, items)
                downloadGalleryPhotos(context, preparedItems)
            }.onSuccess { savedCount ->
                Toast.makeText(
                    context,
                    if (savedCount > 0) "$savedCount foto berhasil diunduh." else "Tidak ada foto yang bisa diunduh.",
                    Toast.LENGTH_SHORT,
                ).show()
                resetSelection()
            }.onFailure {
                Toast.makeText(context, "Unduh foto gagal. Coba lagi.", Toast.LENGTH_SHORT).show()
            }
            isDownloading = false
        }
    }

    fun shareSelected(items: List<GalleryDownloadItem>) {
        if (items.isEmpty() || isDownloading) {
            if (items.isEmpty()) {
                Toast.makeText(context, "Pilih temuan terlebih dahulu.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        scope.launch {
            isDownloading = true
            runCatching {
                val preparedItems = prepareGalleryDownloadItems(context, items)
                shareGalleryPhotos(context, preparedItems)
            }.onSuccess {
                resetSelection()
            }.onFailure {
                Toast.makeText(context, "Bagikan foto gagal. Coba lagi.", Toast.LENGTH_SHORT).show()
            }
            isDownloading = false
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pendingItems = pendingPermissionDownloadItems
        pendingPermissionDownloadItems = emptyList()
        if (granted) {
            performDownload(pendingItems)
        } else {
            Toast.makeText(context, "Izin penyimpanan diperlukan untuk unduh foto.", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestDownload(items: List<GalleryDownloadItem>) {
        if (items.isEmpty()) {
            Toast.makeText(context, "Pilih temuan terlebih dahulu.", Toast.LENGTH_SHORT).show()
            return
        }
        if (
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingPermissionDownloadItems = items
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            performDownload(items)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FieldExplorerHeader(displayName = uiState.displayName)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Galeri", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (selectionEnabled && isSelectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isSelectionMode) "${selectedDownloads.size} temuan dipilih" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSelectionMode) {
                            TextButton(
                                onClick = { resetSelection() },
                                enabled = !isDownloading,
                            ) {
                                Text("Batal")
                            }
                            TextButton(
                                onClick = { shareSelected(selectedDownloads.values.toList()) },
                                enabled = selectedDownloads.isNotEmpty() && !isDownloading,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share")
                            }
                            TextButton(
                                onClick = { requestDownload(selectedDownloads.values.toList()) },
                                enabled = selectedDownloads.isNotEmpty() && !isDownloading,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isDownloading) "Mengunduh..." else "Unduh")
                            }
                        }
                    }
                }
            }
        }

        if (showCompleteTab) {
            TabRow(selectedTabIndex = if (selectedTab == GalleryTab.Pending) 0 else 1) {
                Tab(
                    selected = selectedTab == GalleryTab.Pending,
                    onClick = {
                        selectedTab = GalleryTab.Pending
                        resetSelection()
                    },
                    text = { Text("Pending") },
                )
                Tab(
                    selected = selectedTab == GalleryTab.Complete,
                    onClick = {
                        selectedTab = GalleryTab.Complete
                        resetSelection()
                    },
                    text = { Text("Complete") },
                )
            }
        }

        if (!showCompleteTab || selectedTab == GalleryTab.Pending) {
            if (uiState.pendingReports.isEmpty()) {
                GalleryEmptyState(
                    message = "Belum ada foto pending di galeri aplikasi.",
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(uiState.pendingReports, key = { _, item -> item.report.id }) { index, item ->
                        val downloadItem = item.resolveGalleryDownloadItem(
                            imageResolver = container.photoStorageService::resolveRelativePath,
                            PhotoKind.BEFORE_MAIN,
                        )
                        PendingGalleryCard(
                            report = item,
                            imageResolver = container.photoStorageService::resolveRelativePath,
                            selectionEnabled = selectionEnabled,
                            selectionMode = isSelectionMode,
                            selected = downloadItem?.id in selectedDownloads,
                            onClick = {
                                if (selectionPhotoKind != null) {
                                    onSelectPendingPhoto(item.report.id, selectionPhotoKind)
                                } else if (isSelectionMode) {
                                    downloadItem?.let(::toggleSelection)
                                } else {
                                    selectedPendingIndex = index
                                }
                            },
                            onLongClick = {
                                if (!selectionEnabled) return@PendingGalleryCard
                                selectedPendingIndex = -1
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                }
                                downloadItem?.let(::toggleSelection)
                            },
                        )
                    }
                }
            }
        } else {
            if (uiState.completedReports.isEmpty()) {
                GalleryEmptyState(
                    message = "Belum ada laporan complete untuk ditampilkan.",
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.completedReports, key = { it.report.id }) { report ->
                        CompleteGalleryCard(
                            report = report,
                            imageResolver = container.photoStorageService::resolveRelativePath,
                            selectionEnabled = selectionEnabled,
                            selectionMode = isSelectionMode,
                            selectedIds = selectedDownloads.keys,
                            onClick = { item ->
                                if (isSelectionMode && item != null) {
                                    toggleSelection(item)
                                }
                            },
                            onLongClick = { item ->
                                if (!selectionEnabled) return@CompleteGalleryCard
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                }
                                item?.let(::toggleSelection)
                            },
                        )
                    }
                }
            }
        }
    }

    if (selectedPendingIndex in uiState.pendingReports.indices) {
        GalleryPreviewDialog(
            reports = uiState.pendingReports,
            initialIndex = selectedPendingIndex,
            imageResolver = container.photoStorageService::resolveRelativePath,
            onDismiss = { selectedPendingIndex = -1 },
            onOpenReport = { reportId ->
                selectedPendingIndex = -1
                if (selectionPhotoKind != null) {
                    onSelectPendingPhoto(reportId, selectionPhotoKind)
                } else {
                    onOpenPendingReport(reportId)
                }
            },
        )
    }
}

@Composable
private fun GalleryEmptyState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PendingGalleryCard(
    report: ReportWithPhotos,
    imageResolver: (String) -> java.io.File,
    selectionEnabled: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val beforeMain = report.photoFor(PhotoKind.BEFORE_MAIN)?.relativePath?.let(imageResolver)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (selectionEnabled) onLongClick else null,
            )
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                },
            ),
    ) {
        AsyncImage(
            model = beforeMain,
            contentDescription = "Pending photo",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        SelectionBadge(
            visible = selectionMode,
            selected = selected,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompleteGalleryCard(
    report: ReportWithPhotos,
    imageResolver: (String) -> java.io.File,
    selectionEnabled: Boolean,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onClick: (GalleryDownloadItem?) -> Unit,
    onLongClick: (GalleryDownloadItem?) -> Unit,
) {
    val category = report.report.criteria.takeIf { it.isNotBlank() }
        ?: report.report.findingTitle.takeIf { it.isNotBlank() }
        ?: report.report.blockCode
    val findingDate = report.report.reportDate.toDisplayDate()
    val beforeFile = report.resolveGalleryPhotoFile(
        imageResolver = imageResolver,
        PhotoKind.BEFORE_MAIN,
        PhotoKind.BEFORE_DETAIL,
    )
    val afterFile = report.resolveGalleryPhotoFile(
        imageResolver = imageResolver,
        PhotoKind.AFTER_MAIN,
        PhotoKind.AFTER_DETAIL,
    )
    val collageItem = report.resolveCompleteGalleryDownloadItem(imageResolver)
    val selected = collageItem?.id in selectedIds

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .combinedClickable(
                enabled = collageItem != null,
                onClick = { onClick(collageItem) },
                onLongClick = if (selectionEnabled) {
                    { onLongClick(collageItem) }
                } else {
                    null
                },
            ),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CompleteGalleryPhotoPane(
                        file = beforeFile,
                        label = "SEBELUM",
                        modifier = Modifier.weight(1f),
                    )
                    CompleteGalleryPhotoPane(
                        file = afterFile,
                        label = "SESUDAH",
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = category,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = findingDate,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            SelectionBadge(
                visible = selectionMode,
                selected = selected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp),
            )
        }
    }
}

@Composable
private fun CompleteGalleryPhotoPane(
    file: java.io.File?,
    label: String,
    modifier: Modifier = Modifier,
) {
    val hasPhoto = file?.exists() == true && file.isFile

    Box(
        modifier = modifier
            .aspectRatio(4f / 3f)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)),
    ) {
        if (hasPhoto) {
            AsyncImage(
                model = file,
                contentDescription = "$label photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Belum ada foto",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.56f),
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SelectionBadge(
    visible: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.56f),
    ) {
        Icon(
            imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier.padding(6.dp),
        )
    }
}

private fun ReportWithPhotos.resolveGalleryDownloadItem(
    imageResolver: (String) -> java.io.File,
    vararg kinds: PhotoKind,
): GalleryDownloadItem? = kinds
    .asSequence()
    .mapNotNull { kind -> photoFor(kind) }
    .mapNotNull { photo -> photo.toSinglePhotoDownloadItem(report, imageResolver) }
    .firstOrNull()

private fun ReportWithPhotos.resolveGalleryPhotoFile(
    imageResolver: (String) -> java.io.File,
    vararg kinds: PhotoKind,
): File? = kinds
    .asSequence()
    .mapNotNull { kind -> photoFor(kind)?.relativePath }
    .map(imageResolver)
    .firstOrNull { it.exists() && it.isFile }

private fun ReportWithPhotos.resolveCompleteGalleryDownloadItem(
    imageResolver: (String) -> File,
): GalleryDownloadItem? {
    val beforeFile = resolveGalleryPhotoFile(
        imageResolver,
        PhotoKind.BEFORE_MAIN,
        PhotoKind.BEFORE_DETAIL,
    )
    val afterFile = resolveGalleryPhotoFile(
        imageResolver,
        PhotoKind.AFTER_MAIN,
        PhotoKind.AFTER_DETAIL,
    )
    if (beforeFile == null && afterFile == null) return null

    val findingSummary = report.findingTitle.takeIf { it.isNotBlank() }
        ?: report.criteria.takeIf { it.isNotBlank() }
        ?: report.blockCode
    val blockPart = report.blockCode.ifBlank { report.id }.toFileSafeToken()
    val exportName = "field-explorer_${blockPart}_complete_${report.reportDate.toString().replace("-", "")}.jpg"

    return GalleryDownloadItem(
        id = "complete-${report.id}",
        exportName = exportName,
        prepareFile = { context ->
            createCompleteGalleryCollageFile(
                context = context,
                cacheKey = report.id,
                beforeFile = beforeFile,
                afterFile = afterFile,
                findingSummary = findingSummary,
                findingDate = report.reportDate.toDisplayDate(),
            )
        },
    )
}

private fun ReportPhoto.toSinglePhotoDownloadItem(
    report: Report,
    imageResolver: (String) -> File,
): GalleryDownloadItem? {
    val file = imageResolver(relativePath)
    if (!file.exists() || !file.isFile) return null

    val blockPart = report.blockCode.ifBlank { report.id }.toFileSafeToken()
    val extension = file.extension.ifBlank { "jpg" }
    val exportName = "field-explorer_${blockPart}_${kind.name.lowercase()}_${capturedAt.toExportFileStamp()}.$extension"
    return GalleryDownloadItem(
        id = relativePath,
        exportName = exportName,
        prepareFile = { file },
    )
}

private suspend fun createCompleteGalleryCollageFile(
    context: Context,
    cacheKey: String,
    beforeFile: File?,
    afterFile: File?,
    findingSummary: String,
    findingDate: String,
): File? = withContext(Dispatchers.IO) {
    val resolvedBefore = beforeFile?.takeIf { it.exists() && it.isFile }
    val resolvedAfter = afterFile?.takeIf { it.exists() && it.isFile }
    if (resolvedBefore == null && resolvedAfter == null) return@withContext null

    val cacheDirectory = File(context.cacheDir, "gallery_complete_collages").apply {
        mkdirs()
    }
    val outputFile = cacheDirectory.resolve("$cacheKey.jpg")
    outputFile.outputStream().use { outputStream ->
        writeReportCollageJpeg(
            beforeFile = resolvedBefore,
            afterFile = resolvedAfter,
            findingSummary = findingSummary,
            findingDate = findingDate,
            outputStream = outputStream,
        )
    }
    outputFile
}

private fun String.toFileSafeToken(): String =
    lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifBlank { "foto" }

private suspend fun prepareGalleryDownloadItems(
    context: Context,
    items: List<GalleryDownloadItem>,
): List<PreparedGalleryDownloadItem> = withContext(Dispatchers.IO) {
    items
        .distinctBy { it.id }
        .mapNotNull { item ->
            item.prepareFile(context)
                ?.takeIf { it.exists() && it.isFile }
                ?.let { file ->
                    PreparedGalleryDownloadItem(
                        id = item.id,
                        exportName = item.exportName,
                        photoFile = file,
                    )
                }
        }
}

private fun shareGalleryPhotos(
    context: Context,
    items: List<PreparedGalleryDownloadItem>,
) {
    val shareItems = items
        .distinctBy { it.id }
        .mapNotNull { item ->
            item.photoFile.takeIf { it.exists() && it.isFile }?.let { file ->
                file to FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
            }
        }

    require(shareItems.isNotEmpty()) { "No photo available to share." }

    val uris = ArrayList<Uri>(shareItems.map { it.second })
    val clipData = ClipData.newUri(context.contentResolver, "Field Explorer photos", uris.first()).apply {
        uris.drop(1).forEach { uri ->
            addItem(ClipData.Item(uri))
        }
    }

    val shareIntent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = shareItems.first().first.toMimeType()
            putExtra(Intent.EXTRA_STREAM, uris.first())
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
    }.apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        this.clipData = clipData
    }

    val chooserIntent = Intent.createChooser(shareIntent, "Bagikan foto").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooserIntent)
}

private suspend fun downloadGalleryPhotos(
    context: Context,
    items: List<PreparedGalleryDownloadItem>,
): Int = withContext(Dispatchers.IO) {
    var downloadedCount = 0
    val resolver = context.contentResolver

    items.distinctBy { it.id }.forEach { item ->
        if (!item.photoFile.exists() || !item.photoFile.isFile) return@forEach
        val mimeType = item.photoFile.toMimeType()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, item.exportName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Field Explorer")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@forEach
            runCatching {
                resolver.openOutputStream(uri)?.use { output ->
                    item.photoFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to open destination stream.")
                ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }.also { readyValues ->
                    resolver.update(uri, readyValues, null, null)
                }
                downloadedCount += 1
            }.onFailure {
                resolver.delete(uri, null, null)
            }
        } else {
            val directory = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Field Explorer",
            ).apply { mkdirs() }
            val targetFile = directory.resolve(item.exportName).ensureUniqueFile()
            targetFile.outputStream().use { output ->
                item.photoFile.inputStream().use { input ->
                    input.copyTo(output)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(mimeType),
                null,
            )
            downloadedCount += 1
        }
    }

    downloadedCount
}

private fun File.ensureUniqueFile(): File {
    if (!exists()) return this
    val baseName = nameWithoutExtension
    val ext = extension
    val parentDirectory = requireNotNull(parentFile) { "Target download directory is missing." }
    var index = 1
    while (true) {
        val candidate = parentDirectory.resolve(
            buildString {
                append(baseName)
                append("-")
                append(index)
                if (ext.isNotBlank()) {
                    append(".")
                    append(ext)
                }
            },
        )
        if (!candidate.exists()) return candidate
        index += 1
    }
}

private fun File.toMimeType(): String = when (extension.lowercase()) {
    "png" -> "image/png"
    "webp" -> "image/webp"
    else -> "image/jpeg"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryPreviewDialog(
    reports: List<ReportWithPhotos>,
    initialIndex: Int,
    imageResolver: (String) -> java.io.File,
    onDismiss: () -> Unit,
    onOpenReport: (String) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialIndex) { reports.size }
    LaunchedEffect(initialIndex) {
        pagerState.scrollToPage(initialIndex)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.95f)),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val report = reports[page]
                val file = report.photoFor(PhotoKind.BEFORE_MAIN)?.relativePath?.let(imageResolver)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onOpenReport(report.report.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = file,
                        contentDescription = "Preview ${report.report.id}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
            ) {
                Icon(Icons.Default.Close, contentDescription = "Tutup preview")
            }
        }
    }
}
