package com.fieldexplorer.importexport

import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.Report
import com.fieldexplorer.domain.model.ReportStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ImportMergePolicyTest {
    @Test
    fun `existing report keeps original createdAt while updating payload`() {
        val existing = Report(
            id = "R-1",
            blockCode = "Blok Lama",
            criteria = "Kriteria lama",
            findingTitle = "Temuan lama",
            actionPlan = "Aksi lama",
            status = ReportStatus.OPEN,
            latitude = 0.0,
            longitude = 0.0,
            reportDate = LocalDate.of(2026, 4, 1),
            createdAt = Instant.parse("2026-04-01T00:00:00Z"),
            updatedAt = Instant.parse("2026-04-01T00:00:00Z"),
            inspectorName = "Ahmad",
        )
        val incoming = ImportBundle(
            report = existing.copy(
                blockCode = "Blok Baru",
                updatedAt = Instant.parse("2026-04-06T00:00:00Z"),
            ),
            photos = emptyList(),
        )

        val merged = ImportMergePolicy.merge(existing, incoming)

        assertEquals(existing.createdAt, merged.report.createdAt)
        assertEquals("Blok Baru", merged.report.blockCode)
        assertTrue(merged.report.updatedAt >= incoming.report.updatedAt)
    }
}
