package com.cryptodivpro.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cryptodivpro.app.BuildConfig
import com.cryptodivpro.app.R
import com.cryptodivpro.app.data.preferences.IndicatorSettings
import com.cryptodivpro.app.ui.chart.ChartPayloadBuilder
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import com.cryptodivpro.quant.model.Timeframe
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
    appLanguage: String,
    chartBackgroundHex: String,
    indicatorSettings: IndicatorSettings,
    autoCheckUpdates: Boolean,
    lastUpdateCheckMs: Long,
    alertsEnabled: Boolean,
    alertIntervalMinutes: Long,
    alertTimeframe: Timeframe,
    watchlistCount: Int,
    belledCoinsCount: Int,
    onLanguageChanged: (String) -> Unit,
    onChartBackgroundChanged: (String) -> Unit,
    onSaveIndicatorSettings: (IndicatorSettings) -> Unit,
    onAutoCheckUpdatesChanged: (Boolean) -> Unit,
    onAlertsEnabledChanged: (Boolean) -> Unit,
    onAlertIntervalChanged: (Long) -> Unit,
    onAlertTimeframeChanged: (Timeframe) -> Unit,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onAlertsEnabledChanged(granted)
    }

    var rsiPeriodText by remember(indicatorSettings.rsiPeriod) { mutableStateOf(indicatorSettings.rsiPeriod.toString()) }
    var rsiObText by remember(indicatorSettings.rsiOverbought) { mutableStateOf(indicatorSettings.rsiOverbought.toString()) }
    var rsiOsText by remember(indicatorSettings.rsiOversold) { mutableStateOf(indicatorSettings.rsiOversold.toString()) }
    var macdFastText by remember(indicatorSettings.macdFast) { mutableStateOf(indicatorSettings.macdFast.toString()) }
    var macdSlowText by remember(indicatorSettings.macdSlow) { mutableStateOf(indicatorSettings.macdSlow.toString()) }
    var macdSigText by remember(indicatorSettings.macdSignal) { mutableStateOf(indicatorSettings.macdSignal.toString()) }
    var pivotLeftText by remember(indicatorSettings.pivotLeft) { mutableStateOf(indicatorSettings.pivotLeft.toString()) }
    var pivotRightText by remember(indicatorSettings.pivotRight) { mutableStateOf(indicatorSettings.pivotRight.toString()) }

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

        // Language & Chart Theme
        Card(
            colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
            border = BorderStroke(1.dp, CryptoDivColors.Border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_appearance_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = CryptoDivColors.Accent,
                )

                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.labelMedium,
                    color = CryptoDivColors.TextMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "system" to stringResource(R.string.lang_system),
                        "ar" to "العربية",
                        "en" to "English",
                    ).forEach { (code, label) ->
                        FilterChip(
                            selected = appLanguage == code,
                            onClick = { onLanguageChanged(code) },
                            label = { Text(label) },
                            colors = settingsChipColors(),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.settings_chart_theme),
                    style = MaterialTheme.typography.labelMedium,
                    color = CryptoDivColors.TextMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = chartBackgroundHex == ChartPayloadBuilder.BG_TRADINGVIEW,
                        onClick = { onChartBackgroundChanged(ChartPayloadBuilder.BG_TRADINGVIEW) },
                        label = { Text("#131722") },
                        colors = settingsChipColors(),
                    )
                    FilterChip(
                        selected = chartBackgroundHex == ChartPayloadBuilder.BG_BINANCE,
                        onClick = { onChartBackgroundChanged(ChartPayloadBuilder.BG_BINANCE) },
                        label = { Text("#0B0E11") },
                        colors = settingsChipColors(),
                    )
                }
            }
        }

        // Indicator Parameters
        Card(
            colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
            border = BorderStroke(1.dp, CryptoDivColors.Border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_indicators_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = CryptoDivColors.Accent,
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParamField("RSI", rsiPeriodText, { rsiPeriodText = it }, Modifier.weight(1f))
                        ParamField("OB", rsiObText, { rsiObText = it }, Modifier.weight(1f))
                        ParamField("OS", rsiOsText, { rsiOsText = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParamField("MACD Fast", macdFastText, { macdFastText = it }, Modifier.weight(1f))
                        ParamField("Slow", macdSlowText, { macdSlowText = it }, Modifier.weight(1f))
                        ParamField("Signal", macdSigText, { macdSigText = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParamField("Pivot Left", pivotLeftText, { pivotLeftText = it }, Modifier.weight(1f))
                        ParamField("Pivot Right", pivotRightText, { pivotRightText = it }, Modifier.weight(1f))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onSaveIndicatorSettings(
                                IndicatorSettings(
                                    rsiPeriod = rsiPeriodText.toIntOrNull() ?: 14,
                                    rsiOverbought = rsiObText.toIntOrNull() ?: 70,
                                    rsiOversold = rsiOsText.toIntOrNull() ?: 30,
                                    macdFast = macdFastText.toIntOrNull() ?: 12,
                                    macdSlow = macdSlowText.toIntOrNull() ?: 26,
                                    macdSignal = macdSigText.toIntOrNull() ?: 9,
                                    pivotLeft = pivotLeftText.toIntOrNull() ?: 5,
                                    pivotRight = pivotRightText.toIntOrNull() ?: 5,
                                ),
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CryptoDivColors.Accent,
                            contentColor = CryptoDivColors.Background,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                    OutlinedButton(
                        onClick = { onSaveIndicatorSettings(IndicatorSettings()) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.action_reset), color = CryptoDivColors.TextMuted)
                    }
                }
            }
        }

        // Background Alerts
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
                    text = stringResource(R.string.settings_alerts_section),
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
                            text = stringResource(R.string.settings_alerts_toggle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CryptoDivColors.TextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.settings_belled_coins_count, belledCoinsCount, watchlistCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = CryptoDivColors.TextMuted,
                        )
                    }
                    Switch(
                        checked = alertsEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onAlertsEnabledChanged(true)
                                }
                            } else {
                                onAlertsEnabledChanged(wantEnabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CryptoDivColors.Background,
                            checkedTrackColor = CryptoDivColors.Accent,
                        ),
                    )
                }

                Text(
                    text = stringResource(R.string.settings_alert_interval),
                    style = MaterialTheme.typography.labelMedium,
                    color = CryptoDivColors.TextMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15L, 30L, 60L).forEach { mins ->
                        FilterChip(
                            selected = alertIntervalMinutes == mins,
                            onClick = { onAlertIntervalChanged(mins) },
                            label = { Text("${mins}m") },
                            colors = settingsChipColors(),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.settings_alert_timeframe),
                    style = MaterialTheme.typography.labelMedium,
                    color = CryptoDivColors.TextMuted,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Timeframe.entries.forEach { tf ->
                        FilterChip(
                            selected = alertTimeframe == tf,
                            onClick = { onAlertTimeframeChanged(tf) },
                            label = { Text(tf.apiValue) },
                            colors = settingsChipColors(),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.settings_battery_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = CryptoDivColors.TextMuted,
                )
            }
        }

        // App Updates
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
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ParamField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = CryptoDivColors.Input,
            unfocusedContainerColor = CryptoDivColors.Input,
            focusedBorderColor = CryptoDivColors.Accent,
            unfocusedBorderColor = CryptoDivColors.Border,
            focusedTextColor = CryptoDivColors.TextPrimary,
            unfocusedTextColor = CryptoDivColors.TextPrimary,
        ),
        modifier = modifier,
    )
}

@Composable
private fun settingsChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = CryptoDivColors.Input,
    labelColor = CryptoDivColors.TextMuted,
    selectedContainerColor = CryptoDivColors.Accent,
    selectedLabelColor = CryptoDivColors.Background,
)
