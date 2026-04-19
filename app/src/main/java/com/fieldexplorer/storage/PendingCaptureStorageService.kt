package com.fieldexplorer.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.fieldexplorer.domain.model.CameraWatermark
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.repository.PhotoStorageService
import com.fieldexplorer.location.AcceptedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PendingCaptureResult(
    val mediaStoreUri: String,
    val internalPhotoPath: String,
)

class PendingCaptureStorageService(
    private val context: Context,
    private val photoStorageService: PhotoStorageService,
    private val watermarkRenderer: PhotoWatermarkRenderer,
) {
    private companion object {
        const val APP_PHOTO_FOLDER = "Field Explorer"
        const val PENDING_FOLDER = "$APP_PHOTO_FOLDER/Pending"
    }

    fun createTemporaryCaptureFile(): File =
        File(context.cacheDir, "quick_capture_${System.currentTimeMillis()}.jpg")

    suspend fun savePendingCapture(
        reportId: String,
        sourceFile: File,
        capturedAt: Long,
        location: AcceptedLocation,
        jobTitle: String,
        rotationDegrees: Int,
    ): PendingCaptureResult = withContext(Dispatchers.IO) {
        val renderedFile = File(context.cacheDir, "pending_${UUID.randomUUID()}.jpg")
        try {
            watermarkRenderer.render(
                sourceFile = sourceFile,
                destinationFile = renderedFile,
                watermark = CameraWatermark(
                    jobTitle = jobTitle,
                    capturedAt = Instant.ofEpochMilli(capturedAt),
                    coordinates = location.latitude to location.longitude,
                ),
                rotationDegrees = rotationDegrees,
            )
            val mediaStoreUri = saveToMediaStore(renderedFile, capturedAt)
            val internalPhotoPath = photoStorageService.copyImportedMedia(
                reportId = reportId,
                sourceFile = renderedFile,
                outputName = PhotoKind.BEFORE_MAIN.fileName,
            )
            PendingCaptureResult(
                mediaStoreUri = mediaStoreUri.toString(),
                internalPhotoPath = internalPhotoPath,
            )
        } finally {
            if (sourceFile.exists()) sourceFile.delete()
            if (renderedFile.exists()) renderedFile.delete()
        }
    }

    private fun saveToMediaStore(renderedFile: File, capturedAt: Long): Uri {
        val displayName = "FE_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(capturedAt))}.jpg"
        val resolver = context.contentResolver
        val legacyOutputFile = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "$PENDING_FOLDER/$displayName",
        )
        legacyOutputFile.parentFile?.let { parent ->
            if (!parent.exists()) {
                check(parent.mkdirs()) { "Unable to create ${parent.absolutePath}" }
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$PENDING_FOLDER")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, legacyOutputFile.absolutePath)
            }
        }
        val uri = requireNotNull(
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values),
        ) { "Unable to create MediaStore record." }
        resolver.openOutputStream(uri)?.use { output ->
            renderedFile.inputStream().use { input -> input.copyTo(output) }
        } ?: error("Unable to write image to MediaStore.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
