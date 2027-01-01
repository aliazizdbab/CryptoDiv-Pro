package com.cryptodivpro.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.model.Timeframe
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "cryptodiv_settings")

data class IndicatorSettings(
    val rsiPeriod: Int = 14,
    val rsiOverbought: Int = 70,
    val rsiOversold: Int = 30,
    val macdFast: Int = 12,
    val macdSlow: Int = 26,
    val macdSignal: Int = 9,
    val pivotLeft: Int = 5,
    val pivotRight: Int = 5,
) {
    fun toDivergenceConfig(): DivergenceConfig = DivergenceConfig(
        rsiPeriod = rsiPeriod.coerceIn(2, 100),
        macdFast = macdFast.coerceIn(2, 50),
        macdSlow = macdSlow.coerceIn(macdFast + 1, 100),
        macdSignal = macdSignal.coerceIn(2, 50),
        pivotLeft = pivotLeft.coerceIn(2, 20),
        pivotRight = pivotRight.coerceIn(2, 20),
    )
}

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
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val CHART_BG_HEX = stringPreferencesKey("chart_bg_hex")
        val RSI_PERIOD = intPreferencesKey("rsi_period")
        val RSI_OVERBOUGHT = intPreferencesKey("rsi_overbought")
        val RSI_OVERSOLD = intPreferencesKey("rsi_oversold")
        val MACD_FAST = intPreferencesKey("macd_fast")
        val MACD_SLOW = intPreferencesKey("macd_slow")
        val MACD_SIGNAL = intPreferencesKey("macd_signal")
        val PIVOT_LEFT = intPreferencesKey("pivot_left")
        val PIVOT_RIGHT = intPreferencesKey("pivot_right")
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

    /** "system", "ar", or "en" */
    val appLanguage: Flow<String> = context.appDataStore.data.map { prefs ->
        prefs[Keys.APP_LANGUAGE] ?: "system"
    }

    /** "#131722" (TradingView Dark) or "#0B0E11" (Binance Dark) */
    val chartBackgroundHex: Flow<String> = context.appDataStore.data.map { prefs ->
        prefs[Keys.CHART_BG_HEX] ?: "#131722"
    }

    val indicatorSettings: Flow<IndicatorSettings> = context.appDataStore.data.map { prefs ->
        IndicatorSettings(
            rsiPeriod = prefs[Keys.RSI_PERIOD] ?: 14,
            rsiOverbought = prefs[Keys.RSI_OVERBOUGHT] ?: 70,
            rsiOversold = prefs[Keys.RSI_OVERSOLD] ?: 30,
            macdFast = prefs[Keys.MACD_FAST] ?: 12,
            macdSlow = prefs[Keys.MACD_SLOW] ?: 26,
            macdSignal = prefs[Keys.MACD_SIGNAL] ?: 9,
            pivotLeft = prefs[Keys.PIVOT_LEFT] ?: 5,
            pivotRight = prefs[Keys.PIVOT_RIGHT] ?: 5,
        )
    }

    suspend fun getLastUpdateCheckMs(): Long = lastUpdateCheckMs.first()

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.appDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = timestampMs }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.appDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setAlertsEnabled(enabled: Boolean) {
        context.appDataStore.edit { it[Keys.ALERTS_ENABLED] = enabled }
    }

    suspend fun setAlertIntervalMinutes(minutes: Long) {
        context.appDataStore.edit { it[Keys.ALERT_INTERVAL_MINUTES] = minutes.coerceAtLeast(15L) }
    }

    suspend fun setAlertTimeframe(timeframe: Timeframe) {
        context.appDataStore.edit { it[Keys.ALERT_TIMEFRAME] = timeframe.apiValue }
    }

    suspend fun setAppLanguage(lang: String) {
        context.appDataStore.edit { it[Keys.APP_LANGUAGE] = lang }
    }

    suspend fun setChartBackgroundHex(hex: String) {
        context.appDataStore.edit { it[Keys.CHART_BG_HEX] = hex }
    }

    suspend fun saveIndicatorSettings(settings: IndicatorSettings) {
        context.appDataStore.edit { prefs ->
            prefs[Keys.RSI_PERIOD] = settings.rsiPeriod.coerceIn(2, 100)
            prefs[Keys.RSI_OVERBOUGHT] = settings.rsiOverbought.coerceIn(55, 95)
            prefs[Keys.RSI_OVERSOLD] = settings.rsiOversold.coerceIn(5, 45)
            val fast = settings.macdFast.coerceIn(2, 50)
            prefs[Keys.MACD_FAST] = fast
            prefs[Keys.MACD_SLOW] = settings.macdSlow.coerceIn(fast + 1, 100)
            prefs[Keys.MACD_SIGNAL] = settings.macdSignal.coerceIn(2, 50)
            prefs[Keys.PIVOT_LEFT] = settings.pivotLeft.coerceIn(2, 20)
            prefs[Keys.PIVOT_RIGHT] = settings.pivotRight.coerceIn(2, 20)
        }
    }
}
