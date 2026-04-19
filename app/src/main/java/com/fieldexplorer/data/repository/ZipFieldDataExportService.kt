package com.fieldexplorer.data.repository

import android.content.ContentResolver
import android.net.Uri
import com.fieldexplorer.data.local.dao.FieldDataDao
import com.fieldexplorer.domain.model.FieldDataExportBundle
import com.fieldexplorer.domain.model.FieldDataExportItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipFieldDataExportService(
    private val fieldDataDao: FieldDataDao,
    private val contentResolver: ContentResolver,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    suspend fun exportAll(destinationUri: Uri): String = withContext(Dispatchers.IO) {
        val items = fieldDataDao.getAll()
        contentResolver.openOutputStream(destinationUri)?.use { outputStream ->
            ZipOutputStream(outputStream).use { zip ->
                val bundle = FieldDataExportBundle(
                    exportedAt = System.currentTimeMillis(),
                    items = items.map { item ->
                        FieldDataExportItem(
                            id = item.id,
                            imageFileName = File(item.imagePath).name,
                            latitude = item.latitude,
                            longitude = item.longitude,
                            accuracy = item.accuracy,
                            timestamp = item.timestamp,
                            status = item.status.name,
                            parentId = item.parentId,
                            category = item.category,
                            description = item.description,
                            actionPlan = item.actionPlan,
                            block = item.block,
                        )
                    },
                )
                zip.putNextEntry(ZipEntry("field_data.json"))
                zip.write(json.encodeToString(bundle).encodeToByteArray())
                zip.closeEntry()

                items.forEach { item ->
                    val imageFile = File(item.imagePath)
                    if (!imageFile.exists()) return@forEach
                    zip.putNextEntry(ZipEntry("images/${imageFile.name}"))
                    BufferedInputStream(imageFile.inputStream()).use { input ->
                        input.copyTo(zip)
                    }
                    zip.closeEntry()
                }
            }
        } ?: error("Unable to create export file.")
        "${items.size} item(s)"
    }
}
