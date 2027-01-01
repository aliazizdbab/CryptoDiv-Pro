package com.cryptodivpro.app.updater

import kotlinx.serialization.Serializable

/**
 * Schema matching the `version.json` asset published alongside each GitHub Release.
 */
@Serializable
data class ReleaseMetadata(
    val versionCode: Int,
    val versionName: String,
    val apkName: String,
    val downloadUrl: String,
    val sha256: String,
    val notes: String = "",
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateUiState
    data class UpdateAvailable(val release: ReleaseMetadata) : UpdateUiState
    data class Downloading(
        val release: ReleaseMetadata,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateUiState
    data class Verifying(val release: ReleaseMetadata) : UpdateUiState
    data class PermissionRequired(val release: ReleaseMetadata, val apkPath: String) : UpdateUiState
    data class Installing(val release: ReleaseMetadata) : UpdateUiState
    data object Installed : UpdateUiState
    data object Cancelled : UpdateUiState
    data class Error(val message: String, val release: ReleaseMetadata? = null) : UpdateUiState
}
