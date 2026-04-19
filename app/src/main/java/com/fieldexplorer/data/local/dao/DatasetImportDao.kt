package com.fieldexplorer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fieldexplorer.data.local.entity.DatasetImportEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DatasetImportDao {
    @Query("SELECT * FROM dataset_imports ORDER BY importedAt DESC")
    fun observeImports(): Flow<List<DatasetImportEntity>>

    @Query("SELECT * FROM dataset_imports ORDER BY importedAt DESC")
    suspend fun getAllImports(): List<DatasetImportEntity>

    @Query("DELETE FROM dataset_imports")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImport(item: DatasetImportEntity)
}
