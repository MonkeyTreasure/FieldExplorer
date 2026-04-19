package com.fieldexplorer.metadata

import com.fieldexplorer.domain.model.PhotoMetadataContext
import com.fieldexplorer.domain.model.PhotoMetadataResult
import com.fieldexplorer.domain.model.PhotoMetadataSource
import com.fieldexplorer.domain.model.PhotoSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class PhotoMetadataReaderServiceTest {
    @Test
    fun `buildExifMetadata maps exif date and coordinates`() {
        val result = PhotoMetadataParsers.buildExifMetadata(
            dateTimeOriginal = "2026:04:07 10:32:12",
            dateTimeFallback = null,
            latLong = doubleArrayOf(-6.2088, 106.8456),
            zoneId = ZoneId.of("Asia/Jakarta"),
        )

        assertEquals(LocalDate.of(2026, 4, 7), result.reportDate)
        assertEquals(-6.2088 to 106.8456, result.coordinates)
        assertEquals(PhotoMetadataSource.EXIF, result.dateSource)
        assertEquals(PhotoMetadataSource.EXIF, result.coordinateSource)
    }

    @Test
    fun `gallery watermark metadata is preferred before exif`() = runTest {
        val reader = DefaultPhotoMetadataReader(
            textRecognizer = FakeTextRecognizer(
                """
                18.02.2026, 10.28.41
                -02.83073° +104.38208°
                """.trimIndent(),
            ),
            exifReader = { _, zoneId ->
                PhotoMetadataParsers.buildExifMetadata(
                    dateTimeOriginal = "2026:04:05 08:15:00",
                    dateTimeFallback = null,
                    latLong = doubleArrayOf(-6.2088, 106.8456),
                    zoneId = zoneId,
                )
            },
            zoneId = ZoneId.of("Asia/Jakarta"),
        )

        val file = File.createTempFile("photo-metadata", ".jpg").apply {
            writeText("placeholder")
            deleteOnExit()
        }
        val result = reader.readMetadata(
            file = file,
            context = PhotoMetadataContext(photoSource = PhotoSource.GALLERY),
        )

        assertEquals(LocalDate.of(2026, 2, 18), result.reportDate)
        assertEquals(PhotoMetadataSource.OCR, result.dateSource)
        assertEquals(-2.83073 to 104.38208, result.coordinates)
        assertEquals(PhotoMetadataSource.OCR, result.coordinateSource)
    }

    @Test
    fun `ocr parsers read supported date and coordinate formats`() {
        assertEquals(LocalDate.of(2026, 4, 7), PhotoMetadataParsers.parseDateFromText("Tanggal 07/04/2026"))
        assertEquals(LocalDate.of(2026, 4, 7), PhotoMetadataParsers.parseDateFromText("Date 2026-04-07"))
        assertEquals(LocalDate.of(2026, 2, 18), PhotoMetadataParsers.parseDateFromText("18.02.2026, 10.28.41"))
        assertEquals(-6.2088 to 106.8456, PhotoMetadataParsers.parseCoordinatesFromText("Koordinat -6.2088, 106.8456"))
        assertEquals(-2.83073 to 104.38208, PhotoMetadataParsers.parseCoordinatesFromText("-02.83073° +104.38208°"))
        assertNull(PhotoMetadataParsers.parseCoordinatesFromText("Koordinat tidak tersedia"))
    }

    @Test
    fun `camera metadata uses capture time and GPS coordinates`() = runTest {
        val reader = DefaultPhotoMetadataReader(
            textRecognizer = FakeTextRecognizer("18.02.2026, 10.28.41"),
            exifReader = { _, _ -> PhotoMetadataResult() },
            zoneId = ZoneId.of("Asia/Jakarta"),
        )

        val file = File.createTempFile("camera-metadata", ".jpg").apply {
            writeText("placeholder")
            deleteOnExit()
        }
        val result = reader.readMetadata(
            file = file,
            context = PhotoMetadataContext(
                photoSource = PhotoSource.CAMERA,
                capturedAt = java.time.Instant.parse("2026-02-18T03:28:41Z"),
                captureCoordinates = -2.83073 to 104.38208,
            ),
        )

        assertEquals(LocalDate.of(2026, 2, 18), result.reportDate)
        assertEquals(PhotoMetadataSource.CAPTURE_TIME, result.dateSource)
        assertEquals(-2.83073 to 104.38208, result.coordinates)
        assertEquals(PhotoMetadataSource.GPS, result.coordinateSource)
    }

    private class FakeTextRecognizer(
        private val text: String?,
    ) : ImageTextRecognizer {
        override suspend fun recognizeText(file: File): String? = text
    }
}
