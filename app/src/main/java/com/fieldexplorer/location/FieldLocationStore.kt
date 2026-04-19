package com.fieldexplorer.location

import android.location.Location
import com.fieldexplorer.domain.model.LocationSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object FieldLocationStore {
    private val latestLocation = MutableStateFlow<LocationSnapshot?>(null)

    val location: StateFlow<LocationSnapshot?> = latestLocation.asStateFlow()

    fun update(location: Location) {
        latestLocation.value = LocationSnapshot(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy = location.accuracy,
            timestamp = location.time,
        )
    }

    fun latest(): LocationSnapshot? = latestLocation.value

    fun latestAccepted(): LocationSnapshot? = latestLocation.value?.takeIf { it.isAccepted() }
}
