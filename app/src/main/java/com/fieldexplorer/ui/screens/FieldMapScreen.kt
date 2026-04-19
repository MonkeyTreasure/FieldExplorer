package com.fieldexplorer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.fieldexplorer.domain.model.FieldData
import com.fieldexplorer.domain.model.LocationSnapshot
import com.fieldexplorer.location.FieldLocationStore
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.FIELD_MAP_STYLE_SATELLITE
import com.fieldexplorer.ui.components.FIELD_MAP_STYLE_STREET
import com.fieldexplorer.ui.components.FieldDataMapLibreView
import com.fieldexplorer.ui.components.FieldMapCameraRequest
import com.fieldexplorer.ui.components.FieldExplorerHeader
import com.fieldexplorer.ui.components.FieldStatusChip
import com.fieldexplorer.ui.components.formatTimestamp
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.io.File

data class FieldMapUiState(
    val items: List<FieldData> = emptyList(),
    val selectedItem: FieldData? = null,
    val currentLocation: LocationSnapshot? = null,
    val displayName: String = "",
)

class FieldMapViewModel(
    container: AppContainer,
) : ViewModel() {
    private val selectedId = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)

    val uiState: StateFlow<FieldMapUiState> = combine(
        container.fieldDataRepository.observeAll(),
        selectedId,
        FieldLocationStore.location,
        container.settingsRepository.userProfile,
    ) { items, selected, location, profile ->
        FieldMapUiState(
            items = items,
            selectedItem = items.firstOrNull { it.id == selected },
            currentLocation = location,
            displayName = profile.displayName,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FieldMapUiState(),
    )

    fun select(id: Long?) {
        selectedId.value = id
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldMapScreen(
    container: AppContainer,
    onOpenDetail: (Long) -> Unit,
) {
    val viewModel: FieldMapViewModel = viewModel(
        factory = SimpleViewModelFactory { FieldMapViewModel(container) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var useSatellite by remember { mutableStateOf(true) }
    var cameraSequence by remember { mutableLongStateOf(0L) }
    var cameraRequest by remember { mutableStateOf<FieldMapCameraRequest?>(null) }

    LaunchedEffect(uiState.items.size, uiState.currentLocation?.timestamp) {
        val focus = uiState.selectedItem ?: uiState.items.firstOrNull()
        val latitude = focus?.latitude ?: uiState.currentLocation?.latitude ?: -6.2
        val longitude = focus?.longitude ?: uiState.currentLocation?.longitude ?: 106.8
        cameraSequence += 1
        cameraRequest = FieldMapCameraRequest(
            latitude = latitude,
            longitude = longitude,
            zoom = if (focus != null) 16.0 else 13.0,
            sequence = cameraSequence,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        FieldDataMapLibreView(
            items = uiState.items,
            currentLocation = uiState.currentLocation,
            mapStyleUri = if (useSatellite) FIELD_MAP_STYLE_SATELLITE else FIELD_MAP_STYLE_STREET,
            cameraRequest = cameraRequest,
            modifier = Modifier.fillMaxSize(),
            onItemSelected = viewModel::select,
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            FieldExplorerHeader(displayName = uiState.displayName)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Field Map",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = RoundedCornerShape(18.dp), tonalElevation = 3.dp) {
                IconButton(onClick = { useSatellite = !useSatellite }) {
                    Icon(Icons.Default.Layers, contentDescription = "Toggle map style")
                }
            }
            Surface(shape = RoundedCornerShape(18.dp), tonalElevation = 3.dp) {
                IconButton(
                    onClick = {
                        uiState.currentLocation?.let { location ->
                            cameraSequence += 1
                            cameraRequest = FieldMapCameraRequest(
                                latitude = location.latitude,
                                longitude = location.longitude,
                                zoom = 16.0,
                                sequence = cameraSequence,
                            )
                        }
                    },
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center on location")
                }
            }
        }
    }

    uiState.selectedItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.select(null) },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                FieldStatusChip(status = item.status)
                Spacer(modifier = Modifier.height(12.dp))
                val file = File(item.imagePath)
                if (file.exists()) {
                    androidx.compose.foundation.Image(
                        painter = coil.compose.rememberAsyncImagePainter(file),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = item.category ?: "Pending field finding",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${item.latitude}, ${item.longitude} | ±${item.accuracy.toInt()} m",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatTimestamp(item.timestamp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!item.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Card {
                        Text(
                            text = item.description,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                androidx.compose.material3.Button(
                    onClick = { onOpenDetail(item.id) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open Detail")
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
