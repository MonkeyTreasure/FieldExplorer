package com.fieldexplorer.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.AppSettings
import com.fieldexplorer.domain.model.DatasetImport
import com.fieldexplorer.domain.model.UserProfile
import com.fieldexplorer.domain.repository.DatasetRepository
import com.fieldexplorer.domain.repository.ExportService
import com.fieldexplorer.domain.repository.ImportService
import com.fieldexplorer.domain.repository.SettingsRepository
import com.fieldexplorer.importexport.FIELD_EXPLORER_ARCHIVE_EXTENSION
import com.fieldexplorer.importexport.FIELD_EXPLORER_ARCHIVE_MIME_TYPE
import com.fieldexplorer.importexport.FIELD_EXPLORER_ARCHIVE_SHARE_MIME_TYPE
import com.fieldexplorer.importexport.FIELD_EXPLORER_IMPORT_MIME_TYPES
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.FieldExplorerHeader
import com.fieldexplorer.ui.theme.FieldBlue
import com.fieldexplorer.ui.theme.FieldSurfaceLow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class SettingsUiState(
    val profile: UserProfile = UserProfile("", ""),
    val settings: AppSettings = AppSettings(false),
    val imports: List<DatasetImport> = emptyList(),
    val statusMessage: String? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val datasetRepository: DatasetRepository,
    private val exportService: ExportService,
    private val importService: ImportService,
) : ViewModel() {
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.userProfile,
        settingsRepository.appSettings,
        datasetRepository.observeImports(),
        statusMessage,
    ) { profile, settings, imports, message ->
        SettingsUiState(
            profile = profile,
            settings = settings,
            imports = imports,
            statusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDarkMode(enabled)
        }
    }

    fun saveDisplayName(value: String) {
        viewModelScope.launch {
            runCatching {
                settingsRepository.setDisplayName(value.trim())
            }.onSuccess {
                statusMessage.value = "Display Name berhasil diperbarui."
            }.onFailure { error ->
                statusMessage.value = error.message ?: "Gagal menyimpan Display Name."
            }
        }
    }

    fun saveJobTitle(value: String) {
        viewModelScope.launch {
            runCatching {
                settingsRepository.setJobTitle(value.trim())
            }.onSuccess {
                statusMessage.value = "Jabatan berhasil diperbarui."
            }.onFailure { error ->
                statusMessage.value = error.message ?: "Gagal menyimpan Jabatan."
            }
        }
    }

    fun uploadDataset(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                datasetRepository.importDatasetFromUri(uri)
            }.onSuccess { result ->
                statusMessage.value = "Dataset ${result.originalFileName} berhasil dimuat. ${result.notes.orEmpty()}".trim()
            }.onFailure { error ->
                statusMessage.value = error.message ?: "Upload dataset gagal."
            }
        }
    }

    fun clearDataset() {
        viewModelScope.launch {
            runCatching {
                datasetRepository.clearImportedDataset()
            }.onSuccess {
                statusMessage.value = "Data blok berhasil dihapus."
            }.onFailure { error ->
                statusMessage.value = error.message ?: "Gagal menghapus data blok."
            }
        }
    }

    fun showStatusMessage(message: String) {
        statusMessage.value = message
    }

    suspend fun exportAll(uri: Uri, expectedFileName: String): Result<String> =
        runCatching {
            exportService.exportAllReports(uri)
            expectedFileName
        }.onSuccess {
            statusMessage.value = "Export selesai: $expectedFileName"
        }.onFailure { error ->
            statusMessage.value = error.message ?: "Export data temuan gagal."
        }

    fun importBundle(uri: Uri) {
        viewModelScope.launch {
            val count = importService.importArchive(uri)
            statusMessage.value = "Import selesai: $count laporan dipulihkan."
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: SettingsViewModel = viewModel(
        factory = SimpleViewModelFactory {
            SettingsViewModel(
                settingsRepository = container.settingsRepository,
                datasetRepository = container.datasetRepository,
                exportService = container.exportService,
                importService = container.importService,
            )
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var displayNameInput by rememberSaveable { mutableStateOf(uiState.profile.displayName) }
    var jobTitleInput by rememberSaveable { mutableStateOf(uiState.profile.jobTitle) }
    val focusManager = LocalFocusManager.current
    val displayNameFocusRequester = remember { FocusRequester() }
    val jobTitleFocusRequester = remember { FocusRequester() }
    var showDeleteDatasetDialog by remember { mutableStateOf(false) }
    val latestImport = uiState.imports.firstOrNull()
    val storageUsage by produceState(
        initialValue = StorageUsageSummary(),
        key1 = latestImport?.id,
        key2 = uiState.statusMessage,
    ) {
        value = withContext(Dispatchers.IO) {
            StorageUsageSummary.fromAppFiles(context.filesDir)
        }
    }

    LaunchedEffect(uiState.profile.displayName) {
        displayNameInput = uiState.profile.displayName
    }
    LaunchedEffect(uiState.profile.jobTitle) {
        jobTitleInput = uiState.profile.jobTitle
    }

    val datasetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.uploadDataset(uri)
    }
    val exportFileName = remember(uiState.profile.displayName) {
        buildExportFileName(uiState.profile.displayName)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBundle(uri)
    }
    val blockTemplateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    writeBlockTemplateCsv(context, uri)
                }.onSuccess {
                    viewModel.showStatusMessage("Template CSV blok berhasil disimpan.")
                }.onFailure { error ->
                    viewModel.showStatusMessage(error.message ?: "Gagal menyimpan template CSV blok.")
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FieldExplorerHeader(displayName = uiState.profile.displayName)

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Configure your workspace and profile",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                SectionTitle("USER PROFILE")
            }
            item {
                UserProfileCard(
                    displayName = displayNameInput,
                    jobTitle = jobTitleInput,
                    displayNameFocusRequester = displayNameFocusRequester,
                    jobTitleFocusRequester = jobTitleFocusRequester,
                    onDisplayNameChange = { displayNameInput = it },
                    onJobTitleChange = { jobTitleInput = it },
                    onDisplayNameCommit = { value ->
                        if (value.trim().isNotBlank() && value != uiState.profile.displayName) {
                            viewModel.saveDisplayName(value)
                        }
                    },
                    onJobTitleCommit = { value ->
                        if (value != uiState.profile.jobTitle) {
                            viewModel.saveJobTitle(value)
                        }
                    },
                    onDisplayNameImeAction = { jobTitleFocusRequester.requestFocus() },
                    onJobTitleImeAction = { focusManager.clearFocus() },
                )
            }
            item {
                SectionTitle("DATA MANAGEMENT")
            }
            item {
                DataManagementCard(
                    activeImport = latestImport,
                    storageUsage = storageUsage,
                    onUploadClick = { datasetLauncher.launch(arrayOf("*/*")) },
                    onDownloadTemplateClick = { blockTemplateLauncher.launch("field-explorer-template-blok.csv") },
                    onDeleteClick = { showDeleteDatasetDialog = true },
                )
            }
            item {
                SectionTitle("DATA ACTIONS")
            }
            item {
                SettingsAction(
                    icon = { Icon(Icons.Default.Share, contentDescription = null) },
                    title = "Export & Bagikan Data Temuan",
                    subtitle = "Buat file .fex lalu langsung buka WhatsApp, Bluetooth, SHAREit, dan app sharing lain",
                    onClick = {
                        scope.launch {
                            val shareUri = prepareShareArchiveUri(context, exportFileName)
                            viewModel.exportAll(shareUri, exportFileName)
                                .onSuccess { fileName ->
                                    context.startActivity(buildArchiveShareIntent(context, shareUri, fileName))
                                }
                        }
                    },
                )
            }
            item {
                SettingsAction(
                    icon = { Icon(Icons.Default.ImportExport, contentDescription = null) },
                    title = "Import Data Temuan",
                    subtitle = "Pulihkan laporan dari file .fex, termasuk file yang dibuka atau dibagikan dari WhatsApp",
                    onClick = { importLauncher.launch(FIELD_EXPLORER_IMPORT_MIME_TYPES) },
                )
            }
            item {
                SectionTitle("UTILITY")
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DarkMode, contentDescription = null)
                            Text("Dark Mode", fontWeight = FontWeight.SemiBold)
                        }
                        Switch(
                            checked = uiState.settings.darkMode,
                            onCheckedChange = viewModel::setDarkMode,
                        )
                    }
                }
            }
            uiState.statusMessage?.let { message ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Storage, contentDescription = null)
                            Text(message)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDatasetDialog && latestImport != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDatasetDialog = false },
            title = { Text("Hapus data blok?") },
            text = {
                Text("Dataset ${latestImport.originalFileName} dan seluruh pilihan blok aktif akan dihapus.")
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDatasetDialog = false }) {
                    Text("Batal")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDatasetDialog = false
                        viewModel.clearDataset()
                    },
                ) {
                    Text("Hapus")
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun UserProfileCard(
    displayName: String,
    jobTitle: String,
    displayNameFocusRequester: FocusRequester,
    jobTitleFocusRequester: FocusRequester,
    onDisplayNameChange: (String) -> Unit,
    onJobTitleChange: (String) -> Unit,
    onDisplayNameCommit: (String) -> Unit,
    onJobTitleCommit: (String) -> Unit,
    onDisplayNameImeAction: () -> Unit,
    onJobTitleImeAction: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            InlineProfileRow(
                value = displayName,
                placeholder = "Masukkan nama user",
                focusRequester = displayNameFocusRequester,
                icon = { Icon(Icons.Default.Person, contentDescription = null, tint = FieldBlue) },
                editContentDescription = "Edit nama user",
                fieldTag = "profile-display-name-input",
                onValueChange = onDisplayNameChange,
                onCommit = onDisplayNameCommit,
                imeAction = ImeAction.Next,
                onImeAction = onDisplayNameImeAction,
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f),
            )
            InlineProfileRow(
                value = jobTitle,
                placeholder = "Masukkan jabatan",
                focusRequester = jobTitleFocusRequester,
                icon = { Icon(Icons.Default.Work, contentDescription = null, tint = FieldBlue) },
                editContentDescription = "Edit jabatan user",
                fieldTag = "profile-job-title-input",
                onValueChange = onJobTitleChange,
                onCommit = onJobTitleCommit,
                imeAction = ImeAction.Done,
                onImeAction = onJobTitleImeAction,
            )
        }
    }
}

