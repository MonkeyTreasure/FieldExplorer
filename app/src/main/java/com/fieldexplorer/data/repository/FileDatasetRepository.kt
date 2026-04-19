package com.fieldexplorer.data.repository

import android.content.Context
import android.net.Uri
import com.fieldexplorer.data.local.dao.BlockOptionDao
import com.fieldexplorer.data.local.dao.DatasetImportDao
import com.fieldexplorer.data.local.entity.BlockOptionEntity
import com.fieldexplorer.data.local.entity.DatasetImportEntity
import com.fieldexplorer.domain.model.DatasetImport
import com.fieldexplorer.domain.repository.DatasetRepository
import com.fieldexplorer.util.toInstant
import com.fieldexplorer.util.toStorageString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID

class FileDatasetRepository(
    private val context: Context,
    private val datasetImportDao: DatasetImportDao,
    private val blockOptionDao: BlockOptionDao,
) : DatasetRepository {

    override fun observeImports(): Flow<List<DatasetImport>> =
        datasetImportDao.observeImports().map { items -> items.map(DatasetImportEntity::toDomain) }

    override fun observeBlockOptions(): Flow<List<String>> =
        blockOptionDao.observeBlockOptions().map { items ->
            items
                .map(BlockOptionEntity::value)
                .sortedWith(blockOptionComparator())
        }

    override suspend fun importDatasetFromUri(uri: Uri): DatasetImport = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val name = resolveDisplayName(uri) ?: "dataset-$id.bin"
        val storedName = "${Instant.now().epochSecond}_$name"
        val destination = File(context.filesDir, "imports/$storedName").apply {
            parentFile?.mkdirs()
        }
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Unable to open dataset file." }
            destination.outputStream().use { output -> input.copyTo(output) }
        }
        runCatching {
            val blockOptions = parseBlockOptionsFromCsv(destination)
            require(blockOptions.isNotEmpty()) { "Kolom Blok tidak ditemukan atau tidak berisi data valid." }
            clearExistingImports()

            val entity = DatasetImportEntity(
                id = id,
                originalFileName = name,
                storedFileName = storedName,
                importedAt = Instant.now().toStorageString(),
                notes = "${blockOptions.size} blok aktif berhasil dimuat.",
            )
            datasetImportDao.upsertImport(entity)
            blockOptionDao.clearAll()
            blockOptionDao.upsertAll(
                blockOptions.map { block ->
                    BlockOptionEntity(
                        value = block,
                        sourceImportId = id,
                    )
                },
            )
            entity.toDomain()
        }.getOrElse { error ->
            if (destination.exists()) {
                destination.delete()
            }
            throw error
        }
    }

    override suspend fun clearImportedDataset() = withContext(Dispatchers.IO) {
        clearExistingImports()
    }

    private fun resolveDisplayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }

    private suspend fun clearExistingImports() {
        datasetImportDao.getAllImports().forEach { item ->
            File(context.filesDir, "imports/${item.storedFileName}")
                .takeIf(File::exists)
                ?.delete()
        }
        datasetImportDao.clearAll()
        blockOptionDao.clearAll()
    }
}

internal fun parseBlockOptionsFromCsv(file: File): List<String> {
    val lines = file.readLines()
    if (lines.isEmpty()) return emptyList()

    val header = parseCsvRow(lines.first())
    val blockIndex = header.indexOfFirst(String::isBlockColumnHeader)
    if (blockIndex == -1) return emptyList()

    return lines
        .drop(1)
        .asSequence()
        .map(::parseCsvRow)
        .mapNotNull { row -> row.getOrNull(blockIndex)?.trim()?.takeIf { it.isNotBlank() } }
        .distinct()
        .sortedWith(blockOptionComparator())
        .toList()
}

internal fun blockOptionComparator(): Comparator<String> = Comparator { left, right ->
    val leftKey = left.toNaturalBlockSortKey()
    val rightKey = right.toNaturalBlockSortKey()

    compareValuesBy(
        leftKey,
        rightKey,
        { it.prefix.lowercase() },
        { it.number ?: Int.MAX_VALUE },
        { it.raw.lowercase() },
    )
}

private data class NaturalBlockSortKey(
    val raw: String,
    val prefix: String,
    val number: Int?,
)

private fun String.toNaturalBlockSortKey(): NaturalBlockSortKey {
    val normalized = trim()
    val match = Regex("""^(.*?)(\d+)$""").matchEntire(normalized)
    val prefix = match?.groupValues?.get(1)?.trim().orEmpty().ifBlank { normalized }
    val number = match?.groupValues?.getOrNull(2)?.toIntOrNull()
    return NaturalBlockSortKey(
        raw = normalized,
        prefix = prefix,
        number = number,
    )
}

private fun String.isBlockColumnHeader(): Boolean {
    val normalized = lowercase().replace(Regex("[^a-z0-9]"), "")
    return normalized in setOf(
        "blok",
        "block",
        "kodeblok",
        "kodeblock",
        "namablok",
        "namablock",
        "blockcode",
        "blokcode",
        "bloktemuan",
        "blocktemuan",
    ) || normalized.contains("blok") || normalized.contains("block")
}

private fun parseCsvRow(line: String): List<String> {
    val values = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false

    line.forEach { char ->
        when {
            char == '"' -> inQuotes = !inQuotes
            char == ',' && !inQuotes -> {
                values += current.toString()
                current.clear()
            }

            else -> current.append(char)
        }
    }
    values += current.toString()
    return values.map { value -> value.trim().trim('"') }
}
