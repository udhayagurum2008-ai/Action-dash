package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pulseZeroDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulsezero_settings"
)

data class PulseZeroSettings(
    val dayStartHour: Int = 0,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = false,
    val sampleDataMode: Boolean = false,
    val defaultFrictionSeconds: Int = 5,
    val earliestArchiveDate: String? = null
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DAY_START_HOUR = intPreferencesKey("day_start_hour")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SAMPLE_DATA_MODE = booleanPreferencesKey("sample_data_mode")
        val DEFAULT_FRICTION_SECONDS = intPreferencesKey("default_friction_seconds")
        val EARLIEST_ARCHIVE_DATE = stringPreferencesKey("earliest_archive_date")
    }

    val settingsFlow: Flow<PulseZeroSettings> = context.pulseZeroDataStore.data.map { prefs ->
        PulseZeroSettings(
            dayStartHour = (prefs[Keys.DAY_START_HOUR] ?: 0).coerceIn(0, 5),
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            sampleDataMode = prefs[Keys.SAMPLE_DATA_MODE] ?: false,
            defaultFrictionSeconds = prefs[Keys.DEFAULT_FRICTION_SECONDS] ?: 5,
            earliestArchiveDate = prefs[Keys.EARLIEST_ARCHIVE_DATE]
        )
    }

    suspend fun setDayStartHour(hour: Int) {
        context.pulseZeroDataStore.edit { it[Keys.DAY_START_HOUR] = hour.coerceIn(0, 5) }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.pulseZeroDataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.pulseZeroDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setSampleDataMode(enabled: Boolean) {
        context.pulseZeroDataStore.edit { it[Keys.SAMPLE_DATA_MODE] = enabled }
    }

    suspend fun setDefaultFrictionSeconds(seconds: Int) {
        context.pulseZeroDataStore.edit { it[Keys.DEFAULT_FRICTION_SECONDS] = seconds }
    }

    suspend fun recordEarliestArchiveDate(dayKey: String) {
        context.pulseZeroDataStore.edit { prefs ->
            val current = prefs[Keys.EARLIEST_ARCHIVE_DATE]
            if (current == null || dayKey < current) {
                prefs[Keys.EARLIEST_ARCHIVE_DATE] = dayKey
            }
        }
    }
}
