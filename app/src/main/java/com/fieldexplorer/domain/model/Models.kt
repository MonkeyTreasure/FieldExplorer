package com.fieldexplorer.domain.model

import java.time.Instant
import java.time.LocalDate

enum class ReportStatus {
    OPEN,
    PROGRESS,
    CLOSE,
}

val selectableReportStatuses: List<ReportStatus> = listOf(
    ReportStatus.OPEN,
    ReportStatus.CLOSE,
)

fun ReportStatus.toEffectiveStatus(): ReportStatus = when (this) {
    ReportStatus.CLOSE -> ReportStatus.CLOSE
    ReportStatus.OPEN, ReportStatus.PROGRESS -> ReportStatus.OPEN
}

fun ReportStatus.matchesFilter(filter: ReportStatus?): Boolean =
    filter == null || toEffectiveStatus() == filter

enum class CaptureStatus {
    PENDING,
    COMPLETED,
}

enum class PhotoKind(val fileName: String) {
    BEFORE_MAIN("before_main.jpg"),
    BEFORE_DETAIL("before_detail.jpg"),
    AFTER_MAIN("after_main.jpg"),
    AFTER_DETAIL("after_detail.jpg"),
}

enum class PhotoSource {
    CAMERA,
    GALLERY,
    IMPORT,
    SEED,
}

data class ReportPhoto(
    val id: String,
    val reportId: String,
    val kind: PhotoKind,
    val relativePath: String,
    val source: PhotoSource,
    val capturedAt: Instant,
)

data class Report(
    val id: String,
    val blockCode: String,
    val criteria: String,
    val findingTitle: String,
    val actionPlan: String,
    val status: ReportStatus,
    val captureStatus: CaptureStatus = CaptureStatus.COMPLETED,
    val imagePath: String = "",
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long = 0L,
    val accuracy: Float = 0f,
    val reportDate: LocalDate,
    val createdAt: Instant,
    val updatedAt: Instant,
    val inspectorName: String,
)

data class ReportWithPhotos(
    val report: Report,
    val photos: List<ReportPhoto>,
) {
    fun photoFor(kind: PhotoKind): ReportPhoto? = photos.firstOrNull { it.kind == kind }
}

data class DatasetImport(
    val id: String,
    val originalFileName: String,
    val storedFileName: String,
    val importedAt: Instant,
    val notes: String?,
)

data class UserProfile(
    val displayName: String,
    val jobTitle: String,
)

data class CameraWatermark(
    val jobTitle: String,
    val capturedAt: Instant,
    val coordinates: Pair<Double, Double>?,
)

data class AppSettings(
    val darkMode: Boolean,
    val gpsIntervalSeconds: Int = 5,
    val followUpRadiusMeters: Int = 20,
)

data class ReportDraft(
    val id: String,
    val blockCode: String,
    val criteria: String,
    val findingTitle: String,
    val actionPlan: String,
    val imagePath: String = "",
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long = 0L,
    val accuracy: Float = 0f,
    val captureStatus: CaptureStatus = CaptureStatus.COMPLETED,
    val reportDate: LocalDate,
    val inspectorName: String,
    val photos: List<ReportPhotoDraft>,
)

data class PendingCaptureDraft(
    val id: String,
    val imagePath: String,
    val internalPhotoPath: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long,
    val accuracy: Float,
    val inspectorName: String,
)

data class ReportPhotoDraft(
    val kind: PhotoKind,
    val relativePath: String,
    val source: PhotoSource,
    val capturedAt: Instant,
)

data class ImportBundle(
    val report: Report,
    val photos: List<ReportPhotoDraft>,
)
