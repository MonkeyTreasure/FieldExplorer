package com.fieldexplorer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fieldexplorer.data.local.entity.BlockOptionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockOptionDao {
    @Query("SELECT * FROM block_options ORDER BY value ASC")
    fun observeBlockOptions(): Flow<List<BlockOptionEntity>>

    @Query("DELETE FROM block_options")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<BlockOptionEntity>)
}