@Composable
private fun DataManagementCard(
    activeImport: DatasetImport?,
    storageUsage: StorageUsageSummary,
    onUploadClick: () -> Unit,
    onDownloadTemplateClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Upload Data Blok",
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Import file CSV blok untuk dipakai sebagai daftar pilihan di form laporan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                activeImport?.let { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FieldSurfaceLow)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "ACTIVE DATASET",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Black,
                            )
                            Text(
                                text = item.originalFileName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.testTag("delete-active-dataset-button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus data blok aktif",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                }

                androidx.compose.material3.Button(
                    onClick = onUploadClick,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(if (activeImport == null) "Upload Dataset" else "Update Dataset")
                }

                TextButton(
                    onClick = onDownloadTemplateClick,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Description, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Download Template CSV")
                }

                activeImport?.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = storageUsage.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.24f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(storageUsage.progress)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

private suspend fun writeBlockTemplateCsv(
    context: android.content.Context,
    uri: Uri,
) = withContext(Dispatchers.IO) {
    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
        writer.appendLine(BLOCK_TEMPLATE_CSV_HEADER)
    } ?: error("Tidak dapat membuat file template CSV.")
}

private const val BLOCK_TEMPLATE_CSV_HEADER = "Unit,Divisi,Komplek,Blok,Luas,Jumlah Pokok"

