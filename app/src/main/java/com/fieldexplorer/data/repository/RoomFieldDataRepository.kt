package com.fieldexplorer.data.repository

import android.location.Location
import android.net.Uri
import com.fieldexplorer.data.local.dao.FieldDataDao
import com.fieldexplorer.domain.model.FieldData
import com.fieldexplorer.domain.model.FieldDataStatus
import com.fieldexplorer.domain.repository.CaptureStorageService
import com.fieldexplorer.domain.repository.FieldDataRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFieldDataRepository(
    private val fieldDataDao: FieldDataDao,
    private val captureStorageService: CaptureStorageService,
    private val exportService: ZipFieldDataExportService,
) : FieldDataRepository {

    override fun observeAll(): Flow<List<FieldData>> =
        fieldDataDao.observeAll().map { items -> items.map { it.toDomain() } }

    override fun observeByStatuses(statuses: Set<FieldDataStatus>): Flow<List<FieldData>> =
        fieldDataDao.observeByStatuses(statuses.toList()).map { items -> items.map { it.toDomain() } }

    override suspend fun getFieldData(id: Long): FieldData? =
        fieldDataDao.getById(id)?.toDomain()

    override suspend fun insert(fieldData: FieldData): Long =
        fieldDataDao.insert(fieldData.toEntity())

    override suspend fun update(fieldData: FieldData) {
        fieldDataDao.update(fieldData.toEntity())
    }

    override suspend fun delete(id: Long) {
        fieldDataDao.getById(id)?.let { current ->
            captureStorageService.resolveImage(current.imagePath).delete()
        }
        fieldDataDao.deleteById(id)
    }

    override suspend fun getCompletedForFollowUp(): List<FieldData> =
        fieldDataDao.getByStatus(FieldDataStatus.COMPLETED).map { it.toDomain() }

    override suspend fun getNearbyCompleted(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ): List<FieldData> = getCompletedForFollowUp().filter { item ->
        val result = FloatArray(1)
        Location.distanceBetween(
            latitude,
            longitude,
            item.latitude,
            item.longitude,
            result,
        )
        result[0] <= radiusMeters
    }

    override suspend fun exportAll(destinationUri: Uri): String =
        exportService.exportAll(destinationUri)

    override suspend fun clearAll() {
        fieldDataDao.getAll()
            .map { it.imagePath }
            .distinct()
            .forEach { path -> captureStorageService.resolveImage(path).delete() }
        fieldDataDao.clearAll()
        captureStorageService.clearAll()
    }

}
