package com.example.myfirstapp.core

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatermarkStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    companion object {
        private val KEY = longPreferencesKey("last_scan_watermark_epoch_seconds")
    }

    val watermark: Flow<Long> = dataStore.data.map { prefs -> prefs[KEY] ?: 0L }

    suspend fun getCurrent(): Long = dataStore.data.first()[KEY] ?: 0L

    suspend fun save(epochSeconds: Long) {
        dataStore.edit { prefs -> prefs[KEY] = epochSeconds }
    }

    suspend fun clear() {
        dataStore.edit { prefs -> prefs.remove(KEY) }
    }
}
