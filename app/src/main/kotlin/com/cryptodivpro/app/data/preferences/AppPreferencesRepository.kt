package com.cryptodivpro.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cryptodivpro.quant.model.Timeframe
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "cryptodiv_settings")

@Singleton
class AppPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val ALERTS_ENABLED = booleanPreferencesKey("alerts_enabled")
        val ALERT_INTERVAL_MINUTES = longPreferencesKey("alert_interval_minutes")
        val ALERT_TIMEFRAME = stringPreferencesKey("alert_timeframe")
    }

    val lastUpdateCheckMs: Flow<Long> = context.appDataStore.data.map { prefs ->
        prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L
    }

    val autoCheckUpdates: Flow<Boolean> = context.appDataStore.data.map { prefs ->
        prefs[Keys.AUTO_CHECK_UPDATES] ?: true
    }

    val alertsEnabled: Flow<Boolean> = context.appDataStore.data.map { prefs ->
        prefs[Keys.ALERTS_ENABLED] ?: true
    }

    val alertIntervalMinutes: Flow<Long> = context.appDataStore.data.map { prefs ->
        (prefs[Keys.ALERT_INTERVAL_MINUTES] ?: 15L).coerceAtLeast(15L)
    }

    val alertTimeframe: Flow<Timeframe> = context.appDataStore.data.map { prefs ->
        Timeframe.fromApiValue(prefs[Keys.ALERT_TIMEFRAME] ?: "") ?: Timeframe.H1
    }

    suspend fun getLastUpdateCheckMs(): Long = lastUpdateCheckMs.first()

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.appDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MS] = timestampMs
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.appDataStore.edit { prefs ->
            prefs[Keys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    suspend fun setAlertsEnabled(enabled: Boolean) {
        context.appDataStore.edit { prefs ->
            prefs[Keys.ALERTS_ENABLED] = enabled
        }
    }

    suspend fun setAlertIntervalMinutes(minutes: Long) {
        context.appDataStore.edit { prefs ->
            prefs[Keys.ALERT_INTERVAL_MINUTES] = minutes.coerceAtLeast(15L)
        }
    }

    suspend fun setAlertTimeframe(timeframe: Timeframe) {
        context.appDataStore.edit { prefs ->
            prefs[Keys.ALERT_TIMEFRAME] = timeframe.apiValue
        }
    }
}
