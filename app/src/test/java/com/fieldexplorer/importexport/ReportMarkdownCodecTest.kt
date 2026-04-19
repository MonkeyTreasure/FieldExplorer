package com.fieldexplorer.importexport

import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.Report
import com.fieldexplorer.domain.model.ReportPhotoDraft
import com.fieldexplorer.domain.model.ReportStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ReportMarkdownCodecTest {
    private val codec = ReportMarkdownCodec()

    @Test
    fun `encode and decode keep report identity`() {
        val bundle = ImportBundle(
            report = Report(
                id = "R-100",
                blockCode = "Blok A1",
                criteria = "Area harus bersih dan aman.",
                findingTitle = "Vegetasi liar",
                actionPlan = "Bersihkan area dan inspeksi ulang.",
                status = ReportStatus.PROGRESS,
                latitude = -6.2,
                longitude = 106.8,
                reportDate = LocalDate.of(2026, 4, 6),
                createdAt = Instant.parse("2026-04-06T01:00:00Z"),
                updatedAt = Instant.parse("2026-04-06T02:00:00Z"),
                inspectorName = "Andi",
            ),
            photos = listOf(
                ReportPhotoDraft(
                    kind = PhotoKind.BEFORE_MAIN,
                    relativePath = "reports/R-100/photos/before_main.jpg",
                    source = PhotoSource.CAMERA,
                    capturedAt = Instant.parse("2026-04-06T01:05:00Z"),
                ),
            ),
        )

        val decoded = codec.decode(codec.encode(bundle))

        assertEquals(bundle.report.id, decoded.report.id)
        assertEquals(bundle.report.blockCode, decoded.report.blockCode)
        assertEquals(bundle.report.criteria, decoded.report.criteria)
        assertEquals(bundle.report.findingTitle, decoded.report.findingTitle)
        assertEquals(bundle.report.status, decoded.report.status)
        assertEquals(bundle.photos.first().relativePath, decoded.photos.first().relativePath)
    }
}
