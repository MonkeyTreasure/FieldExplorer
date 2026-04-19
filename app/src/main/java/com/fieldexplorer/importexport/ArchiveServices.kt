package com.fieldexplorer.importexport

import android.content.Context
import android.net.Uri
import com.fieldexplorer.domain.model.ImportBundle
import com.fieldexplorer.domain.model.ReportPhotoDraft
import com.fieldexplorer.domain.repository.ExportService
import com.fieldexplorer.domain.repository.ImportService
import com.fieldexplorer.domain.repository.PhotoStorageService
import com.fieldexplorer.domain.repository.ReportRepository
import com.fieldexplorer.util.toExportFileStamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ArchiveExportService(
    private val context: Context,
    private val reportRepository: ReportRepository,
    private val photoStorageService: PhotoStorageService,
    private val codec: ReportMarkdownCodec,
) : ExportService {

    override suspend fun exportAllReports(destinationUri: Uri): String = withContext(Dispatchers.IO) {
        val reports = reportRepository.observeReports().first()
        context.contentResolver.openOutputStream(destinationUri)?.use { baseStream ->
            ZipOutputStream(baseStream).use { zip ->
                val manifestEntries = mutableListOf<ManifestJsonEntry>()
                reports.forEach { reportWithPhotos ->
                    val bundle = ImportBundle(
                        report = reportWithPhotos.report,
                        photos = reportWithPhotos.photos.map {
                            ReportPhotoDraft(
                                kind = it.kind,
                                relativePath = it.relativePath,
                                source = it.source,
                                capturedAt = it.capturedAt,
                            )
                        },
                    )
                    val markdownPath = "reports/${reportWithPhotos.report.id}.md"
                    zip.putNextEntry(ZipEntry(markdownPath))
                    zip.write(codec.encode(bundle).toByteArray())
                    zip.closeEntry()

                    val mediaPaths = mutableListOf<String>()
                    reportWithPhotos.photos.forEach { photo ->
                        val fileName = File(photo.relativePath).name
                        val mediaPath = "media/${reportWithPhotos.report.id}/$fileName"
                        val temp = File.createTempFile("export-", fileName, context.cacheDir)
                        photoStorageService.copyRelativeFileTo(photo.relativePath, temp)
                        zip.putNextEntry(ZipEntry(mediaPath))
                        temp.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                        temp.delete()
                        mediaPaths += mediaPath
                    }

                    manifestEntries += ManifestJsonEntry(
                        reportId = reportWithPhotos.report.id,
                        markdownPath = markdownPath,
                        mediaPaths = mediaPaths,
                    )
                }

                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(
                    Json.encodeToString(
                        ManifestJson(
                            version = 1,
                            exportedAt = Instant.now().toString(),
                            entries = manifestEntries,
                        ),
                    ).toByteArray(),
                )
                zip.closeEntry()
            }
        } ?: error("Unable to open export destination.")

        "field-explorer-export-${Instant.now().toExportFileStamp()}$FIELD_EXPLORER_ARCHIVE_EXTENSION"
    }
}

class ArchiveImportService(
    private val context: Context,
    private val reportRepository: ReportRepository,
    private val photoStorageService: PhotoStorageService,
    private val codec: ReportMarkdownCodec,
) : ImportService {

    override suspend fun importArchive(sourceUri: Uri): Int = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "import-${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        val extracted = mutableMapOf<String, File>()
        context.contentResolver.openInputStream(sourceUri)?.use { baseStream ->
            ZipInputStream(baseStream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val target = File(tempDir, entry.name).apply {
                            parentFile?.mkdirs()
                        }
                        target.outputStream().use { zip.copyTo(it) }
                        extracted[entry.name] = target
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: error("Unable to read import archive.")

        val manifestFile = extracted["manifest.json"] ?: error("manifest.json missing from archive.")
        val manifest = Json.decodeFromString<ManifestJson>(manifestFile.readText())
        require(manifest.version == 1) { "Unsupported archive version." }

        manifest.entries.forEach { entry ->
            val markdownFile = extracted[entry.markdownPath] ?: error("Markdown file ${entry.markdownPath} missing.")
            val decoded = codec.decode(markdownFile.readText())
            val updatedPhotos = decoded.photos.map { photo ->
                val sourceFile = extracted["media/${decoded.report.id}/${File(photo.relativePath).name}"]
                    ?: extracted[photo.relativePath]
                    ?: error("Media file for ${photo.kind} missing.")
                photo.copy(
                    relativePath = photoStorageService.copyImportedMedia(
                        reportId = decoded.report.id,
                        sourceFile = sourceFile,
                        outputName = File(photo.relativePath).name,
                    ),
                )
            }
            reportRepository.upsertImportedBundle(decoded.copy(photos = updatedPhotos))
        }
        tempDir.deleteRecursively()
        manifest.entries.size
    }
}

@Serializable
data class ManifestJson(
    val version: Int,
    val exportedAt: String,
    val entries: List<ManifestJsonEntry>,
)

@Serializable
data class ManifestJsonEntry(
    val reportId: String,
    val markdownPath: String,
    val mediaPaths: List<String>,
)
