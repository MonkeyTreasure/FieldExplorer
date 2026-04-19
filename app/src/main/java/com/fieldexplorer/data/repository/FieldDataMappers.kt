package com.fieldexplorer.data.repository

import com.fieldexplorer.data.local.entity.FieldDataEntity
import com.fieldexplorer.domain.model.FieldData

fun FieldDataEntity.toDomain(): FieldData = FieldData(
    id = id,
    imagePath = imagePath,
    latitude = latitude,
    longitude = longitude,
    accuracy = accuracy,
    timestamp = timestamp,
    status = status,
    parentId = parentId,
    category = category,
    description = description,
    actionPlan = actionPlan,
    block = block,
)

fun FieldData.toEntity(): FieldDataEntity = FieldDataEntity(
    id = id,
    imagePath = imagePath,
    latitude = latitude,
    longitude = longitude,
    accuracy = accuracy,
    timestamp = timestamp,
    status = status,
    parentId = parentId,
    category = category,
    description = description,
    actionPlan = actionPlan,
    block = block,
)
