package com.fieldexplorer.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fieldexplorer.data.local.FieldExplorerDatabase
import com.fieldexplorer.data.local.entity.ReportEntity
import com.fieldexplorer.data.local.entity.ReportPhotoEntity
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.ReportStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportDaoTest {
    private lateinit var database: FieldExplorerDatabase
    private lateinit var dao: ReportDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FieldExplorerDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.reportDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndFilterReportsByStatus() = runTest {
        dao.upsertReport(
            ReportEntity(
                id = "R-1",
                blockCode = "Blok A",
                criteria = "Kriteria A",
                findingTitle = "Temuan A",
                actionPlan = "Aksi A",
                status = ReportStatus.OPEN,
                latitude = -6.2,
                longitude = 106.8,
                reportDate = "2026-04-06",
                createdAt = "2026-04-06T00:00:00Z",
                updatedAt = "2026-04-06T00:00:00Z",
                inspectorName = "Tester",
            ),
        )
        dao.upsertPhotos(
            listOf(
                ReportPhotoEntity(
                    id = "R-1-before",
                    reportId = "R-1",
                    kind = PhotoKind.BEFORE_MAIN,
                    relativePath = "reports/R-1/photos/before_main.jpg",
                    source = PhotoSource.SEED,
                    capturedAt = "2026-04-06T00:00:00Z",
                ),
            ),
        )

        val openReports = dao.observeReportsByStatus(ReportStatus.OPEN).first()

        assertEquals(1, openReports.size)
        assertEquals("R-1", openReports.first().report.id)
        assertEquals(1, openReports.first().photos.size)
    }
}
