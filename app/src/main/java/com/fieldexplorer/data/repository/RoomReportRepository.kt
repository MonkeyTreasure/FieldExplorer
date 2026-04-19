package com.fieldexplorer.data.repository

import com.fieldexplorer.data.local.dao.ReportDao
import com.fieldexplorer.data.local.entity.ReportPhotoEntity
import com.fieldexplorer.domain.model.CaptureStatus
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.PendingCaptureDraft
import com.fieldexplorer.domain.model.ReportDraft
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.domain.repository.PhotoStorageService
import com.fieldexplorer.domain.repository.ReportRepository
import com.fieldexplorer.importexport.ImportMergePolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

class RoomReportRepository(
    private val reportDao: ReportDao,
    private val photoStorageService: PhotoStorageService,
) : ReportRepository {

    override fun observeReports(status: ReportStatus?): Flow<List<ReportWithPhotos>> {
        val source = if (status == null) {
            reportDao.observeReports()
        } else {
            reportDao.observeReportsByStatus(status)
        }
        return source.map { list -> list.map { it.toDomain() } }
    }

    override fun observeCompletedReports(status: ReportStatus?): Flow<List<ReportWithPhotos>> {
        val source = if (status == null) {
            reportDao.observeReportsByCaptureStatus(CaptureStatus.COMPLETED)
        } else {
            reportDao.observeReportsByCaptureStatusAndStatus(CaptureStatus.COMPLETED, status)
        }
        return source.map { list -> list.map { it.toDomain() } }
    }

    override fun observePendingReports(): Flow<List<ReportWithPhotos>> =
        reportDao.observeReportsByCaptureStatus(CaptureStatus.PENDING)
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getReport(reportId: String): ReportWithPhotos? =
        reportDao.getReport(reportId)?.toDomain()

    override suspend fun createPendingCapture(draft: PendingCaptureDraft) {
        val now = Instant.now()
        val capturedAt = Instant.ofEpochMilli(draft.timestamp)
        reportDao.upsertReport(
            com.fieldexplorer.data.local.entity.ReportEntity(
                id = draft.id,
                blockCode = "",
                criteria = "",
                findingTitle = "",
                actionPlan = "",
                status = ReportStatus.OPEN,
                captureStatus = CaptureStatus.PENDING,
                imagePath = draft.imagePath,
                latitude = draft.latitude,
                longitude = draft.longitude,
                timestamp = draft.timestamp,
                accuracy = draft.accuracy,
                reportDate = java.time.Instant.ofEpochMilli(draft.timestamp)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                    .toString(),
                createdAt = now.toString(),
                updatedAt = now.toString(),
                inspectorName = draft.inspectorName,
            ),
        )
        reportDao.upsertPhotos(
            listOf(
                ReportPhotoEntity(
                    id = "${draft.id}-${PhotoKind.BEFORE_MAIN.name.lowercase()}",
                    reportId = draft.id,
                    kind = PhotoKind.BEFORE_MAIN,
                    relativePath = draft.internalPhotoPath,
                    source = com.fieldexplorer.domain.model.PhotoSource.CAMERA,
                    capturedAt = capturedAt.toString(),
                ),
            ),
        )
    }

    override suspend fun createReport(draft: ReportDraft) {
        reportDao.upsertReport(
            draft.toEntity(status = draft.resolveStatusForCreate()).copy(
                captureStatus = draft.captureStatus,
                imagePath = draft.imagePath.ifBlank {
                    draft.photos.firstOrNull { it.kind == PhotoKind.BEFORE_MAIN }?.relativePath.orEmpty()
                },
                timestamp = draft.timestamp,
                accuracy = draft.accuracy,
            ),
        )
        reportDao.upsertPhotos(draft.photos.map { it.toEntity(draft.id) })
    }

    override suspend fun updateReport(draft: ReportDraft) {
        val current = reportDao.getReport(draft.id)?.toDomain() ?: return
        val updatedReport = current.report.copy(
            blockCode = draft.blockCode,
            criteria = draft.criteria,
            findingTitle = draft.findingTitle,
            actionPlan = draft.actionPlan,
            status = draft.resolveStatusForUpdate(current.report.status),
            captureStatus = CaptureStatus.COMPLETED,
            imagePath = draft.imagePath.ifBlank {
                draft.photos.firstOrNull { it.kind == PhotoKind.BEFORE_MAIN }?.relativePath.orEmpty()
            },
            latitude = draft.latitude,
            longitude = draft.longitude,
            timestamp = if (current.report.timestamp != 0L) current.report.timestamp else draft.timestamp,
            accuracy = if (current.report.accuracy != 0f) current.report.accuracy else draft.accuracy,
            reportDate = draft.reportDate,
            inspectorName = draft.inspectorName,
            updatedAt = Instant.now(),
        )
        reportDao.updateReport(updatedReport.toEntity())
        reportDao.deletePhotosForReport(draft.id)
        reportDao.upsertPhotos(draft.photos.map { it.toEntity(draft.id) })
    }

    override suspend fun deleteReport(reportId: String) {
        val current = reportDao.getReport(reportId)?.toDomain() ?: return
        photoStorageService.deleteRelativeFiles(current.photos.map { it.relativePath })
        reportDao.deleteReport(reportId)
    }

    override suspend fun updateReportStatus(reportId: String, status: ReportStatus) {
        val current = reportDao.getReport(reportId)?.toDomain() ?: return
        reportDao.updateReport(
            current.report.copy(
                status = status,
                updatedAt = Instant.now(),
            ).toEntity(),
        )
    }

    override suspend fun upsertImportedBundle(bundle: ImportBundle) {
        val existing = reportDao.getReport(bundle.report.id)?.toDomain()?.report
        val merged = ImportMergePolicy.merge(existing, bundle)
        reportDao.upsertReport(merged.report.toEntity())
        reportDao.deletePhotosForReport(merged.report.id)
        reportDao.upsertPhotos(merged.toPhotoEntities())
    }

    override suspend fun ensureSeedData() = Unit
}

private fun ReportDraft.resolveStatusForCreate(): ReportStatus =
    if (hasAfterPhoto()) {
        ReportStatus.CLOSE
    } else {
        ReportStatus.OPEN
    }

private fun ReportDraft.resolveStatusForUpdate(currentStatus: ReportStatus): ReportStatus =
    if (hasAfterPhoto()) {
        ReportStatus.CLOSE
    } else {
        currentStatus
    }

private fun ReportDraft.hasAfterPhoto(): Boolean =
    photos.any { photo ->
        photo.kind == PhotoKind.AFTER_MAIN || photo.kind == PhotoKind.AFTER_DETAIL
    }
