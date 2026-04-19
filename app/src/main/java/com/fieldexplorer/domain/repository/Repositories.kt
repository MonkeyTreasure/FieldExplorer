package com.fieldexplorer.domain.repository

import android.net.Uri
import com.fieldexplorer.domain.model.AppSettings
import com.fieldexplorer.domain.model.CameraWatermark
import com.fieldexplorer.domain.model.PendingCaptureDraft
import com.fieldexplorer.domain.model.DatasetImport
import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.PhotoMetadataContext
import com.fieldexplorer.domain.model.PhotoMetadataResult
import com.fieldexplorer.domain.model.ReportDraft
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow
import java.io.File

interface ReportRepository {
    fun observeReports(status: ReportStatus? = null): Flow<List<ReportWithPhotos>>
    fun observeCompletedReports(status: ReportStatus? = null): Flow<List<ReportWithPhotos>>
    fun observePendingReports(): Flow<List<ReportWithPhotos>>
    suspend fun getReport(reportId: String): ReportWithPhotos?
    suspend fun createPendingCapture(draft: PendingCaptureDraft)
    suspend fun createReport(draft: ReportDraft)
    suspend fun updateReport(draft: ReportDraft)
    suspend fun deleteReport(reportId: String)
    suspend fun updateReportStatus(reportId: String, status: ReportStatus)
    suspend fun upsertImportedBundle(bundle: ImportBundle)
    suspend fun ensureSeedData()
}

interface DatasetRepository {
    fun observeImports(): Flow<List<DatasetImport>>
    fun observeBlockOptions(): Flow<List<String>>
    suspend fun importDatasetFromUri(uri: Uri): DatasetImport
    suspend fun clearImportedDataset()
}

interface SettingsRepository {
    val userProfile: Flow<UserProfile>
    val appSettings: Flow<AppSettings>
    suspend fun setDisplayName(value: String)
    suspend fun setJobTitle(value: String)
    suspend fun setDarkMode(enabled: Boolean)
    suspend fun setGpsIntervalSeconds(seconds: Int)
    suspend fun setFollowUpRadiusMeters(radiusMeters: Int)
}

interface PhotoStorageService {
    fun buildPhotoRelativePath(reportId: String, kind: com.fieldexplorer.domain.model.PhotoKind): String
    fun resolveRelativePath(relativePath: String): File
    fun createCaptureUri(reportId: String, kind: com.fieldexplorer.domain.model.PhotoKind): Uri
    fun createTemporaryCaptureFile(reportId: String, kind: com.fieldexplorer.domain.model.PhotoKind): File
    suspend fun finalizeCameraCapture(
        reportId: String,
        kind: com.fieldexplorer.domain.model.PhotoKind,
        sourceFile: File,
        watermark: CameraWatermark,
        rotationDegrees: Int
    ): String
    suspend fun importImage(reportId: String, kind: com.fieldexplorer.domain.model.PhotoKind, sourceUri: Uri): String
    suspend fun writeSeedImage(reportId: String, kind: com.fieldexplorer.domain.model.PhotoKind, label: String): String
    suspend fun deleteRelativeFiles(relativePaths: List<String>)
    suspend fun copyRelativeFileTo(relativePath: String, destination: File)
    suspend fun copyImportedMedia(reportId: String, sourceFile: File, outputName: String): String
}

interface PhotoMetadataReader {
    suspend fun readMetadata(
        file: File,
        context: PhotoMetadataContext,
    ): PhotoMetadataResult
}

interface ExportService {
    suspend fun exportAllReports(destinationUri: Uri): String
}

interface ImportService {
    suspend fun importArchive(sourceUri: Uri): Int
}

interface LocationService {
    suspend fun getLastKnownLocation(): Pair<Double, Double>?
    suspend fun getCurrentLocation(): Pair<Double, Double>?
}
