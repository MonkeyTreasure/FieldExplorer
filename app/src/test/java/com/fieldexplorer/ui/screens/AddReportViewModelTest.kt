package com.fieldexplorer.ui.screens

import android.net.Uri
import com.fieldexplorer.domain.model.AppSettings
import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoMetadataResult
import com.fieldexplorer.domain.model.PhotoMetadataSource
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.ReportDraft
import com.fieldexplorer.domain.model.ReportStatus
import com.fieldexplorer.domain.model.ReportWithPhotos
import com.fieldexplorer.domain.model.UserProfile
import com.fieldexplorer.domain.repository.DatasetRepository
import com.fieldexplorer.domain.repository.LocationService
import com.fieldexplorer.domain.repository.PhotoMetadataReader
import com.fieldexplorer.domain.repository.PhotoStorageService
import com.fieldexplorer.domain.repository.ReportRepository
import com.fieldexplorer.domain.repository.SettingsRepository
import com.fieldexplorer.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.io.path.createTempDirectory

@OptIn(ExperimentalCoroutinesApi::class)
class AddReportViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun `before main photo fills default date and coordinates from metadata`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_MAIN.fileName] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 7),
                    coordinates = -6.2088 to 106.8456,
                    dateSource = PhotoMetadataSource.EXIF,
                    coordinateSource = PhotoMetadataSource.EXIF,
                )
            }
        }
        val viewModel = createViewModel(storage = storage, metadataReader = metadataReader)
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, storage.pathFor(PhotoKind.BEFORE_MAIN), PhotoSource.GALLERY)
        flushMainDispatcher()

        assertEquals(listOf(PhotoKind.BEFORE_MAIN.fileName), metadataReader.calls)
        assertEquals(LocalDate.of(2026, 4, 7), viewModel.uiState.value.reportDate)
        assertEquals(-6.2088 to 106.8456, viewModel.uiState.value.coordinates)
        assertEquals("Sumber: EXIF", viewModel.uiState.value.dateSourceLabel)
        assertEquals("Sumber: EXIF", viewModel.uiState.value.coordinateSourceLabel)
        collector.cancel()
    }

    @Test
    fun `after main fills metadata fields missing from before main`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_MAIN.fileName] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 7),
                    dateSource = PhotoMetadataSource.EXIF,
                )
            }
            responses[PhotoKind.AFTER_MAIN.fileName] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 9),
                    coordinates = -6.2088 to 106.8456,
                    dateSource = PhotoMetadataSource.OCR,
                    coordinateSource = PhotoMetadataSource.OCR,
                )
            }
        }
        val viewModel = createViewModel(storage = storage, metadataReader = metadataReader)
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, storage.pathFor(PhotoKind.BEFORE_MAIN), PhotoSource.GALLERY)
        flushMainDispatcher()
        viewModel.onPhotoStored(PhotoKind.AFTER_MAIN, storage.pathFor(PhotoKind.AFTER_MAIN), PhotoSource.GALLERY)
        flushMainDispatcher()

        assertEquals(
            listOf(
                PhotoKind.BEFORE_MAIN.fileName,
                PhotoKind.BEFORE_MAIN.fileName,
                PhotoKind.AFTER_MAIN.fileName,
            ),
            metadataReader.calls,
        )
        assertEquals(LocalDate.of(2026, 4, 7), viewModel.uiState.value.reportDate)
        assertEquals("Sumber: EXIF", viewModel.uiState.value.dateSourceLabel)
        assertEquals(-6.2088 to 106.8456, viewModel.uiState.value.coordinates)
        assertEquals("Sumber: OCR", viewModel.uiState.value.coordinateSourceLabel)
        collector.cancel()
    }

    @Test
    fun `replacing main photo with metadata-free file keeps existing date and coordinates`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses["first.jpg"] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 7),
                    coordinates = -6.2088 to 106.8456,
                    dateSource = PhotoMetadataSource.EXIF,
                    coordinateSource = PhotoMetadataSource.EXIF,
                )
            }
            responses["second.jpg"] = { PhotoMetadataResult() }
        }
        val viewModel = createViewModel(storage = storage, metadataReader = metadataReader)
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, "reports/draft/first.jpg", PhotoSource.GALLERY)
        flushMainDispatcher()
        assertNotNull(viewModel.uiState.value.reportDate)
        assertNotNull(viewModel.uiState.value.coordinates)

        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, "reports/draft/second.jpg", PhotoSource.GALLERY)
        flushMainDispatcher()

        assertEquals(listOf("first.jpg", "second.jpg"), metadataReader.calls)
        assertEquals(LocalDate.of(2026, 4, 7), viewModel.uiState.value.reportDate)
        assertEquals(-6.2088 to 106.8456, viewModel.uiState.value.coordinates)
        assertEquals("Sumber: EXIF", viewModel.uiState.value.dateSourceLabel)
        assertEquals("Sumber: EXIF", viewModel.uiState.value.coordinateSourceLabel)
        assertFalse(viewModel.uiState.value.showManualDatePicker)
        collector.cancel()
    }

    @Test
    fun `manual date picker opens when metadata does not include date`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_MAIN.fileName] = {
                PhotoMetadataResult(
                    coordinates = -6.2088 to 106.8456,
                    coordinateSource = PhotoMetadataSource.OCR,
                )
            }
        }
        val viewModel = createViewModel(storage = storage, metadataReader = metadataReader)
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, storage.pathFor(PhotoKind.BEFORE_MAIN), PhotoSource.GALLERY)
        flushMainDispatcher()

        assertNull(viewModel.uiState.value.reportDate)
        assertEquals(-6.2088 to 106.8456, viewModel.uiState.value.coordinates)
        assertEquals("Sumber: OCR", viewModel.uiState.value.coordinateSourceLabel)
        assertTrue(viewModel.uiState.value.showManualDatePicker)
        collector.cancel()
    }

    @Test
    fun `selecting manual report date fills date and closes picker`() = runTest {
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.openManualDatePicker()
        viewModel.setManualReportDate(LocalDate.of(2026, 4, 7))
        flushMainDispatcher()

        assertEquals(LocalDate.of(2026, 4, 7), viewModel.uiState.value.reportDate)
        assertEquals("Sumber: Manual", viewModel.uiState.value.dateSourceLabel)
        assertFalse(viewModel.uiState.value.showManualDatePicker)
        collector.cancel()
    }

    @Test
    fun `detail photo does not trigger metadata autofill`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_DETAIL.fileName] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 7),
                    coordinates = -6.2088 to 106.8456,
                    dateSource = PhotoMetadataSource.EXIF,
                    coordinateSource = PhotoMetadataSource.EXIF,
                )
            }
        }
        val viewModel = createViewModel(storage = storage, metadataReader = metadataReader)
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.onPhotoStored(PhotoKind.BEFORE_DETAIL, storage.pathFor(PhotoKind.BEFORE_DETAIL), PhotoSource.GALLERY)
        flushMainDispatcher()

        assertNull(viewModel.uiState.value.reportDate)
        assertNull(viewModel.uiState.value.coordinates)
        assertNull(viewModel.uiState.value.dateSourceLabel)
        assertNull(viewModel.uiState.value.coordinateSourceLabel)
        assertTrue(metadataReader.calls.isEmpty())
        collector.cancel()
    }

    @Test
    fun `save stays disabled while photo metadata is still being parsed`() = runTest {
        val storage = FakePhotoStorageService()
        val deferred = CompletableDeferred<PhotoMetadataResult>()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_MAIN.fileName] = { deferred.await() }
        }
        val viewModel = createViewModel(storage = storage, metadataReader = metadataReader)
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, storage.pathFor(PhotoKind.BEFORE_MAIN), PhotoSource.GALLERY)
        runMainCurrent()

        assertEquals(listOf(PhotoKind.BEFORE_MAIN.fileName), metadataReader.calls)
        assertTrue(viewModel.uiState.value.isReadingPhotoMetadata)

        deferred.complete(PhotoMetadataResult())
        flushMainDispatcher()

        assertFalse(viewModel.uiState.value.isReadingPhotoMetadata)
        collector.cancel()
    }

    @Test
    fun `camera photo fills date from capture time and coordinates from gps`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader()
        val locationService = FakeLocationService(current = -2.83073 to 104.38208)
        val viewModel = AddReportViewModel(
            reportRepository = FakeReportRepository(),
            settingsRepository = FakeSettingsRepository(),
            datasetRepository = FakeDatasetRepository(),
            locationService = locationService,
            photoStorageService = storage,
            photoMetadataReader = metadataReader,
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.onCameraPhotoStored(
            kind = PhotoKind.BEFORE_MAIN,
            relativePath = storage.pathFor(PhotoKind.BEFORE_MAIN),
            capturedAt = java.time.Instant.parse("2026-02-18T03:28:41Z"),
            coordinates = locationService.getCurrentLocation(),
        )
        flushMainDispatcher()

        assertEquals(listOf(PhotoSource.CAMERA), metadataReader.contexts.map { it.photoSource })
        assertEquals("Sumber: Kamera", viewModel.uiState.value.dateSourceLabel)
        assertEquals("Sumber: GPS", viewModel.uiState.value.coordinateSourceLabel)
        assertEquals(-2.83073 to 104.38208, viewModel.uiState.value.coordinates)
        assertNotNull(viewModel.uiState.value.reportDate)
        collector.cancel()
    }

    @Test
    fun `finalize camera capture uses job title watermark and stores camera photo`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader()
        val locationService = FakeLocationService(current = -2.83073 to 104.38208)
        val viewModel = AddReportViewModel(
            reportRepository = FakeReportRepository(),
            settingsRepository = FakeSettingsRepository(jobTitle = "Asisten Divisi"),
            datasetRepository = FakeDatasetRepository(),
            locationService = locationService,
            photoStorageService = storage,
            photoMetadataReader = metadataReader,
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        val tempFile = storage.createTemporaryCaptureFile("draft", PhotoKind.BEFORE_MAIN).apply {
            parentFile?.mkdirs()
            writeText("raw-camera")
        }
        val capturedAt = java.time.Instant.parse("2026-02-18T03:28:41Z")

        viewModel.finalizeCameraCapture(
            kind = PhotoKind.BEFORE_MAIN,
            sourceFile = tempFile,
            capturedAt = capturedAt,
            rotationDegrees = 270,
        )
        flushMainDispatcher()

        assertEquals("Asisten Divisi", storage.lastWatermark?.jobTitle)
        assertEquals(capturedAt, storage.lastWatermark?.capturedAt)
        assertEquals(-2.83073 to 104.38208, storage.lastWatermark?.coordinates)
        assertEquals(270, storage.lastRotationDegrees)
        assertEquals(storage.pathFor(PhotoKind.BEFORE_MAIN), viewModel.uiState.value.photoPaths[PhotoKind.BEFORE_MAIN])
        assertEquals(PhotoSource.CAMERA, viewModel.uiState.value.photoSources[PhotoKind.BEFORE_MAIN])
        collector.cancel()
    }

    @Test
    fun `finalize camera capture falls back to last known location when current gps is null`() = runTest {
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader()
        val locationService = FakeLocationService(
            current = null,
            lastKnown = -2.83073 to 104.38208,
        )
        val viewModel = AddReportViewModel(
            reportRepository = FakeReportRepository(),
            settingsRepository = FakeSettingsRepository(jobTitle = "Asisten Divisi"),
            datasetRepository = FakeDatasetRepository(),
            locationService = locationService,
            photoStorageService = storage,
            photoMetadataReader = metadataReader,
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        val tempFile = storage.createTemporaryCaptureFile("draft", PhotoKind.BEFORE_MAIN).apply {
            parentFile?.mkdirs()
            writeText("raw-camera")
        }

        viewModel.finalizeCameraCapture(
            kind = PhotoKind.BEFORE_MAIN,
            sourceFile = tempFile,
            capturedAt = java.time.Instant.parse("2026-02-18T03:28:41Z"),
            rotationDegrees = 270,
        )
        flushMainDispatcher()

        assertEquals(-2.83073 to 104.38208, storage.lastWatermark?.coordinates)
        assertEquals(-2.83073 to 104.38208, viewModel.uiState.value.coordinates)
        collector.cancel()
    }

    @Test
    fun `save requires criteria text and resolved metadata`() = runTest {
        val repository = FakeReportRepository()
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_MAIN.fileName] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 7),
                    coordinates = -6.2088 to 106.8456,
                    dateSource = PhotoMetadataSource.EXIF,
                    coordinateSource = PhotoMetadataSource.EXIF,
                )
            }
        }
        val viewModel = AddReportViewModel(
            reportRepository = repository,
            settingsRepository = FakeSettingsRepository(),
            datasetRepository = FakeDatasetRepository(listOf("Blok A1")),
            locationService = FakeLocationService(),
            photoStorageService = storage,
            photoMetadataReader = metadataReader,
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.updateBlockCode("Blok A1")
        viewModel.updateFindingTitle("Drainase tersumbat")
        viewModel.saveReport()
        flushMainDispatcher()

        assertNull(repository.createdDraft)
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.updateCriteria("Parit harus bersih dari hambatan.")
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, storage.pathFor(PhotoKind.BEFORE_MAIN), PhotoSource.GALLERY)
        flushMainDispatcher()
        viewModel.saveReport()
        flushMainDispatcher()

        assertNotNull(repository.createdDraft)
        assertEquals("Parit harus bersih dari hambatan.", repository.createdDraft?.criteria)
        collector.cancel()
    }

    @Test
    fun `save stays disabled without block when dataset block options are available`() = runTest {
        val repository = FakeReportRepository()
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_MAIN.fileName] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 7),
                    coordinates = -6.2088 to 106.8456,
                    dateSource = PhotoMetadataSource.EXIF,
                    coordinateSource = PhotoMetadataSource.EXIF,
                )
            }
        }
        val viewModel = AddReportViewModel(
            reportRepository = repository,
            settingsRepository = FakeSettingsRepository(),
            datasetRepository = FakeDatasetRepository(listOf("Blok A1", "Blok A2")),
            locationService = FakeLocationService(),
            photoStorageService = storage,
            photoMetadataReader = metadataReader,
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.updateCriteria("Parit harus bersih dari hambatan.")
        viewModel.updateFindingTitle("Drainase tersumbat")
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, storage.pathFor(PhotoKind.BEFORE_MAIN), PhotoSource.GALLERY)
        flushMainDispatcher()

        assertFalse(viewModel.uiState.value.canSave)
        viewModel.saveReport()
        flushMainDispatcher()

        assertNull(repository.createdDraft)
        collector.cancel()
    }

    @Test
    fun `save can proceed without block when dataset block options are unavailable`() = runTest {
        val repository = FakeReportRepository()
        val storage = FakePhotoStorageService()
        val metadataReader = FakePhotoMetadataReader().apply {
            responses[PhotoKind.BEFORE_MAIN.fileName] = {
                PhotoMetadataResult(
                    reportDate = LocalDate.of(2026, 4, 7),
                    coordinates = -6.2088 to 106.8456,
                    dateSource = PhotoMetadataSource.EXIF,
                    coordinateSource = PhotoMetadataSource.EXIF,
                )
            }
        }
        val viewModel = AddReportViewModel(
            reportRepository = repository,
            settingsRepository = FakeSettingsRepository(),
            datasetRepository = FakeDatasetRepository(),
            locationService = FakeLocationService(),
            photoStorageService = storage,
            photoMetadataReader = metadataReader,
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()
        viewModel.updateCriteria("Parit harus bersih dari hambatan.")
        viewModel.updateFindingTitle("Drainase tersumbat")
        viewModel.onPhotoStored(PhotoKind.BEFORE_MAIN, storage.pathFor(PhotoKind.BEFORE_MAIN), PhotoSource.GALLERY)
        flushMainDispatcher()

        assertTrue(viewModel.uiState.value.canSave)
        viewModel.saveReport()
        flushMainDispatcher()

        assertNotNull(repository.createdDraft)
        assertEquals("", repository.createdDraft?.blockCode)
        collector.cancel()
    }

    @Test
    fun `block options from dataset repository are exposed to ui state`() = runTest {
        val viewModel = createViewModel(datasetRepository = FakeDatasetRepository(listOf("P32", "P33", "Q31")))
        val collector = backgroundScope.launch { viewModel.uiState.collect() }

        flushMainDispatcher()

        assertEquals(listOf("P32", "P33", "Q31"), viewModel.uiState.value.blockOptions)
        collector.cancel()
    }

    private fun createViewModel(
        storage: FakePhotoStorageService = FakePhotoStorageService(),
        metadataReader: FakePhotoMetadataReader = FakePhotoMetadataReader(),
        datasetRepository: FakeDatasetRepository = FakeDatasetRepository(),
        locationService: FakeLocationService = FakeLocationService(),
    ): AddReportViewModel = AddReportViewModel(
        reportRepository = FakeReportRepository(),
        settingsRepository = FakeSettingsRepository(),
        datasetRepository = datasetRepository,
        locationService = locationService,
        photoStorageService = storage,
        photoMetadataReader = metadataReader,
    )

    private fun flushMainDispatcher() {
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()
    }

    private fun runMainCurrent() {
        mainDispatcherRule.dispatcher.scheduler.runCurrent()
    }

    private class FakeReportRepository : ReportRepository {
        var createdDraft: ReportDraft? = null
        var updatedDraft: ReportDraft? = null
        val deletedReportIds = mutableListOf<String>()

        override fun observeReports(status: ReportStatus?): Flow<List<ReportWithPhotos>> = flowOf(emptyList())

        override suspend fun getReport(reportId: String): ReportWithPhotos? = null

        override suspend fun createReport(draft: ReportDraft) {
            createdDraft = draft
        }

        override suspend fun updateReport(draft: ReportDraft) {
            updatedDraft = draft
        }

        override suspend fun deleteReport(reportId: String) {
            deletedReportIds += reportId
        }

        override suspend fun updateReportStatus(reportId: String, status: ReportStatus) = Unit

        override suspend fun upsertImportedBundle(bundle: ImportBundle) = Unit

        override suspend fun ensureSeedData() = Unit
    }

    private class FakeSettingsRepository(
        displayName: String = "Ahmad Sulaiman",
        jobTitle: String = "Inspector",
    ) : SettingsRepository {
        override val userProfile = flowOf(UserProfile(displayName = displayName, jobTitle = jobTitle))
        override val appSettings = flowOf(AppSettings(darkMode = false))

        override suspend fun setDisplayName(value: String) = Unit

        override suspend fun setJobTitle(value: String) = Unit

        override suspend fun setDarkMode(enabled: Boolean) = Unit
    }

    private class FakeDatasetRepository(
        private val blockOptions: List<String> = emptyList(),
    ) : DatasetRepository {
        override fun observeImports(): Flow<List<com.fieldexplorer.domain.model.DatasetImport>> = flowOf(emptyList())

        override fun observeBlockOptions(): Flow<List<String>> = flowOf(blockOptions)

        override suspend fun importDatasetFromUri(uri: Uri): com.fieldexplorer.domain.model.DatasetImport {
            throw UnsupportedOperationException("Not needed in unit tests")
        }

        override suspend fun clearImportedDataset() = Unit
    }

    private class FakeLocationService(
        private val current: Pair<Double, Double>? = -6.1111 to 106.2222,
        private val lastKnown: Pair<Double, Double>? = -6.1111 to 106.2222,
    ) : LocationService {
        override suspend fun getLastKnownLocation(): Pair<Double, Double>? = lastKnown

        override suspend fun getCurrentLocation(): Pair<Double, Double>? = current
    }

    private class FakePhotoStorageService : PhotoStorageService {
        private val root = createTempDirectory(prefix = "field-explorer-photo-test").toFile()
        var lastWatermark: com.fieldexplorer.domain.model.CameraWatermark? = null
        var lastRotationDegrees: Int? = null

        fun pathFor(kind: PhotoKind): String = "reports/draft/${kind.fileName}"

        override fun buildPhotoRelativePath(reportId: String, kind: PhotoKind): String = pathFor(kind)

        override fun resolveRelativePath(relativePath: String): File =
            File(root, relativePath).apply {
                parentFile?.mkdirs()
                if (!exists()) {
                    writeText("photo")
                }
            }

        override fun createCaptureUri(reportId: String, kind: PhotoKind): android.net.Uri {
            throw UnsupportedOperationException("Not needed in unit tests")
        }

        override fun createTemporaryCaptureFile(reportId: String, kind: PhotoKind): File =
            File(root, "tmp/$reportId/${kind.fileName}").apply {
                parentFile?.mkdirs()
            }

        override suspend fun finalizeCameraCapture(
            reportId: String,
            kind: PhotoKind,
            sourceFile: File,
            watermark: com.fieldexplorer.domain.model.CameraWatermark,
            rotationDegrees: Int,
        ): String {
            lastWatermark = watermark
            lastRotationDegrees = rotationDegrees
            val path = buildPhotoRelativePath(reportId, kind)
            val target = resolveRelativePath(path)
            sourceFile.copyTo(target, overwrite = true)
            if (sourceFile.exists()) {
                sourceFile.delete()
            }
            return path
        }

        override suspend fun importImage(reportId: String, kind: PhotoKind, sourceUri: Uri): String {
            val path = buildPhotoRelativePath(reportId, kind)
            resolveRelativePath(path)
            return path
        }

        override suspend fun writeSeedImage(reportId: String, kind: PhotoKind, label: String): String =
            buildPhotoRelativePath(reportId, kind)

        override suspend fun deleteRelativeFiles(relativePaths: List<String>) = Unit

        override suspend fun copyRelativeFileTo(relativePath: String, destination: File) = Unit

        override suspend fun copyImportedMedia(reportId: String, sourceFile: File, outputName: String): String =
            "reports/$reportId/photos/$outputName"
    }

    private class FakePhotoMetadataReader : PhotoMetadataReader {
        val responses = mutableMapOf<String, suspend () -> PhotoMetadataResult>()
        val calls = mutableListOf<String>()
        val contexts = mutableListOf<com.fieldexplorer.domain.model.PhotoMetadataContext>()

        override suspend fun readMetadata(
            file: File,
            context: com.fieldexplorer.domain.model.PhotoMetadataContext,
        ): PhotoMetadataResult {
            calls += file.name
            contexts += context
            return responses[file.name]?.invoke() ?: when (context.photoSource) {
                PhotoSource.CAMERA -> PhotoMetadataResult(
                    reportDate = context.capturedAt?.atZone(java.time.ZoneId.of("Asia/Jakarta"))?.toLocalDate(),
                    coordinates = context.captureCoordinates,
                    dateSource = context.capturedAt?.let { PhotoMetadataSource.CAPTURE_TIME },
                    coordinateSource = context.captureCoordinates?.let { PhotoMetadataSource.GPS },
                )

                else -> PhotoMetadataResult()
            }
        }
    }
}
