package com.fieldexplorer.metadata

import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import com.fieldexplorer.domain.model.PhotoMetadataContext
import com.fieldexplorer.domain.model.PhotoMetadataResult
import com.fieldexplorer.domain.model.PhotoMetadataSource
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.repository.PhotoMetadataReader
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

internal interface ImageTextRecognizer {
    suspend fun recognizeText(file: File): String?
}

internal class MlKitImageTextRecognizer(
    private val recognizer: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
) : ImageTextRecognizer {
    override suspend fun recognizeText(file: File): String? = withContext(Dispatchers.IO) {
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@withContext null
        val image = InputImage.fromBitmap(bitmap, 0)
        suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    continuation.resume(result.text)
                }
                .addOnFailureListener {
                    continuation.resume(null)
                }
        }
    }
}

class DefaultPhotoMetadataReader internal constructor(
    private val textRecognizer: ImageTextRecognizer = MlKitImageTextRecognizer(),
    private val exifReader: (File, ZoneId) -> PhotoMetadataResult = ::readExifMetadata,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : PhotoMetadataReader {

    override suspend fun readMetadata(
        file: File,
        context: PhotoMetadataContext,
    ): PhotoMetadataResult {
        if (!file.exists() || !file.isFile) return PhotoMetadataResult()
        if (context.photoSource == PhotoSource.CAMERA) {
            val captureDate = context.capturedAt?.atZone(zoneId)?.toLocalDate()
            return PhotoMetadataResult(
                reportDate = captureDate,
                coordinates = context.captureCoordinates,
                dateSource = captureDate?.let { PhotoMetadataSource.CAPTURE_TIME },
                coordinateSource = context.captureCoordinates?.let { PhotoMetadataSource.GPS },
            )
        }

        val recognizedText = runCatching { textRecognizer.recognizeText(file) }.getOrNull().orEmpty()
        val ocrDate = recognizedText.takeIf(String::isNotBlank)?.let(PhotoMetadataParsers::parseDateFromText)
        val ocrCoordinates = recognizedText.takeIf(String::isNotBlank)?.let(PhotoMetadataParsers::parseCoordinatesFromText)

        if (ocrDate != null && ocrCoordinates != null) {
            return PhotoMetadataResult(
                reportDate = ocrDate,
                coordinates = ocrCoordinates,
                dateSource = PhotoMetadataSource.OCR,
                coordinateSource = PhotoMetadataSource.OCR,
            )
        }

        val exifMetadata = withContext(Dispatchers.IO) {
            runCatching { exifReader(file, zoneId) }.getOrDefault(PhotoMetadataResult())
        }
        return PhotoMetadataResult(
            reportDate = ocrDate ?: exifMetadata.reportDate,
            coordinates = ocrCoordinates ?: exifMetadata.coordinates,
            dateSource = ocrDate?.let { PhotoMetadataSource.OCR } ?: exifMetadata.dateSource,
            coordinateSource = ocrCoordinates?.let { PhotoMetadataSource.OCR } ?: exifMetadata.coordinateSource,
        )
    }
}

internal object PhotoMetadataParsers {
    private val exifDateFormatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
    private val monthNames = mapOf(
        "jan" to 1,
        "january" to 1,
        "januari" to 1,
        "feb" to 2,
        "february" to 2,
        "februari" to 2,
        "mar" to 3,
        "march" to 3,
        "maret" to 3,
        "apr" to 4,
        "april" to 4,
        "mei" to 5,
        "may" to 5,
        "jun" to 6,
        "june" to 6,
        "juni" to 6,
        "jul" to 7,
        "july" to 7,
        "juli" to 7,
        "aug" to 8,
        "august" to 8,
        "agu" to 8,
        "agustus" to 8,
        "sep" to 9,
        "sept" to 9,
        "september" to 9,
        "oct" to 10,
        "okt" to 10,
        "october" to 10,
        "oktober" to 10,
        "nov" to 11,
        "november" to 11,
        "dec" to 12,
        "des" to 12,
        "december" to 12,
        "desember" to 12,
    )

    private val namedMonthDateRegex = Regex("""(?i)\b(\d{1,2})\s+([a-z]{3,9})\s+(\d{4})\b""")
    private val dotDateRegex = Regex("""\b(\d{1,2})\.(\d{1,2})\.(\d{4})\b""")
    private val slashDateRegex = Regex("""\b(\d{1,2})[/-](\d{1,2})[/-](\d{4})\b""")
    private val isoDateRegex = Regex("""\b(\d{4})[/-](\d{1,2})[/-](\d{1,2})\b""")
    private val coordinateRegex = Regex("""([-+]?\d{1,2}\.\d{4,})\s*[°º]?\s*[,;\s]\s*([-+]?\d{1,3}\.\d{4,})\s*[°º]?""")

    fun buildExifMetadata(
        dateTimeOriginal: String?,
        dateTimeFallback: String?,
        latLong: DoubleArray?,
        zoneId: ZoneId,
    ): PhotoMetadataResult {
        val date = parseExifTimestamp(dateTimeOriginal ?: dateTimeFallback, zoneId)
        val coordinates = latLong
            ?.takeIf { it.size >= 2 }
            ?.let { it[0] to it[1] }

        return PhotoMetadataResult(
            reportDate = date,
            coordinates = coordinates,
            dateSource = date?.let { PhotoMetadataSource.EXIF },
            coordinateSource = coordinates?.let { PhotoMetadataSource.EXIF },
        )
    }

    fun parseExifTimestamp(value: String?, zoneId: ZoneId): LocalDate? {
        if (value.isNullOrBlank()) return null
        return runCatching {
            LocalDateTime.parse(value.trim(), exifDateFormatter)
                .atZone(zoneId)
                .toLocalDate()
        }.getOrNull()
    }

    fun parseDateFromText(value: String): LocalDate? {
        val normalized = normalizeText(value)
        namedMonthDateRegex.find(normalized)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@let
            val month = monthNames[match.groupValues[2].lowercase(Locale.getDefault())] ?: return@let
            val year = match.groupValues[3].toIntOrNull() ?: return@let
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        dotDateRegex.find(normalized)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            val year = match.groupValues[3].toIntOrNull() ?: return@let
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        slashDateRegex.find(normalized)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            val year = match.groupValues[3].toIntOrNull() ?: return@let
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        isoDateRegex.find(normalized)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            val day = match.groupValues[3].toIntOrNull() ?: return@let
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        return null
    }

    fun parseCoordinatesFromText(value: String): Pair<Double, Double>? {
        return coordinateRegex.find(normalizeCoordinatesText(normalizeText(value)))
            ?.groupValues
            ?.drop(1)
            ?.mapNotNull { it.toDoubleOrNull() }
            ?.takeIf { it.size == 2 }
            ?.let { values ->
                val latitude = values[0]
                val longitude = values[1]
                if (latitude in -90.0..90.0 && longitude in -180.0..180.0) {
                    latitude to longitude
                } else {
                    null
                }
            }
    }

    private fun normalizeCoordinatesText(value: String): String = value
        .replace("\u00C2", "")
        .replace("\u00B0", " ")
        .replace("\u00BA", " ")

    private fun normalizeText(value: String): String = value
        .replace("Â", "")
        .replace('\u2212', '-')
        .replace("°", " ")
        .replace("º", " ")
        .replace(Regex("""[ \t]+"""), " ")
}

private fun readExifMetadata(file: File, zoneId: ZoneId): PhotoMetadataResult {
    val exif = ExifInterface(file)
    return PhotoMetadataParsers.buildExifMetadata(
        dateTimeOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
        dateTimeFallback = exif.getAttribute(ExifInterface.TAG_DATETIME),
        latLong = exif.latLong,
        zoneId = zoneId,
    )
}
