package com.fieldexplorer.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fieldexplorer.domain.model.CaptureStatus
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.ReportStatus

@Entity(
    tableName = "reports",
    indices = [
        Index("captureStatus"),
    ],
)
data class ReportEntity(
    @PrimaryKey val id: String,
    val blockCode: String,
    val criteria: String,
    val findingTitle: String,
    val actionPlan: String,
    val status: ReportStatus,
    val captureStatus: CaptureStatus,
    val imagePath: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long,
    val accuracy: Float,
    val reportDate: String,
    val createdAt: String,
    val updatedAt: String,
    val inspectorName: String,
)

@Entity(
    tableName = "report_photos",
    foreignKeys = [
        ForeignKey(
            entity = ReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["reportId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("reportId")],
)
data class ReportPhotoEntity(
    @PrimaryKey val id: String,
    val reportId: String,
    val kind: PhotoKind,
    val relativePath: String,
    val source: PhotoSource,
    val capturedAt: String,
)

@Entity(tableName = "dataset_imports")
data class DatasetImportEntity(
    @PrimaryKey val id: String,
    val originalFileName: String,
    val storedFileName: String,
    val importedAt: String,
    val notes: String?,
)

@Entity(tableName = "block_options")
data class BlockOptionEntity(
    @PrimaryKey val value: String,
    val sourceImportId: String,
)
