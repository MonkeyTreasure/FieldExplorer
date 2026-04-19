package com.fieldexplorer.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.max

private const val COLLAGE_WIDTH_PX = 1600
private const val COLLAGE_PADDING_PX = 56
private const val COLLAGE_PHOTO_GAP_PX = 56
private const val COLLAGE_PHOTO_LABEL_RADIUS_PX = 40f
private const val COLLAGE_PHOTO_CORNER_RADIUS_PX = 36f

suspend fun writeReportCollageJpeg(
    beforeFile: File?,
    afterFile: File?,
    findingSummary: String,
    findingDate: String,
    outputStream: OutputStream,
) = withContext(Dispatchers.IO) {
    val photoSize = ((COLLAGE_WIDTH_PX - (COLLAGE_PADDING_PX * 2) - COLLAGE_PHOTO_GAP_PX) / 2f).toInt()

    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#101828")
        textSize = 46f
        isFakeBoldText = true
    }
    val footerText = listOfNotNull(
        findingDate.takeIf { it.isNotBlank() },
        findingSummary.takeIf { it.isNotBlank() },
    ).joinToString(" | ").ifBlank { "-" }
    val footerLines = footerText.wrapToLines(
        paint = footerPaint,
        maxWidth = COLLAGE_WIDTH_PX - (COLLAGE_PADDING_PX * 2),
        maxLines = 2,
    )
    val lineHeight = footerPaint.fontMetrics.run { ceil(bottom - top).toInt() }
    val footerHeight = footerLines.size * lineHeight
    val collageHeight = COLLAGE_PADDING_PX + photoSize + COLLAGE_PADDING_PX + footerHeight + COLLAGE_PADDING_PX

    val bitmap = Bitmap.createBitmap(COLLAGE_WIDTH_PX, collageHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)

    val beforeRect = RectF(
        COLLAGE_PADDING_PX.toFloat(),
        COLLAGE_PADDING_PX.toFloat(),
        (COLLAGE_PADDING_PX + photoSize).toFloat(),
        (COLLAGE_PADDING_PX + photoSize).toFloat(),
    )
    val afterRect = RectF(
        (COLLAGE_PADDING_PX + photoSize + COLLAGE_PHOTO_GAP_PX).toFloat(),
        COLLAGE_PADDING_PX.toFloat(),
        (COLLAGE_WIDTH_PX - COLLAGE_PADDING_PX).toFloat(),
        (COLLAGE_PADDING_PX + photoSize).toFloat(),
    )

    canvas.drawPhotoPanel(beforeFile, beforeRect, "SEBELUM")
    canvas.drawPhotoPanel(afterFile, afterRect, "SESUDAH")

    var currentY = COLLAGE_PADDING_PX + photoSize + COLLAGE_PADDING_PX + footerPaint.textSize
    footerLines.forEach { line ->
        canvas.drawText(
            line,
            COLLAGE_PADDING_PX.toFloat(),
            currentY,
            footerPaint,
        )
        currentY += lineHeight
    }

    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, outputStream)
    bitmap.recycle()
}

