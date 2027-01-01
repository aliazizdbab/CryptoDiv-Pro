package com.cryptodivpro.app.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.cryptodivpro.app.BuildConfig
import com.cryptodivpro.app.data.preferences.AppPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val preferences: AppPreferencesRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var downloadJob: Job? = null

    init {
        scope.launch {
            UpdateInstallBus.events.collect { event ->
                when (event) {
                    InstallEvent.Success -> _state.value = UpdateUiState.Installed
                    InstallEvent.Cancelled -> _state.value = UpdateUiState.Cancelled
                    is InstallEvent.Failed -> _state.value = UpdateUiState.Error(event.message)
                }
            }
        }
    }

    fun buildVersionJsonUrl(): String =
        "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}/releases/latest/download/version.json"

    /**
     * Checks GitHub Releases for a newer version. When [force] is false, skips if checked recently
     * or if automatic checks are disabled.
     */
    suspend fun checkForUpdates(force: Boolean): ReleaseMetadata? {
        if (downloadJob?.isActive == true) return null

        if (force) {
            _state.value = UpdateUiState.Checking
        }

        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(buildVersionJsonUrl())
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache")
                    .build()

                val bodyString = okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        if (force) {
                            _state.value = UpdateUiState.Error(
                                "Update check failed (HTTP ${response.code}).",
                            )
                        }
                        return@withContext null
                    }
                    response.body.string()
                }

                val release = json.decodeFromString<ReleaseMetadata>(bodyString)
                preferences.setLastUpdateCheckMs(System.currentTimeMillis())

                if (isUpdateAvailable(release.versionCode, BuildConfig.VERSION_CODE)) {
                    _state.value = UpdateUiState.UpdateAvailable(release)
                    release
                } else {
                    if (force) {
                        _state.value = UpdateUiState.UpToDate(
                            currentVersionName = BuildConfig.VERSION_NAME,
                            currentVersionCode = BuildConfig.VERSION_CODE,
                        )
                    }
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (force) {
                    _state.value = UpdateUiState.Error(
                        e.localizedMessage ?: "Network error while checking for updates.",
                    )
                }
                null
            }
        }
    }

    fun startDownloadAndInstall(release: ReleaseMetadata) {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Remove older cached APKs before downloading.
            updatesDir.listFiles()?.forEach { it.delete() }
            val safeFileName = release.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(updatesDir, safeFileName)

            try {
                _state.value = UpdateUiState.Downloading(
                    release = release,
                    progressPercent = 0,
                    downloadedBytes = 0L,
                    totalBytes = -1L,
                )

                val request = Request.Builder()
                    .url(release.downloadUrl)
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        _state.value = UpdateUiState.Error(
                            "Download failed (HTTP ${response.code}).",
                            release,
                        )
                        return@launch
                    }

                    val body = response.body
                    val totalBytes = body.contentLength()
                    var downloadedBytes = 0L
                    var lastEmittedPercent = -1

                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                val percent = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    0
                                }
                                if (percent != lastEmittedPercent || totalBytes <= 0L) {
                                    lastEmittedPercent = percent
                                    _state.value = UpdateUiState.Downloading(
                                        release = release,
                                        progressPercent = percent,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes,
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                verifyAndInstall(release, targetFile)
            } catch (_: CancellationException) {
                targetFile.delete()
                _state.value = UpdateUiState.Cancelled
            } catch (e: Exception) {
                targetFile.delete()
                _state.value = UpdateUiState.Error(
                    e.localizedMessage ?: "Download error.",
                    release,
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = UpdateUiState.Cancelled
    }

    fun resumeInstallAfterPermission() {
        val current = _state.value
        if (current !is UpdateUiState.PermissionRequired) return
        val file = File(current.apkPath)
        scope.launch {
            verifyAndInstall(current.release, file)
        }
    }

    fun dismiss() {
        if (downloadJob?.isActive == true) return
        _state.value = UpdateUiState.Idle
    }

    fun createUnknownSourcesSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun verifyAndInstall(release: ReleaseMetadata, apkFile: File) {
        _state.value = UpdateUiState.Verifying(release)

        when (val result = ApkVerifier.verifyApk(context, apkFile, release.sha256)) {
            is ApkVerificationResult.Invalid -> {
                apkFile.delete()
                _state.value = UpdateUiState.Error(result.reason, release)
                return
            }

            ApkVerificationResult.Valid -> Unit
        }

        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateUiState.PermissionRequired(release, apkFile.absolutePath)
            return
        }

        _state.value = UpdateUiState.Installing(release)
        commitPackageInstallerSession(apkFile, release)
    }

    private fun commitPackageInstallerSession(apkFile: File, release: ReleaseMetadata) {
        var session: PackageInstaller.Session? = null
        try {
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }

            val sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            FileInputStream(apkFile).use { input ->
                session.openWrite("cryptodivpro_update.apk", 0, apkFile.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }

            val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                action = UpdateInstallReceiver.ACTION_INSTALL_RESULT
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                callbackIntent,
                flags,
            )

            session.commit(pendingIntent.intentSender)
            session.close()
        } catch (e: Exception) {
            session?.abandon()
            _state.value = UpdateUiState.Error(
                e.localizedMessage ?: "Failed to start Android PackageInstaller.",
                release,
            )
        }
    }

    companion object {
        fun isUpdateAvailable(remoteVersionCode: Int, localVersionCode: Int): Boolean =
            remoteVersionCode > localVersionCode
    }
}
