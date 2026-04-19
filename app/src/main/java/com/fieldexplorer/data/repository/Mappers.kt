package com.fieldexplorer.data.repository

import com.fieldexplorer.data.local.entity.DatasetImportEntity
import com.fieldexplorer.data.local.entity.ReportEntity
import com.fieldexplorer.data.local.entity.ReportPhotoEntity
import com.fieldexplorer.data.model.ReportWithPhotosEntity
import com.fieldexplorer.domain.model.DatasetImport
import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.Report
import com.fieldexplorer.domain.model.ReportDraft
import com.fieldexplorer.domain.model.ReportPhoto
import com.fieldexplorer.domain.model.ReportPhotoDraft
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.util.toInstant
import com.fieldexplorer.util.toLocalDate
import com.fieldexplorer.util.toStorageString

fun ReportEntity.toDomain(): Report = Report(
    id = id,
    blockCode = blockCode,
    criteria = criteria,
    findingTitle = findingTitle,
    actionPlan = actionPlan,
    status = status,
    captureStatus = captureStatus,
    imagePath = imagePath,
    latitude = latitude,
    longitude = longitude,
    timestamp = timestamp,
    accuracy = accuracy,
    reportDate = reportDate.toLocalDate(),
    createdAt = createdAt.toInstant(),
    updatedAt = updatedAt.toInstant(),
    inspectorName = inspectorName,
)

fun ReportPhotoEntity.toDomain(): ReportPhoto = ReportPhoto(
    id = id,
    reportId = reportId,
    kind = kind,
    relativePath = relativePath,
    source = source,
    capturedAt = capturedAt.toInstant(),
)

fun ReportWithPhotosEntity.toDomain(): ReportWithPhotos = ReportWithPhotos(
    report = report.toDomain(),
    photos = photos.map(ReportPhotoEntity::toDomain),
)

fun DatasetImportEntity.toDomain(): DatasetImport = DatasetImport(
    id = id,
    originalFileName = originalFileName,
    storedFileName = storedFileName,
    importedAt = importedAt.toInstant(),
    notes = notes,
)

fun ReportDraft.toEntity(status: com.fieldexplorer.domain.model.ReportStatus): ReportEntity = ReportEntity(
    id = id,
    blockCode = blockCode,
    criteria = criteria,
    findingTitle = findingTitle,
    actionPlan = actionPlan,
    status = status,
    captureStatus = captureStatus,
    imagePath = imagePath,
    latitude = latitude,
    longitude = longitude,
    timestamp = timestamp,
    accuracy = accuracy,
    reportDate = reportDate.toStorageString(),
    createdAt = java.time.Instant.now().toStorageString(),
    updatedAt = java.time.Instant.now().toStorageString(),
    inspectorName = inspectorName,
)

fun Report.toEntity(): ReportEntity = ReportEntity(
    id = id,
    blockCode = blockCode,
    criteria = criteria,
    findingTitle = findingTitle,
    actionPlan = actionPlan,
    status = status,
    captureStatus = captureStatus,
    imagePath = imagePath,
    latitude = latitude,
    longitude = longitude,
    timestamp = timestamp,
    accuracy = accuracy,
    reportDate = reportDate.toStorageString(),
    createdAt = createdAt.toStorageString(),
    updatedAt = updatedAt.toStorageString(),
    inspectorName = inspectorName,
)

fun ReportPhotoDraft.toEntity(reportId: String): ReportPhotoEntity = ReportPhotoEntity(
    id = "$reportId-${kind.name.lowercase()}",
    reportId = reportId,
    kind = kind,
    relativePath = relativePath,
    source = source,
    capturedAt = capturedAt.toStorageString(),
)

fun ImportBundle.toPhotoEntities(): List<ReportPhotoEntity> = photos.map { it.toEntity(report.id) }
