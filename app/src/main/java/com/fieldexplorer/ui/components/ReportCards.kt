package com.fieldexplorer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.util.toDisplayDate
import java.io.File
import kotlinx.coroutines.delay

private val beforePhotoKinds = listOf(PhotoKind.BEFORE_MAIN, PhotoKind.BEFORE_DETAIL)
private val afterPhotoKinds = listOf(PhotoKind.AFTER_MAIN, PhotoKind.AFTER_DETAIL)

private data class ReportPhotoStackItem(
    val kind: PhotoKind,
    val file: File,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportActionCard(
    report: ReportWithPhotos,
    imageResolver: (String) -> File,
    onPhotoPreviewRequested: (PhotoKind) -> Unit,
    onMissingPhotoTapped: (PhotoKind) -> Unit,
    onEditRequested: () -> Unit,
    onDeleteRequested: () -> Unit,
    onActionPlanUpdated: (String) -> Unit,
    onStatusSelected: (ReportStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    var actionPlanText by remember(report.report.id, report.report.actionPlan) {
        mutableStateOf(report.report.actionPlan)
    }
    var isEditingActionPlan by remember(report.report.id) { mutableStateOf(false) }
    val actionPlanFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val beforePhotos = remember(report.report.id, report.photos) {
        report.resolvePhotoStack(beforePhotoKinds, imageResolver)
    }
    val afterPhotos = remember(report.report.id, report.photos) {
        report.resolvePhotoStack(afterPhotoKinds, imageResolver)
    }
    val nextBeforeKind = remember(report.report.id, report.photos) {
        report.nextMissingPhotoKind(beforePhotoKinds)
    }
    val nextAfterKind = remember(report.report.id, report.photos) {
        report.nextMissingPhotoKind(afterPhotoKinds)
    }

    fun startActionPlanEdit() {
        if (!isEditingActionPlan) {
            isEditingActionPlan = true
        }
    }

    fun commitActionPlan(clearFocus: Boolean = false) {
        val normalized = actionPlanText.trim()
        actionPlanText = normalized
        if (normalized != report.report.actionPlan) {
            onActionPlanUpdated(normalized)
        }
        isEditingActionPlan = false
        if (clearFocus) {
            focusManager.clearFocus(force = true)
        }
        keyboardController?.hide()
    }

    LaunchedEffect(isEditingActionPlan) {
        if (isEditingActionPlan) {
            actionPlanFocusRequester.requestFocus()
            delay(100)
            keyboardController?.show()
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
            modifier = modifier,
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 12.dp, end = 12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = report.report.blockCode,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReportImageTile(
                        photos = beforePhotos,
                        label = "SEBELUM",
                        modifier = Modifier.weight(1f),
                        nextAddKind = nextBeforeKind,
                        onPhotoPreviewRequested = onPhotoPreviewRequested,
                        onMissingPhotoTapped = onMissingPhotoTapped,
                    )
                    ReportImageTile(
                        photos = afterPhotos,
                        label = "SESUDAH",
                        modifier = Modifier.weight(1f),
                        nextAddKind = nextAfterKind,
                        onPhotoPreviewRequested = onPhotoPreviewRequested,
                        onMissingPhotoTapped = onMissingPhotoTapped,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = report.report.reportDate.toDisplayDate(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ReportMetaField(
                        label = "TEMUAN",
                        value = report.report.findingTitle,
                        modifier = Modifier.weight(1f),
                    )
                    ReportMetaField(
                        label = "INSPECTOR",
                        value = report.report.inspectorName,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box {
                    OutlinedTextField(
                        value = actionPlanText,
                        onValueChange = { actionPlanText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus()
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
                            onDone = { commitActionPlan(clearFocus = true) },
                        ),
                    )
                    if (!isEditingActionPlan) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = ::startActionPlanEdit,
                                ),
                        )
                    }
                    IconButton(
                        onClick = ::startActionPlanEdit,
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(statusColor(report.report.status)),
            )
        }
    }
}

@Composable
private fun ReportMetaField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontWeight = FontWeight.Medium,
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ReportImageTile(
    photos: List<ReportPhotoStackItem>,
    label: String,
    modifier: Modifier = Modifier,
    nextAddKind: PhotoKind?,
    onPhotoPreviewRequested: (PhotoKind) -> Unit,
    onMissingPhotoTapped: (PhotoKind) -> Unit,
) {
    val pagerState = rememberPagerState { maxOf(photos.size, 1) }
    LaunchedEffect(photos.size) {
        val maxPage = (photos.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > maxPage) {
            pagerState.scrollToPage(maxPage)
        }
    }
    val pageIndicator by remember(pagerState.currentPage, photos.size) {
        derivedStateOf {
            if (photos.size > 1) "${pagerState.currentPage + 1}/${photos.size}" else null
        }
    }
    val currentPhotoKind by remember(pagerState.currentPage, photos) {
        derivedStateOf { photos.getOrNull(pagerState.currentPage)?.kind }
    }
    val tileClickAction = currentPhotoKind?.let { kind ->
        { onPhotoPreviewRequested(kind) }
    } ?: nextAddKind?.let { kind ->
        { onMissingPhotoTapped(kind) }
    }
    Card(
        modifier = modifier
            .aspectRatio(1f)
            .then(
                if (tileClickAction != null) {
                    Modifier.clickable(onClick = tileClickAction)
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
        ),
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
                        contentDescription = "$label ${page + 1}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            pageIndicator?.let { indicator ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                ) {
                    Text(
                        text = indicator,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            if (nextAddKind != null && photos.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onMissingPhotoTapped(nextAddKind) },
                        ),
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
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
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
            ) {
                Text(
                    text = label,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

private fun ReportWithPhotos.resolvePhotoStack(
    kinds: List<PhotoKind>,
    imageResolver: (String) -> File,
): List<ReportPhotoStackItem> = kinds.mapNotNull { kind ->
    photoFor(kind)
        ?.relativePath
        ?.takeIf { it.isNotBlank() }
        ?.let(imageResolver)
        ?.takeIf { it.exists() && it.isFile }
        ?.let { file -> ReportPhotoStackItem(kind = kind, file = file) }
}

private fun ReportWithPhotos.nextMissingPhotoKind(kinds: List<PhotoKind>): PhotoKind? =
    kinds.firstOrNull { kind ->
        photoFor(kind)?.relativePath.isNullOrBlank()
    }

@Composable
fun ReportPhotoPreviewDialog(
    title: String,
    file: File,
    onDismiss: () -> Unit,
    onGalleryClick: () -> Unit,
    onCameraClick: () -> Unit,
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
