package com.cryptodivpro.app.updater

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cryptodivpro.app.data.local.WatchlistDao
import com.cryptodivpro.app.data.preferences.AppPreferencesRepository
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

    val watchlistCount: StateFlow<Int> = watchlistDao.observeAll()
        .map { it.size }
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
        viewModelScope.launch {
            preferences.setAutoCheckUpdates(enabled)
        }
    }

    fun createUnknownSourcesSettingsIntent(): Intent =
        updateManager.createUnknownSourcesSettingsIntent()
}
