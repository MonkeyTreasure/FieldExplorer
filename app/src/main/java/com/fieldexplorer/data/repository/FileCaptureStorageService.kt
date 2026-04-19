package com.fieldexplorer.data.repository

import android.content.Context
import android.os.Environment
import com.fieldexplorer.domain.repository.CaptureStorageService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FileCaptureStorageService(
    context: Context,
) : CaptureStorageService {
    private val imageDirectory = File(
        requireNotNull(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)) {
            "External app storage is unavailable."
        },
        "field_data",
    )

    override fun createTemporaryCaptureFile(): File {
        imageDirectory.mkdirs()
        val stamp = FILE_NAME_FORMAT.format(Date())
        return File(imageDirectory, "temp_$stamp.jpg")
    }

    override suspend fun commitCapture(sourceFile: File, capturedAt: Long): String = withContext(Dispatchers.IO) {
        imageDirectory.mkdirs()
        val targetFile = File(imageDirectory, "capture_${capturedAt}.jpg")
        try {
            sourceFile.copyTo(targetFile, overwrite = true)
            targetFile.absolutePath
        } finally {
            if (sourceFile.exists()) {
                sourceFile.delete()
            }
        }
    }

    override fun resolveImage(path: String): File = File(path)

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        if (imageDirectory.exists()) {
            imageDirectory.walkBottomUp()
                .filter { it != imageDirectory }
                .forEach { it.delete() }
        }
    }

    private companion object {
        val FILE_NAME_FORMAT = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
    }
}
