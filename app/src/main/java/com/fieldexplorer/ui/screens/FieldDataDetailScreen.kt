package com.fieldexplorer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldexplorer.AppContainer
import com.fieldexplorer.domain.model.FieldData
import com.fieldexplorer.domain.model.FieldDataStatus
import com.fieldexplorer.ui.SimpleViewModelFactory
import com.fieldexplorer.ui.components.FieldStatusChip
import com.fieldexplorer.ui.components.formatTimestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

data class FieldDataDetailUiState(
    val item: FieldData? = null,
    val saved: Boolean = false,
)

class FieldDataDetailViewModel(
    private val container: AppContainer,
    private val itemId: Long,
) : ViewModel() {
    private val state = MutableStateFlow(FieldDataDetailUiState())
    val uiState: StateFlow<FieldDataDetailUiState> = state

    init {
        viewModelScope.launch {
            state.value = FieldDataDetailUiState(item = container.fieldDataRepository.getFieldData(itemId))
        }
    }

    fun save(category: String, description: String, actionPlan: String, block: String) {
        val item = state.value.item ?: return
        viewModelScope.launch {
            container.fieldDataRepository.update(
                item.copy(
                    category = category.ifBlank { null },
                    description = description.ifBlank { null },
                    actionPlan = actionPlan.ifBlank { null },
                    block = block.ifBlank { null },
                    status = if (item.status == FieldDataStatus.PENDING) {
                        FieldDataStatus.COMPLETED
                    } else {
                        item.status
                    },
                ),
            )
            state.value = state.value.copy(
                item = container.fieldDataRepository.getFieldData(itemId),
                saved = true,
            )
        }
    }
}

@Composable
fun FieldDataDetailScreen(
    container: AppContainer,
    itemId: Long,
    onSaved: () -> Unit,
) {
    val viewModel: FieldDataDetailViewModel = viewModel(
        factory = SimpleViewModelFactory { FieldDataDetailViewModel(container, itemId) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var category by androidx.compose.runtime.remember(uiState.item?.id) { mutableStateOf(uiState.item?.category.orEmpty()) }
    var description by androidx.compose.runtime.remember(uiState.item?.id) { mutableStateOf(uiState.item?.description.orEmpty()) }
    var actionPlan by androidx.compose.runtime.remember(uiState.item?.id) { mutableStateOf(uiState.item?.actionPlan.orEmpty()) }
    var block by androidx.compose.runtime.remember(uiState.item?.id) { mutableStateOf(uiState.item?.block.orEmpty()) }

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) onSaved()
    }

    val item = uiState.item ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Field Detail",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        FieldStatusChip(status = item.status)
        AsyncImage(
            model = File(item.imagePath),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
        )
        Text(
            text = "${item.latitude}, ${item.longitude} | ±${item.accuracy.toInt()} m",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = formatTimestamp(item.timestamp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (item.parentId != null) {
            Text(
                text = "Follow-up parent ID: ${item.parentId}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Category") },
        )
        OutlinedTextField(
            value = block,
            onValueChange = { block = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Block") },
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            label = { Text("Description") },
        )
        OutlinedTextField(
            value = actionPlan,
            onValueChange = { actionPlan = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            label = { Text("Action Plan") },
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { viewModel.save(category, description, actionPlan, block) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (item.status == FieldDataStatus.PENDING) "Mark Completed" else "Save Changes")
        }
    }
}
