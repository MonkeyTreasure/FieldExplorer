package com.fieldexplorer.domain.model

import java.time.Instant
import java.time.LocalDate

enum class PhotoMetadataSource {
    EXIF,
    OCR,
    GPS,
    CAPTURE_TIME,
}

data class PhotoMetadataContext(
    val photoSource: PhotoSource,
    val capturedAt: Instant? = null,
    val captureCoordinates: Pair<Double, Double>? = null,
)

data class PhotoMetadataResult(
    val reportDate: LocalDate? = null,
    val coordinates: Pair<Double, Double>? = null,
    val dateSource: PhotoMetadataSource? = null,
    val coordinateSource: PhotoMetadataSource? = null,
)
