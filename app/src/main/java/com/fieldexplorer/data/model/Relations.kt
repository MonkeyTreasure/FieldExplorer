package com.fieldexplorer.data.model

import androidx.room.Embedded
import androidx.room.Relation
import com.fieldexplorer.data.local.entity.ReportEntity
import com.fieldexplorer.data.local.entity.ReportPhotoEntity

data class ReportWithPhotosEntity(
    @Embedded val report: ReportEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "reportId",
    )
    val photos: List<ReportPhotoEntity>,
)