private fun Canvas.drawPhotoPanel(
    file: File?,
    targetRect: RectF,
    label: String,
) {
    val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F2F4F7")
    }
    drawRoundRect(
        targetRect,
        COLLAGE_PHOTO_CORNER_RADIUS_PX,
        COLLAGE_PHOTO_CORNER_RADIUS_PX,
        panelPaint,
    )

    val photoBitmap = file?.takeIf { it.exists() && it.isFile }?.decodeForSquareTarget(targetRect.width().toInt())
    if (photoBitmap != null) {
        val saveId = save()
        clipPath(
            Path().apply {
                addRoundRect(
                    targetRect,
                    COLLAGE_PHOTO_CORNER_RADIUS_PX,
                    COLLAGE_PHOTO_CORNER_RADIUS_PX,
                    Path.Direction.CW,
                )
            },
        )
        drawBitmapCropped(photoBitmap, targetRect)
        restoreToCount(saveId)
        photoBitmap.recycle()
    } else {
        val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#98A2B3")
            textSize = 42f
            textAlign = Paint.Align.CENTER
        }
        drawText(
            "Belum ada foto",
            targetRect.centerX(),
            targetRect.centerY(),
            placeholderPaint,
        )
    }

    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8F000000")
    }
    val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 34f
        isFakeBoldText = true
    }
    val badgePaddingHorizontal = 26f
    val badgePaddingVertical = 18f
    val badgeWidth = badgeTextPaint.measureText(label) + (badgePaddingHorizontal * 2f)
    val badgeHeight = badgeTextPaint.textSize + (badgePaddingVertical * 2f)
    val badgeRect = RectF(
        targetRect.left + 24f,
        targetRect.top + 24f,
        targetRect.left + 24f + badgeWidth,
        targetRect.top + 24f + badgeHeight,
    )
    drawRoundRect(
        badgeRect,
        COLLAGE_PHOTO_LABEL_RADIUS_PX,
        COLLAGE_PHOTO_LABEL_RADIUS_PX,
        badgePaint,
    )
    drawText(
        label,
        badgeRect.left + badgePaddingHorizontal,
        badgeRect.top + badgePaddingVertical + badgeTextPaint.textSize,
        badgeTextPaint,
    )
}

private fun Canvas.drawBitmapCropped(
    bitmap: Bitmap,
    targetRect: RectF,
) {
    val scale = max(
        targetRect.width() / bitmap.width.toFloat(),
        targetRect.height() / bitmap.height.toFloat(),
    )
    val scaledWidth = bitmap.width * scale
    val scaledHeight = bitmap.height * scale
    val left = ((scaledWidth - targetRect.width()) / 2f) / scale
    val top = ((scaledHeight - targetRect.height()) / 2f) / scale
    val sourceRect = Rect(
        left.toInt().coerceAtLeast(0),
        top.toInt().coerceAtLeast(0),
        (bitmap.width - left).toInt().coerceAtMost(bitmap.width),
        (bitmap.height - top).toInt().coerceAtMost(bitmap.height),
    )
    drawBitmap(bitmap, sourceRect, targetRect, Paint(Paint.ANTI_ALIAS_FLAG))
}

private fun File.decodeForSquareTarget(targetSize: Int): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(absolutePath, options)
    val maxDimension = max(options.outWidth, options.outHeight)
    val inSampleSize = max(1, Integer.highestOneBit((maxDimension / targetSize).coerceAtLeast(1)))
    val decodeOptions = BitmapFactory.Options().apply {
        this.inSampleSize = inSampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeFile(absolutePath, decodeOptions) ?: return null
    val oriented = decoded.applyExifOrientation(this)
    if (oriented !== decoded) {
        decoded.recycle()
    }
    return oriented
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

private fun String.wrapToLines(
    paint: Paint,
    maxWidth: Int,
    maxLines: Int,
): List<String> {
    val words = trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return listOf("-")

    val lines = mutableListOf<String>()
    var currentLine = ""
    for (word in words) {
        val candidate = if (currentLine.isBlank()) word else "$currentLine $word"
        if (paint.measureText(candidate) <= maxWidth || currentLine.isBlank()) {
            currentLine = candidate
        } else {
            lines += currentLine
            currentLine = word
            if (lines.size == maxLines - 1) break
        }
    }
    if (lines.size < maxLines && currentLine.isNotBlank()) {
        lines += currentLine
    }
    if (lines.size > maxLines) {
        return lines.take(maxLines)
    }
    if (lines.size == maxLines && words.joinToString(" ") != lines.joinToString(" ")) {
        val lastIndex = lines.lastIndex
        val base = lines[lastIndex].trimEnd()
        var ellipsized = base
        while (paint.measureText("$ellipsized...") > maxWidth && ellipsized.isNotEmpty()) {
            ellipsized = ellipsized.dropLast(1).trimEnd()
        }
        lines[lastIndex] = "$ellipsized..."
    }
    return lines
}
