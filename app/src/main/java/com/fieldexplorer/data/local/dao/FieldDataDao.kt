package com.fieldexplorer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fieldexplorer.data.local.entity.FieldDataEntity
import com.fieldexplorer.domain.model.FieldDataStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface FieldDataDao {
    @Query("SELECT * FROM field_data ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<FieldDataEntity>>

    @Query("SELECT * FROM field_data WHERE status IN (:statuses) ORDER BY timestamp DESC")
    fun observeByStatuses(statuses: List<FieldDataStatus>): Flow<List<FieldDataEntity>>

    @Query("SELECT * FROM field_data WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FieldDataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(fieldData: FieldDataEntity): Long

    @Update
    suspend fun update(fieldData: FieldDataEntity)

    @Query("DELETE FROM field_data WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM field_data WHERE status = :status ORDER BY timestamp DESC")
    suspend fun getByStatus(status: FieldDataStatus): List<FieldDataEntity>

    @Query("SELECT * FROM field_data ORDER BY timestamp DESC")
    suspend fun getAll(): List<FieldDataEntity>

    @Query("DELETE FROM field_data")
    suspend fun clearAll()
}
