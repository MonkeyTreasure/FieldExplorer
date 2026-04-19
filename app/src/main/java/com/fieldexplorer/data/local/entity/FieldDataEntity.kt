package com.fieldexplorer.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fieldexplorer.domain.model.FieldDataStatus

@Entity(
    tableName = "field_data",
    indices = [
        Index("status"),
        Index("parentId"),
        Index("timestamp"),
    ],
)
data class FieldDataEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val imagePath: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Long,
    val status: FieldDataStatus,
    val parentId: Long? = null,
    val category: String? = null,
    val description: String? = null,
    val actionPlan: String? = null,
    val block: String? = null,
)
