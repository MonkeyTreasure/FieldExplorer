package com.fieldexplorer.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import com.fieldexplorer.domain.model.CameraWatermark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class PhotoWatermarkRenderer(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    suspend fun render(
        sourceFile: File,
        destinationFile: File,
        watermark: CameraWatermark,
        rotationDegrees: Int,
    ) = withContext(Dispatchers.IO) {
        val normalizedRotationDegrees = rotationDegrees.normalizeToSupportedCameraRotation()
        val decoded = requireNotNull(BitmapFactory.decodeFile(sourceFile.absolutePath)) {
            "Unable to decode camera image ${sourceFile.absolutePath}"
        }
        val oriented = decoded.applyExifOrientation(sourceFile)
        if (oriented !== decoded) {
            decoded.recycle()
        }

        val normalizedForCapture = oriented.normalizeToCaptureRotation(normalizedRotationDegrees)
        if (normalizedForCapture !== oriented) {
            oriented.recycle()
        }

        val output = normalizedForCapture.copy(Bitmap.Config.ARGB_8888, true)
        normalizedForCapture.recycle()

        Canvas(output).drawWatermark(
            width = output.width,
            height = output.height,
            watermark = watermark,
            zoneId = zoneId,
            rotationDegrees = normalizedRotationDegrees,
        )

        destinationFile.parentFile?.mkdirs()
        FileOutputStream(destinationFile).use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, 92, stream)
        }
        output.recycle()

        copyExifAttributes(
            sourceFile = sourceFile,
            destinationFile = destinationFile,
            watermark = watermark,
        )
    }
}

private fun Bitmap.normalizeToCaptureRotation(rotationDegrees: Int): Bitmap {
    val shouldBeLandscape = rotationDegrees == 90
    val isLandscape = width >= height
    if (shouldBeLandscape == isLandscape) return this

    val rotateBy = 90f
    return Bitmap.createBitmap(
        this,
        0,
        0,
        width,
        height,
        Matrix().apply { postRotate(rotateBy) },
        true,
    )
}

private fun Int.normalizeToSupportedCameraRotation(): Int = when (this) {
    90, 270 -> 90
    else -> 0
}

internal object PhotoWatermarkSpec {
    private val timestampFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH.mm.ss", Locale.US)

    fun normalizeJobTitle(jobTitle: String): String = jobTitle.trim().ifBlank { "Field Explorer" }

    fun formatTimestamp(capturedAt: Instant, zoneId: ZoneId): String =
        timestampFormatter.format(capturedAt.atZone(zoneId))

    fun formatCoordinates(coordinates: Pair<Double, Double>?): String =
        coordinates?.let { (latitude, longitude) ->
            String.format(Locale.US, "%+.5f\u00B0 %+.5f\u00B0", latitude, longitude)
        } ?: "-"

}

internal object PhotoWatermarkLayout {
    const val footerHeightRatio = 0.155f
    const val footerMinHeightFromWidthRatio = 0.095f
    const val leftPaddingRatio = 0.03f
    const val textTopPaddingRatio = 0.28f
    const val titleFontWidthRatio = 0.0375f
    const val detailFontWidthRatio = 0.033f
    const val lineGapMultiplier = 1.18f
}

private fun Bitmap.applyExifOrientation(sourceFile: File): Bitmap {
    val exif = runCatching { ExifInterface(sourceFile) }.getOrNull() ?: return this
    val orientation = exif.getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL,
    )
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }

        else -> return this
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

private fun Canvas.drawWatermark(
    width: Int,
    height: Int,
    watermark: CameraWatermark,
    zoneId: ZoneId,
    rotationDegrees: Int,
) {
    save()
    // The source bitmap has already been normalized via EXIF orientation before
    // drawing the watermark, so the footer should always be anchored to the
    // logical bottom edge of the normalized frame.
    @Suppress("UNUSED_VARIABLE")
    val normalizedRotationDegrees = rotationDegrees
    val footerHeight = (height * PhotoWatermarkLayout.footerHeightRatio)
        .roundToInt()
        .coerceAtLeast((width * PhotoWatermarkLayout.footerMinHeightFromWidthRatio).roundToInt())
    val footerTop = (height - footerHeight).toFloat()
    val leftPadding = width * PhotoWatermarkLayout.leftPaddingRatio
    val topPadding = footerTop + footerHeight * PhotoWatermarkLayout.textTopPaddingRatio

    drawRect(
        0f,
        footerTop,
        width.toFloat(),
        height.toFloat(),
        Paint().apply { color = Color.WHITE },
    )

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#202124")
        textSize = width * PhotoWatermarkLayout.titleFontWidthRatio
        isFakeBoldText = false
    }
    val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#202124")
        textSize = width * PhotoWatermarkLayout.detailFontWidthRatio
    }

    val firstLine = PhotoWatermarkSpec.normalizeJobTitle(watermark.jobTitle)
    val secondLine = PhotoWatermarkSpec.formatTimestamp(watermark.capturedAt, zoneId)
    val thirdLine = PhotoWatermarkSpec.formatCoordinates(watermark.coordinates)
    val lineGap = detailPaint.textSize * PhotoWatermarkLayout.lineGapMultiplier

    drawText(firstLine, leftPadding, topPadding, labelPaint)
    drawText(secondLine, leftPadding, topPadding + lineGap, detailPaint)
    drawText(thirdLine, leftPadding, topPadding + (lineGap * 2f), detailPaint)
    restore()
}

private fun copyExifAttributes(
    sourceFile: File,
    destinationFile: File,
    watermark: CameraWatermark,
) {
    val sourceExif = runCatching { ExifInterface(sourceFile) }.getOrNull() ?: return
    val destinationExif = runCatching { ExifInterface(destinationFile.absolutePath) }.getOrNull() ?: return
    val tagsToCopy = listOf(
        ExifInterface.TAG_APERTURE_VALUE,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_IMAGE_LENGTH,
        ExifInterface.TAG_IMAGE_WIDTH,
        ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_WHITE_BALANCE,
    )
    tagsToCopy.forEach { tag ->
        sourceExif.getAttribute(tag)?.let { value ->
            destinationExif.setAttribute(tag, value)
        }
    }

    val exifTimestamp = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
        .format(watermark.capturedAt.atZone(ZoneId.systemDefault()))
    destinationExif.setAttribute(ExifInterface.TAG_DATETIME, exifTimestamp)
    destinationExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifTimestamp)
    destinationExif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, exifTimestamp)
    destinationExif.setAttribute(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL.toString(),
    )
    watermark.coordinates?.let { (latitude, longitude) ->
        destinationExif.setLatLong(latitude, longitude)
    } ?: run {
        sourceExif.latLong?.takeIf { it.size >= 2 }?.let { latLong ->
            destinationExif.setLatLong(latLong[0], latLong[1])
        }
    }
    destinationExif.saveAttributes()
}
