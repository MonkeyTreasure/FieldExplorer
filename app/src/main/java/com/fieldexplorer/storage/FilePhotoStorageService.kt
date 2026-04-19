package com.fieldexplorer.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.fieldexplorer.domain.model.CameraWatermark
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.repository.PhotoStorageService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class FilePhotoStorageService(
    private val context: Context,
    private val watermarkRenderer: PhotoWatermarkRenderer = PhotoWatermarkRenderer(),
) : PhotoStorageService {
    private val basePhotoDirectory: File by lazy {
        val externalBase = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        requireNotNull(externalBase) {
            "External picture storage is unavailable for Field Explorer."
        }.resolve("Field Explorer").apply { mkdirs() }
    }

    override fun buildPhotoRelativePath(reportId: String, kind: PhotoKind): String =
        PhotoPathBuilder.build(reportId, kind)

    override fun resolveRelativePath(relativePath: String): File =
        preferredPhotoFile(relativePath).let { preferred ->
            val legacy = File(context.filesDir, relativePath)
            when {
                preferred.exists() -> preferred
                legacy.exists() -> legacy
                else -> preferred
            }
        }

    override fun createCaptureUri(reportId: String, kind: PhotoKind): Uri {
        val targetFile = preferredPhotoFile(buildPhotoRelativePath(reportId, kind)).apply {
            parentFile?.mkdirs()
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile,
        )
    }

    override fun createTemporaryCaptureFile(reportId: String, kind: PhotoKind): File {
        val tempDirectory = basePhotoDirectory.resolve("reports/$reportId/photos/tmp").apply {
            mkdirs()
        }
        return File(
            tempDirectory,
            "${kind.name.lowercase(Locale.US)}_${System.currentTimeMillis()}.jpg",
        )
    }

    override suspend fun finalizeCameraCapture(
        reportId: String,
        kind: PhotoKind,
        sourceFile: File,
        watermark: CameraWatermark,
        rotationDegrees: Int
    ): String = withContext(Dispatchers.IO) {
        val relativePath = buildPhotoRelativePath(reportId, kind)
        val targetFile = preferredPhotoFile(relativePath).apply {
            parentFile?.mkdirs()
        }
        try {
            watermarkRenderer.render(
                sourceFile = sourceFile,
                destinationFile = targetFile,
                watermark = watermark,
                rotationDegrees = rotationDegrees
            )
            relativePath
        } finally {
            if (sourceFile.exists()) {
                sourceFile.delete()
            }
        }
    }

    override suspend fun importImage(reportId: String, kind: PhotoKind, sourceUri: Uri): String =
        withContext(Dispatchers.IO) {
            val relativePath = buildPhotoRelativePath(reportId, kind)
            val targetFile = preferredPhotoFile(relativePath).apply {
                parentFile?.mkdirs()
            }
            context.contentResolver.openInputStream(sourceUri).use { input ->
                requireNotNull(input) { "Unable to read image stream." }
                targetFile.outputStream().use { output -> input.copyTo(output) }
            }
            relativePath
        }

    override suspend fun writeSeedImage(reportId: String, kind: PhotoKind, label: String): String =
        withContext(Dispatchers.IO) {
            val relativePath = buildPhotoRelativePath(reportId, kind)
            val targetFile = preferredPhotoFile(relativePath).apply {
                parentFile?.mkdirs()
            }
            generateSeedBitmap(label).compress(Bitmap.CompressFormat.JPEG, 88, FileOutputStream(targetFile))
            relativePath
        }

    override suspend fun deleteRelativeFiles(relativePaths: List<String>) {
        withContext(Dispatchers.IO) {
            relativePaths
                .distinct()
                .map(::resolveRelativePath)
                .forEach { file ->
                    if (file.exists()) {
                        file.delete()
                    }
                }
        }
    }

    override suspend fun copyRelativeFileTo(relativePath: String, destination: File) {
        withContext(Dispatchers.IO) {
            destination.parentFile?.mkdirs()
            resolveRelativePath(relativePath).inputStream().use { input ->
                destination.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
    }

    override suspend fun copyImportedMedia(reportId: String, sourceFile: File, outputName: String): String =
        withContext(Dispatchers.IO) {
            val relativePath = "reports/$reportId/photos/$outputName"
            val targetFile = preferredPhotoFile(relativePath).apply {
                parentFile?.mkdirs()
            }
            sourceFile.inputStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            relativePath
        }

    private fun generateSeedBitmap(label: String): Bitmap {
        val bitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val hue = (label.uppercase(Locale.getDefault()).hashCode() % 360).toFloat().let {
            if (it < 0) it + 360f else it
        }
        canvas.drawColor(Color.HSVToColor(floatArrayOf(hue, 0.35f, 0.95f)))

        val accentPaint = Paint().apply {
            color = Color.argb(90, 0, 91, 191)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 580f, 1200f, 900f, accentPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 82f
            isFakeBoldText = true
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            isFakeBoldText = true
        }
        canvas.drawText("Field Explorer", 70f, 140f, titlePaint)
        canvas.drawText(label, 70f, 720f, subtitlePaint)
        return bitmap
    }

    private fun preferredPhotoFile(relativePath: String): File =
        basePhotoDirectory.resolve(relativePath)
}
