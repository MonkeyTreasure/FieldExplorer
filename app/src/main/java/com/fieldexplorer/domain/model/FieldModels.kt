package com.fieldexplorer.domain.model

import kotlinx.serialization.Serializable

enum class FieldDataStatus {
    PENDING,
    COMPLETED,
    FOLLOW_UP,
}

data class FieldData(
    val id: Long = 0L,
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

data class LocationSnapshot(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Long,
) {
    fun isAccepted(
        maxAccuracyMeters: Float = 15f,
        maxAgeMillis: Long = 5_000L,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean = accuracy <= maxAccuracyMeters && nowMillis - timestamp in 0..maxAgeMillis
}

data class CameraCaptureDraft(
    val imagePath: String,
    val location: LocationSnapshot,
    val capturedAt: Long,
)

@Serializable
data class FieldDataExportBundle(
    val exportedAt: Long,
    val items: List<FieldDataExportItem>,
)

@Serializable
data class FieldDataExportItem(
    val id: Long,
    val imageFileName: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Long,
    val status: String,
    val parentId: Long? = null,
    val category: String? = null,
    val description: String? = null,
    val actionPlan: String? = null,
    val block: String? = null,
)
