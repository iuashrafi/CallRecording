package com.example.myfirstapp.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks the newest MediaStore DATE_ADDED (epoch seconds) already scanned.
 *
 * Only new recordings are picked up: when no watermark is stored yet (first run, or after a
 * rescan), it starts at the app's install time, so recordings that existed before the app
 * was installed are never imported.
 */
@Singleton
class WatermarkStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationContext private val context: Context,
) {
    companion object {
        private val KEY = longPreferencesKey("last_scan_watermark_epoch_seconds")
    }

    /** Stored watermark, or 0 if none is stored yet. */
    val watermark: Flow<Long> = dataStore.data.map { prefs -> prefs[KEY] ?: 0L }

    /** App install time in epoch seconds: the starting point for discovery. */
    val installEpochSeconds: Long by lazy {
        context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime / 1000L
    }

    /** Stored watermark, never earlier than the install time. */
    suspend fun getCurrent(): Long = maxOf(dataStore.data.first()[KEY] ?: 0L, installEpochSeconds)

    suspend fun save(epochSeconds: Long) {
        dataStore.edit { prefs -> prefs[KEY] = epochSeconds }
    }

    /** Forget scan progress; the next scan starts again from the install time. */
    suspend fun clear() {
        dataStore.edit { prefs -> prefs.remove(KEY) }
    }
}