private fun buildExportFileName(displayName: String): String {
    val safeDisplayName = displayName
        .trim()
        .ifBlank { "FieldExplorer" }
        .replace(Regex("[^A-Za-z0-9]+"), "_")
        .trim('_')
        .ifBlank { "FieldExplorer" }
    val exportDate = Instant.now()
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
    return "${safeDisplayName}_${exportDate}$FIELD_EXPLORER_ARCHIVE_EXTENSION"
}

private fun prepareShareArchiveUri(
    context: Context,
    fileName: String,
): Uri {
    val exportDir = File(context.cacheDir, "shared_exports").apply {
        mkdirs()
    }
    val exportFile = File(exportDir, fileName).apply {
        parentFile?.mkdirs()
        if (exists()) {
            delete()
        }
        createNewFile()
    }
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        exportFile,
    )
}

private fun buildArchiveShareIntent(
    context: Context,
    shareUri: Uri,
    fileName: String,
): Intent {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = FIELD_EXPLORER_ARCHIVE_SHARE_MIME_TYPE
        putExtra(Intent.EXTRA_STREAM, shareUri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        putExtra(Intent.EXTRA_TITLE, fileName)
        putExtra(Intent.EXTRA_TEXT, "Data temuan Field Explorer")
        clipData = ClipData.newUri(context.contentResolver, fileName, shareUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(shareIntent, "Bagikan Data Temuan")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

private data class StorageUsageSummary(
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val label: String
        get() = if (totalBytes > 0L) {
            "Storage used: ${usedBytes.toReadableSize()} / ${totalBytes.toReadableSize()}"
        } else {
            "Storage used: ${usedBytes.toReadableSize()}"
        }

    companion object {
        fun fromAppFiles(filesDir: File): StorageUsageSummary {
            val used = listOf(
                File(filesDir, "imports").takeIf { it.exists() },
                File(filesDir, "reports").takeIf { it.exists() },
            ).sumOf { folder -> folder?.directorySize() ?: 0L }
            val total = filesDir.totalSpace.takeIf { it > 0L } ?: 0L
            return StorageUsageSummary(usedBytes = used, totalBytes = total)
        }
    }
}

@Composable
private fun InlineProfileRow(
    value: String,
    placeholder: String,
    focusRequester: FocusRequester,
    editContentDescription: String,
    fieldTag: String,
    onValueChange: (String) -> Unit,
    onCommit: (String) -> Unit,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    icon: @Composable () -> Unit,
) {
    var wasFocused by rememberSaveable(fieldTag) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = focusRequester::requestFocus,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(FieldSurfaceLow)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        wasFocused = true
                    } else if (wasFocused) {
                        onCommit(value)
                        wasFocused = false
                    }
                }
                .testTag(fieldTag),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(
                onNext = {
                    onCommit(value)
                    onImeAction()
                },
                onDone = {
                    onCommit(value)
                    onImeAction()
                },
            ),
            decorationBox = { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (value.isBlank()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    innerTextField()
                }
            },
        )
        IconButton(
            onClick = focusRequester::requestFocus,
            modifier = Modifier.testTag("$fieldTag-edit-button"),
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = editContentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
private fun SettingsAction(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            icon()
            Column {
                Text(title, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun File.directorySize(): Long =
    if (!exists()) {
        0L
    } else if (isFile) {
        length()
    } else {
        walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

private fun Long.toReadableSize(): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = toDouble().coerceAtLeast(0.0)
    var unitIndex = 0
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024
        unitIndex += 1
    }
    return if (unitIndex == 0) {
        "${value.toLong()} ${units[unitIndex]}"
    } else {
        String.format(java.util.Locale.US, "%.1f %s", value, units[unitIndex])
    }
}
