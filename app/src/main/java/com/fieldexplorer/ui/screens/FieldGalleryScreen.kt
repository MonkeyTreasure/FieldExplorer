package com.fieldexplorer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.FieldData
import com.fieldexplorer.domain.model.FieldDataStatus
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.FieldDataCard
import com.fieldexplorer.ui.components.FieldExplorerHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class FieldGalleryUiState(
    val pending: List<FieldData> = emptyList(),
    val completed: List<FieldData> = emptyList(),
    val displayName: String = "",
)

class FieldGalleryViewModel(
    container: AppContainer,
) : ViewModel() {
    val uiState: StateFlow<FieldGalleryUiState> = combine(
        container.fieldDataRepository.observeByStatuses(setOf(FieldDataStatus.PENDING)),
        container.fieldDataRepository.observeByStatuses(setOf(FieldDataStatus.COMPLETED, FieldDataStatus.FOLLOW_UP)),
        container.settingsRepository.userProfile,
    ) { pending, completed, profile ->
        FieldGalleryUiState(
            pending = pending,
            completed = completed,
            displayName = profile.displayName,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FieldGalleryUiState(),
    )
}

@Composable
fun FieldGalleryScreen(
    container: AppContainer,
    onOpenDetail: (Long) -> Unit,
) {
    val viewModel: FieldGalleryViewModel = viewModel(
        factory = SimpleViewModelFactory { FieldGalleryViewModel(container) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    val items = if (selectedTab == 0) uiState.pending else uiState.completed

    Column(modifier = Modifier.fillMaxSize()) {
        FieldExplorerHeader(displayName = uiState.displayName)
        Text(
            text = "Field Gallery",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Pending") },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Completed") },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            items(items, key = { it.id }) { item ->
                FieldDataCard(
                    item = item,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenDetail(item.id) },
                )
            }
        }
    }
}
