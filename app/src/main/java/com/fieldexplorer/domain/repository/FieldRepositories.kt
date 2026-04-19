package com.fieldexplorer.domain.repository

import android.net.Uri
import com.fieldexplorer.domain.model.AppSettings
import com.fieldexplorer.domain.model.FieldData
import com.fieldexplorer.domain.model.FieldDataStatus
import kotlinx.coroutines.flow.Flow
import java.io.File

interface FieldDataRepository {
    fun observeAll(): Flow<List<FieldData>>
    fun observeByStatuses(statuses: Set<FieldDataStatus>): Flow<List<FieldData>>
    suspend fun getFieldData(id: Long): FieldData?
    suspend fun insert(fieldData: FieldData): Long
    suspend fun update(fieldData: FieldData)
    suspend fun delete(id: Long)
    suspend fun getCompletedForFollowUp(): List<FieldData>
    suspend fun getNearbyCompleted(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ): List<FieldData>
    suspend fun exportAll(destinationUri: Uri): String
    suspend fun clearAll()
}

interface CaptureStorageService {
    fun createTemporaryCaptureFile(): File
    suspend fun commitCapture(sourceFile: File, capturedAt: Long): String
    fun resolveImage(path: String): File
    suspend fun clearAll()
}

interface FieldSettingsRepository {
    val appSettings: Flow<AppSettings>
    suspend fun setDarkMode(enabled: Boolean)
    suspend fun setGpsIntervalSeconds(seconds: Int)
    suspend fun setFollowUpRadiusMeters(radiusMeters: Int)
}
