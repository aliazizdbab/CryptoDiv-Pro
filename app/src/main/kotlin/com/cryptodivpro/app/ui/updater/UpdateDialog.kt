package com.cryptodivpro.app.ui.updater

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cryptodivpro.app.R
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import com.cryptodivpro.app.updater.ReleaseMetadata
import com.cryptodivpro.app.updater.UpdateUiState
import java.util.Locale

@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onDownload: (ReleaseMetadata) -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onRetry: (ReleaseMetadata?) -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        UpdateUiState.Idle -> Unit

        UpdateUiState.Checking -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_checking_title)) },
                text = {
                    Column {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = CryptoDivColors.Accent,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.update_checking_body),
                            color = CryptoDivColors.TextMuted,
                        )
                    }
                },
                confirmButton = {},
            )
        }

        is UpdateUiState.UpToDate -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_up_to_date_title)) },
                text = {
                    Text(
                        text = stringResource(
                            R.string.update_up_to_date_body,
                            state.currentVersionName,
                            state.currentVersionCode,
                        ),
                        color = CryptoDivColors.TextPrimary,
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_ok), color = CryptoDivColors.Accent)
                    }
                },
            )
        }

        is UpdateUiState.UpdateAvailable -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CryptoDivColors.Surface,
                title = {
                    Text(
                        stringResource(R.string.update_available_title, state.release.versionName),
                        color = CryptoDivColors.Accent,
                    )
                },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (state.release.notes.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.update_release_notes),
                                style = MaterialTheme.typography.labelLarge,
                                color = CryptoDivColors.TextPrimary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = state.release.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CryptoDivColors.TextMuted,
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        Text(
                            text = stringResource(R.string.update_confirm_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = CryptoDivColors.TextMuted,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onDownload(state.release) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CryptoDivColors.Accent,
                            contentColor = CryptoDivColors.Background,
                        ),
                    ) {
                        Text(stringResource(R.string.update_action_download))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_later), color = CryptoDivColors.TextMuted)
                    }
                },
            )
        }

        is UpdateUiState.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = CryptoDivColors.Surface,
                title = {
                    Text(stringResource(R.string.update_downloading_title, state.release.versionName))
                },
                text = {
                    Column {
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { state.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = CryptoDivColors.Accent,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%d%% (%.2f / %.2f MB)",
                                    state.progressPercent,
                                    state.downloadedBytes / (1024.0 * 1024.0),
                                    state.totalBytes / (1024.0 * 1024.0),
                                ),
                                color = CryptoDivColors.TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = CryptoDivColors.Accent,
                            )
                        }
                    }
                },
                confirmButton = {
                    OutlinedButton(onClick = onCancelDownload) {
                        Text(stringResource(R.string.action_cancel), color = CryptoDivColors.Bear)
                    }
                },
            )
        }

        is UpdateUiState.Verifying -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_verifying_title)) },
                text = {
                    Column {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = CryptoDivColors.Bull,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.update_verifying_body),
                            color = CryptoDivColors.TextMuted,
                        )
                    }
                },
                confirmButton = {},
            )
        }

        is UpdateUiState.PermissionRequired -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_permission_title)) },
                text = {
                    Text(
                        text = stringResource(R.string.update_permission_body),
                        color = CryptoDivColors.TextMuted,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onOpenInstallPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CryptoDivColors.Accent,
                            contentColor = CryptoDivColors.Background,
                        ),
                    ) {
                        Text(stringResource(R.string.update_open_settings))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel), color = CryptoDivColors.TextMuted)
                    }
                },
            )
        }

        is UpdateUiState.Installing -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_installing_title)) },
                text = {
                    Column {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = CryptoDivColors.Accent,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.update_installing_body),
                            color = CryptoDivColors.TextMuted,
                        )
                    }
                },
                confirmButton = {},
            )
        }

        UpdateUiState.Installed -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_installed_title), color = CryptoDivColors.Bull) },
                text = { Text(stringResource(R.string.update_installed_body)) },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_ok), color = CryptoDivColors.Accent)
                    }
                },
            )
        }

        UpdateUiState.Cancelled -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_cancelled_title)) },
                text = { Text(stringResource(R.string.update_cancelled_body), color = CryptoDivColors.TextMuted) },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_ok), color = CryptoDivColors.Accent)
                    }
                },
            )
        }

        is UpdateUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = CryptoDivColors.Surface,
                title = { Text(stringResource(R.string.update_error_title), color = CryptoDivColors.Bear) },
                text = { Text(state.message, color = CryptoDivColors.TextPrimary) },
                confirmButton = {
                    Button(
                        onClick = { onRetry(state.release) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CryptoDivColors.Accent,
                            contentColor = CryptoDivColors.Background,
                        ),
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close), color = CryptoDivColors.TextMuted)
                    }
                },
            )
        }
    }
}
