package com.fieldexplorer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.AppSettings
import com.fieldexplorer.domain.model.UserProfile
import com.fieldexplorer.importexport.FIELD_EXPLORER_ARCHIVE_EXTENSION
import com.fieldexplorer.importexport.FIELD_EXPLORER_ARCHIVE_MIME_TYPE
import com.fieldexplorer.location.FieldLocationStore
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.FieldExplorerHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FieldSettingsUiState(
    val profile: UserProfile = UserProfile("", ""),
    val settings: AppSettings = AppSettings(darkMode = false),
    val locationLabel: String = "GPS waiting",
    val statusMessage: String? = null,
)

class FieldSettingsViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val statusMessage = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    val uiState: StateFlow<FieldSettingsUiState> = combine(
        container.settingsRepository.userProfile,
        container.settingsRepository.appSettings,
        FieldLocationStore.location,
        statusMessage,
    ) { profile, settings, location, message ->
        FieldSettingsUiState(
            profile = profile,
            settings = settings,
            locationLabel = location?.let {
                "${it.latitude}, ${it.longitude} | ±${it.accuracy.toInt()} m"
            } ?: "GPS waiting",
            statusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FieldSettingsUiState(),
    )

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDarkMode(enabled) }
    }

    fun setGpsInterval(seconds: Int) {
        viewModelScope.launch { container.settingsRepository.setGpsIntervalSeconds(seconds) }
    }

    fun setFollowUpRadius(radius: Int) {
        viewModelScope.launch { container.settingsRepository.setFollowUpRadiusMeters(radius) }
    }

    fun exportAll(uri: Uri) {
        viewModelScope.launch {
            val result = container.fieldDataRepository.exportAll(uri)
            statusMessage.value = "Exported $result"
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            container.fieldDataRepository.clearAll()
            statusMessage.value = "Local data cleared"
        }
    }
}

@Composable
fun FieldSettingsScreen(
    container: AppContainer,
) {
    val viewModel: FieldSettingsViewModel = viewModel(
        factory = SimpleViewModelFactory { FieldSettingsViewModel(container) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showClearDialog by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(FIELD_EXPLORER_ARCHIVE_MIME_TYPE),
    ) { uri ->
        if (uri != null) viewModel.exportAll(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FieldExplorerHeader(displayName = uiState.profile.displayName)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            item {
                SettingsCard(title = "GPS interval") {
                    listOf(2, 5, 10).forEach { seconds ->
                        SettingsOptionRow(
                            label = "$seconds seconds",
                            selected = uiState.settings.gpsIntervalSeconds == seconds,
                            onClick = { viewModel.setGpsInterval(seconds) },
                        )
                    }
                }
            }
            item {
                SettingsCard(title = "Follow-up radius") {
                    listOf(10, 20, 30).forEach { radius ->
                        SettingsOptionRow(
                            label = "$radius meters",
                            selected = uiState.settings.followUpRadiusMeters == radius,
                            onClick = { viewModel.setFollowUpRadius(radius) },
                        )
                    }
                }
            }
            item {
                SettingsCard(title = "Display") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Dark mode")
                        Switch(
                            checked = uiState.settings.darkMode,
                            onCheckedChange = viewModel::setDarkMode,
                        )
                    }
                }
            }
            item {
                SettingsCard(title = "Live GPS") {
                    Text(uiState.locationLabel)
                }
            }
            item {
                SettingsCard(title = "Storage management") {
                    TextButton(onClick = { exportLauncher.launch("field_data_export$FIELD_EXPLORER_ARCHIVE_EXTENSION") }) {
                        Text("Export local archive")
                    }
                    TextButton(onClick = { showClearDialog = true }) {
                        Text("Clear local storage")
                    }
                }
            }
            uiState.statusMessage?.let { message ->
                item {
                    Card {
                        Text(
                            text = message,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear local storage?") },
            text = { Text("All offline photos and field records will be removed from this device.") },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearAll()
                    },
                ) {
                    Text("Clear")
                }
            },
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
                Text(title, fontWeight = FontWeight.Bold)
                content()
        }
    }
}

@Composable
private fun SettingsOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}
