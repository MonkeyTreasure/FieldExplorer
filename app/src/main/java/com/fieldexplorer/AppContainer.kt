package com.fieldexplorer

import android.content.Context
import androidx.room.Room
import com.fieldexplorer.data.local.FieldExplorerDatabase
import com.fieldexplorer.data.repository.FieldExplorerSettingsRepository
import com.fieldexplorer.data.repository.FileCaptureStorageService
import com.fieldexplorer.data.repository.FileDatasetRepository
import com.fieldexplorer.data.repository.RoomFieldDataRepository
import com.fieldexplorer.data.repository.RoomReportRepository
import com.fieldexplorer.data.repository.ZipFieldDataExportService
import com.fieldexplorer.domain.repository.DatasetRepository
import com.fieldexplorer.domain.repository.FieldDataRepository
import com.fieldexplorer.domain.repository.ExportService
import com.fieldexplorer.domain.repository.ImportService
import com.fieldexplorer.domain.repository.LocationService
import com.fieldexplorer.domain.repository.PhotoStorageService
import com.fieldexplorer.domain.repository.ReportRepository
import com.fieldexplorer.domain.repository.SettingsRepository
import com.fieldexplorer.importexport.ArchiveExportService
import com.fieldexplorer.importexport.ArchiveImportService
import com.fieldexplorer.importexport.ReportMarkdownCodec
import com.fieldexplorer.location.AndroidLocationService
import com.fieldexplorer.storage.FilePhotoStorageService
import com.fieldexplorer.storage.PendingCaptureStorageService
import com.fieldexplorer.storage.PhotoWatermarkRenderer

class AppContainer(context: Context) {
    val appContext = context.applicationContext
    private val photoWatermarkRenderer = PhotoWatermarkRenderer()

    private val database: FieldExplorerDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            FieldExplorerDatabase::class.java,
            "field-explorer.db",
        ).addMigrations(
            FieldExplorerDatabase.MIGRATION_1_2,
            FieldExplorerDatabase.MIGRATION_2_3,
            FieldExplorerDatabase.MIGRATION_3_4,
            FieldExplorerDatabase.MIGRATION_4_5,
        )
            .build()
    }

    val captureStorageService by lazy {
        FileCaptureStorageService(appContext)
    }

    private val fieldDataExportService by lazy {
        ZipFieldDataExportService(
            fieldDataDao = database.fieldDataDao(),
            contentResolver = appContext.contentResolver,
        )
    }

    val fieldDataRepository: FieldDataRepository by lazy {
        RoomFieldDataRepository(
            fieldDataDao = database.fieldDataDao(),
            captureStorageService = captureStorageService,
            exportService = fieldDataExportService,
        )
    }

    val photoStorageService: PhotoStorageService by lazy {
        FilePhotoStorageService(
            context = appContext,
            watermarkRenderer = photoWatermarkRenderer,
        )
    }

    val pendingCaptureStorageService by lazy {
        PendingCaptureStorageService(
            context = appContext,
            photoStorageService = photoStorageService,
            watermarkRenderer = photoWatermarkRenderer,
        )
    }

    private val markdownCodec: ReportMarkdownCodec by lazy { ReportMarkdownCodec() }

    val reportRepository: ReportRepository by lazy {
        RoomReportRepository(
            reportDao = database.reportDao(),
            photoStorageService = photoStorageService,
        )
    }

    val datasetRepository: DatasetRepository by lazy {
        FileDatasetRepository(
            context = appContext,
            datasetImportDao = database.datasetImportDao(),
            blockOptionDao = database.blockOptionDao(),
        )
    }

    val settingsRepository: SettingsRepository by lazy {
        FieldExplorerSettingsRepository(appContext)
    }

    val locationService: LocationService by lazy {
        AndroidLocationService(appContext)
    }

    val exportService: ExportService by lazy {
        ArchiveExportService(
            context = appContext,
            reportRepository = reportRepository,
            photoStorageService = photoStorageService,
            codec = markdownCodec,
        )
    }

    val importService: ImportService by lazy {
        ArchiveImportService(
            context = appContext,
            reportRepository = reportRepository,
            photoStorageService = photoStorageService,
            codec = markdownCodec,
        )
    }
}
