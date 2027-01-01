package com.cryptodivpro.app.updater

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cryptodivpro.app.alerts.DivergenceAlertWorker
import com.cryptodivpro.app.data.local.WatchlistDao
import com.cryptodivpro.app.data.preferences.AppPreferencesRepository
import com.cryptodivpro.app.data.preferences.IndicatorSettings
import com.cryptodivpro.quant.model.Timeframe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updateManager: AppUpdateManager,
    private val preferences: AppPreferencesRepository,
    watchlistDao: WatchlistDao,
) : ViewModel() {

    val updateState: StateFlow<UpdateUiState> = updateManager.state

    val autoCheckUpdates: StateFlow<Boolean> = preferences.autoCheckUpdates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val lastUpdateCheckMs: StateFlow<Long> = preferences.lastUpdateCheckMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val alertsEnabled: StateFlow<Boolean> = preferences.alertsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val alertIntervalMinutes: StateFlow<Long> = preferences.alertIntervalMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 15L)

    val alertTimeframe: StateFlow<Timeframe> = preferences.alertTimeframe
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Timeframe.H1)

    val appLanguage: StateFlow<String> = preferences.appLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "system")

    val chartBackgroundHex: StateFlow<String> = preferences.chartBackgroundHex
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "#131722")

    val indicatorSettings: StateFlow<IndicatorSettings> = preferences.indicatorSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IndicatorSettings())

    val watchlistCount: StateFlow<Int> = watchlistDao.observeAll()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val belledCoinsCount: StateFlow<Int> = watchlistDao.observeAll()
        .map { list -> list.count { it.alertsEnabled } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private var launchCheckTriggered = false

    fun checkOnLaunch() {
        if (launchCheckTriggered) return
        launchCheckTriggered = true
        viewModelScope.launch {
            if (preferences.autoCheckUpdates.first()) {
                updateManager.checkForUpdates(force = false)
            }
        }
    }

    fun checkManually() {
        viewModelScope.launch {
            updateManager.checkForUpdates(force = true)
        }
    }

    fun downloadAndInstall(release: ReleaseMetadata) {
        updateManager.startDownloadAndInstall(release)
    }

    fun cancelDownload() {
        updateManager.cancelDownload()
    }

    fun resumeInstallAfterPermission() {
        updateManager.resumeInstallAfterPermission()
    }

    fun dismiss() {
        updateManager.dismiss()
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCheckUpdates(enabled) }
    }

    fun setAppLanguage(lang: String) {
        viewModelScope.launch { preferences.setAppLanguage(lang) }
    }

    fun setChartBackgroundHex(hex: String) {
        viewModelScope.launch { preferences.setChartBackgroundHex(hex) }
    }

    fun saveIndicatorSettings(settings: IndicatorSettings) {
        viewModelScope.launch { preferences.saveIndicatorSettings(settings) }
    }

    fun setAlertsEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAlertsEnabled(enabled)
            if (enabled) {
                DivergenceAlertWorker.schedule(context, preferences.alertIntervalMinutes.first())
            } else {
                DivergenceAlertWorker.cancel(context)
            }
        }
    }

    fun setAlertIntervalMinutes(context: Context, minutes: Long) {
        viewModelScope.launch {
            val clamped = minutes.coerceAtLeast(DivergenceAlertWorker.MIN_INTERVAL_MINUTES)
            preferences.setAlertIntervalMinutes(clamped)
            if (preferences.alertsEnabled.first()) {
                DivergenceAlertWorker.schedule(context, clamped)
            }
        }
    }

    fun setAlertTimeframe(timeframe: Timeframe) {
        viewModelScope.launch { preferences.setAlertTimeframe(timeframe) }
    }

    fun createUnknownSourcesSettingsIntent(): Intent =
        updateManager.createUnknownSourcesSettingsIntent()
}
