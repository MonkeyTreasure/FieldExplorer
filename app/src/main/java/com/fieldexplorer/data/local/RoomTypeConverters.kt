package com.fieldexplorer.data.local

import androidx.room.TypeConverter
import com.fieldexplorer.domain.model.CaptureStatus
import com.fieldexplorer.domain.model.FieldDataStatus
import com.fieldexplorer.domain.model.PhotoKind
import com.fieldexplorer.domain.model.PhotoSource
import com.fieldexplorer.domain.model.ReportStatus

class RoomTypeConverters {
    @TypeConverter
    fun toCaptureStatus(value: String): CaptureStatus = CaptureStatus.valueOf(value)

    @TypeConverter
    fun fromCaptureStatus(value: CaptureStatus): String = value.name

    @TypeConverter
    fun toFieldDataStatus(value: String): FieldDataStatus = FieldDataStatus.valueOf(value)

    @TypeConverter
    fun fromFieldDataStatus(value: FieldDataStatus): String = value.name

    @TypeConverter
    fun toReportStatus(value: String): ReportStatus = ReportStatus.valueOf(value)

    @TypeConverter
    fun fromReportStatus(value: ReportStatus): String = value.name

    @TypeConverter
    fun toPhotoKind(value: String): PhotoKind = PhotoKind.valueOf(value)

    @TypeConverter
    fun fromPhotoKind(value: PhotoKind): String = value.name

    @TypeConverter
    fun toPhotoSource(value: String): PhotoSource = PhotoSource.valueOf(value)

    @TypeConverter
    fun fromPhotoSource(value: PhotoSource): String = value.name
}
