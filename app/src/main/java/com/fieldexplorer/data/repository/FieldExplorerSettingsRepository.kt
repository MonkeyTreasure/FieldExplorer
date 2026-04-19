package com.fieldexplorer.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fieldexplorer.domain.model.AppSettings
import com.fieldexplorer.domain.model.UserProfile
import com.fieldexplorer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "field_explorer_settings")

class FieldExplorerSettingsRepository(
    private val context: Context,
) : SettingsRepository {

    override val userProfile: Flow<UserProfile> = context.dataStore.data.map { prefs ->
        UserProfile(
            displayName = prefs[DISPLAY_NAME] ?: "",
            jobTitle = prefs[JOB_TITLE] ?: "",
        )
    }

    override val appSettings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            darkMode = prefs[DARK_MODE] ?: false,
            gpsIntervalSeconds = DEFAULT_GPS_INTERVAL_SECONDS,
            followUpRadiusMeters = prefs[FOLLOW_UP_RADIUS_METERS] ?: 20,
        )
    }

    override suspend fun setDisplayName(value: String) {
        context.dataStore.edit { prefs ->
            prefs[DISPLAY_NAME] = value
            ensureDefaults(prefs)
        }
    }

    override suspend fun setJobTitle(value: String) {
        context.dataStore.edit { prefs ->
            prefs[JOB_TITLE] = value
            ensureDefaults(prefs)
        }
    }

    override suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[DARK_MODE] = enabled
            ensureDefaults(prefs)
        }
    }

    override suspend fun setGpsIntervalSeconds(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[GPS_INTERVAL_SECONDS] = DEFAULT_GPS_INTERVAL_SECONDS
            ensureDefaults(prefs)
        }
    }

    override suspend fun setFollowUpRadiusMeters(radiusMeters: Int) {
        context.dataStore.edit { prefs ->
            prefs[FOLLOW_UP_RADIUS_METERS] = radiusMeters.coerceIn(10, 30)
            ensureDefaults(prefs)
        }
    }

    private fun ensureDefaults(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
    ) {
        if (!prefs.contains(DISPLAY_NAME)) {
            prefs[DISPLAY_NAME] = ""
        }
        if (!prefs.contains(JOB_TITLE)) {
            prefs[JOB_TITLE] = ""
        }
        if (!prefs.contains(GPS_INTERVAL_SECONDS)) {
            prefs[GPS_INTERVAL_SECONDS] = DEFAULT_GPS_INTERVAL_SECONDS
        }
        if (!prefs.contains(FOLLOW_UP_RADIUS_METERS)) {
            prefs[FOLLOW_UP_RADIUS_METERS] = 20
        }
    }

    private companion object {
        const val DEFAULT_GPS_INTERVAL_SECONDS = 5
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val JOB_TITLE = stringPreferencesKey("job_title")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val GPS_INTERVAL_SECONDS = intPreferencesKey("gps_interval_seconds")
        val FOLLOW_UP_RADIUS_METERS = intPreferencesKey("follow_up_radius_meters")
    }
}
