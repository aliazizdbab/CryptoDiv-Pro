package com.cryptodivpro.app.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface InstallEvent {
    data object Success : InstallEvent
    data object Cancelled : InstallEvent
    data class Failed(val message: String) : InstallEvent
}

object UpdateInstallBus {
    private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<InstallEvent> = _events.asSharedFlow()

    fun emit(event: InstallEvent) {
        _events.tryEmit(event)
    }
}

class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure {
                            UpdateInstallBus.emit(
                                InstallEvent.Failed(it.localizedMessage ?: "Failed to launch installer prompt."),
                            )
                        }
                } else {
                    UpdateInstallBus.emit(InstallEvent.Failed("Missing system installer confirmation intent."))
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                UpdateInstallBus.emit(InstallEvent.Success)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                UpdateInstallBus.emit(InstallEvent.Cancelled)
            }

            else -> {
                val detail = statusMessage?.takeIf { it.isNotBlank() } ?: "Installation failed (code $status)."
                UpdateInstallBus.emit(InstallEvent.Failed(detail))
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.cryptodivpro.app.updater.ACTION_INSTALL_RESULT"
    }
}
