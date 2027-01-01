package com.cryptodivpro.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cryptodivpro.app.BuildConfig
import com.cryptodivpro.app.R
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
    autoCheckUpdates: Boolean,
    lastUpdateCheckMs: Long,
    watchlistCount: Int,
    onAutoCheckUpdatesChanged: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.headlineSmall,
            color = CryptoDivColors.TextPrimary,
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
            border = BorderStroke(1.dp, CryptoDivColors.Border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_updates_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = CryptoDivColors.Accent,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_app_version),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CryptoDivColors.TextPrimary,
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = CryptoDivColors.TextMuted,
                        )
                    }
                    Button(
                        onClick = onCheckForUpdates,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CryptoDivColors.Accent,
                            contentColor = CryptoDivColors.Background,
                        ),
                    ) {
                        Text(stringResource(R.string.settings_check_updates))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_auto_check_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CryptoDivColors.TextPrimary,
                        )
                        Text(
                            text = if (lastUpdateCheckMs > 0L) {
                                stringResource(
                                    R.string.settings_last_checked,
                                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(lastUpdateCheckMs)),
                                )
                            } else {
                                stringResource(R.string.settings_never_checked)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = CryptoDivColors.TextMuted,
                        )
                    }
                    Switch(
                        checked = autoCheckUpdates,
                        onCheckedChange = onAutoCheckUpdatesChanged,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CryptoDivColors.Background,
                            checkedTrackColor = CryptoDivColors.Accent,
                        ),
                    )
                }

                Text(
                    text = stringResource(R.string.update_confirm_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = CryptoDivColors.TextMuted,
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
            border = BorderStroke(1.dp, CryptoDivColors.Border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_alerts_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = CryptoDivColors.Accent,
                )
                Text(
                    text = stringResource(R.string.settings_battery_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = CryptoDivColors.TextMuted,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_watchlist_saved_count, watchlistCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = CryptoDivColors.TextPrimary,
                )
            }
        }
    }
}
