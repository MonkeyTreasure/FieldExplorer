package com.fieldexplorer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fieldexplorer.data.local.entity.ReportEntity
import com.fieldexplorer.data.local.entity.ReportPhotoEntity
import com.fieldexplorer.data.model.ReportWithPhotosEntity
import com.fieldexplorer.domain.model.CaptureStatus
import com.fieldexplorer.domain.model.ReportStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Transaction
    @Query("SELECT * FROM reports ORDER BY updatedAt DESC")
    fun observeReports(): Flow<List<ReportWithPhotosEntity>>

    @Transaction
    @Query("SELECT * FROM reports WHERE status = :status ORDER BY updatedAt DESC")
    fun observeReportsByStatus(status: ReportStatus): Flow<List<ReportWithPhotosEntity>>

    @Transaction
    @Query("SELECT * FROM reports WHERE captureStatus = :captureStatus ORDER BY updatedAt DESC")
    fun observeReportsByCaptureStatus(captureStatus: CaptureStatus): Flow<List<ReportWithPhotosEntity>>

    @Transaction
    @Query("SELECT * FROM reports WHERE captureStatus = :captureStatus AND status = :status ORDER BY updatedAt DESC")
    fun observeReportsByCaptureStatusAndStatus(
        captureStatus: CaptureStatus,
        status: ReportStatus,
    ): Flow<List<ReportWithPhotosEntity>>

    @Transaction
    @Query("SELECT * FROM reports WHERE id = :reportId LIMIT 1")
    suspend fun getReport(reportId: String): ReportWithPhotosEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(report: ReportEntity)

    @Update
    suspend fun updateReport(report: ReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhotos(photos: List<ReportPhotoEntity>)

    @Query("DELETE FROM report_photos WHERE reportId = :reportId")
    suspend fun deletePhotosForReport(reportId: String)

    @Query("DELETE FROM reports WHERE id = :reportId")
    suspend fun deleteReport(reportId: String)

    @Query("SELECT COUNT(*) FROM reports")
    suspend fun countReports(): Int
}
