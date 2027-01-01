package com.cryptodivpro.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cryptodivpro.app.alerts.AlertNotificationHelper
import com.cryptodivpro.app.ui.chart.ChartScreen
import com.cryptodivpro.app.ui.scanner.ScannerScreen
import com.cryptodivpro.app.ui.settings.SettingsScreen
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import com.cryptodivpro.app.ui.theme.CryptoDivProTheme
import com.cryptodivpro.app.ui.updater.UpdateDialog
import com.cryptodivpro.app.updater.UpdateViewModel
import com.cryptodivpro.quant.model.Timeframe
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChartDeepLink(
    val symbol: String,
    val timeframe: Timeframe,
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val _deepLink = MutableStateFlow<ChartDeepLink?>(null)
    private val deepLink = _deepLink.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        setContent {
            CryptoDivProTheme {
                val pendingLink by deepLink.collectAsStateWithLifecycle()
                CryptoDivRootScreen(
                    pendingDeepLink = pendingLink,
                    onDeepLinkConsumed = { _deepLink.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val symbol = intent?.getStringExtra(AlertNotificationHelper.EXTRA_OPEN_SYMBOL) ?: return
        val tfApi = intent.getStringExtra(AlertNotificationHelper.EXTRA_OPEN_TIMEFRAME)
        val tf = Timeframe.fromApiValue(tfApi ?: "") ?: Timeframe.H1
        _deepLink.value = ChartDeepLink(symbol = symbol, timeframe = tf)
    }
}

private data class NavTab(
    val labelRes: Int,
    val icon: ImageVector,
)

@Composable
private fun CryptoDivRootScreen(
    pendingDeepLink: ChartDeepLink?,
    onDeepLinkConsumed: () -> Unit,
    updateViewModel: UpdateViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val updateState by updateViewModel.updateState.collectAsStateWithLifecycle()
    val autoCheckUpdates by updateViewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val lastUpdateCheckMs by updateViewModel.lastUpdateCheckMs.collectAsStateWithLifecycle()
    val alertsEnabled by updateViewModel.alertsEnabled.collectAsStateWithLifecycle()
    val alertIntervalMinutes by updateViewModel.alertIntervalMinutes.collectAsStateWithLifecycle()
    val alertTimeframe by updateViewModel.alertTimeframe.collectAsStateWithLifecycle()
    val watchlistCount by updateViewModel.watchlistCount.collectAsStateWithLifecycle()
    val belledCoinsCount by updateViewModel.belledCoinsCount.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        updateViewModel.checkOnLaunch()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateViewModel.resumeInstallAfterPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tabs = listOf(
        NavTab(R.string.nav_scanner, Icons.Filled.Radar),
        NavTab(R.string.nav_chart, Icons.Filled.CandlestickChart),
        NavTab(R.string.nav_backtest, Icons.Filled.History),
        NavTab(R.string.nav_settings, Icons.Filled.Settings),
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedSymbol by rememberSaveable { mutableStateOf("BTCUSDT") }
    var selectedTimeframeName by rememberSaveable { mutableStateOf(Timeframe.H1.name) }

    LaunchedEffect(pendingDeepLink) {
        if (pendingDeepLink != null) {
            selectedSymbol = pendingDeepLink.symbol
            selectedTimeframeName = pendingDeepLink.timeframe.name
            selectedTab = 1
            onDeepLinkConsumed()
        }
    }

    Scaffold(
        containerColor = CryptoDivColors.Background,
        bottomBar = {
            NavigationBar(containerColor = CryptoDivColors.Surface) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                        label = { Text(stringResource(tab.labelRes)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        when (selectedTab) {
            0 -> ScannerScreen(
                onPairSelected = { symbol, timeframe ->
                    selectedSymbol = symbol
                    selectedTimeframeName = timeframe.name
                    selectedTab = 1
                },
                modifier = Modifier.padding(innerPadding),
            )

            1 -> ChartScreen(
                symbol = selectedSymbol,
                timeframe = Timeframe.valueOf(selectedTimeframeName),
                modifier = Modifier.padding(innerPadding),
            )

            3 -> SettingsScreen(
                autoCheckUpdates = autoCheckUpdates,
                lastUpdateCheckMs = lastUpdateCheckMs,
                alertsEnabled = alertsEnabled,
                alertIntervalMinutes = alertIntervalMinutes,
                alertTimeframe = alertTimeframe,
                watchlistCount = watchlistCount,
                belledCoinsCount = belledCoinsCount,
                onAutoCheckUpdatesChanged = updateViewModel::setAutoCheckUpdates,
                onAlertsEnabledChanged = { enabled -> updateViewModel.setAlertsEnabled(context, enabled) },
                onAlertIntervalChanged = { mins -> updateViewModel.setAlertIntervalMinutes(context, mins) },
                onAlertTimeframeChanged = updateViewModel::setAlertTimeframe,
                onCheckForUpdates = updateViewModel::checkManually,
                modifier = Modifier.padding(innerPadding),
            )

            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "$selectedSymbol • ${Timeframe.valueOf(selectedTimeframeName).apiValue}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = CryptoDivColors.Accent,
                )
                Text(
                    text = stringResource(tabs[selectedTab].labelRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = CryptoDivColors.TextPrimary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = CryptoDivColors.TextMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }

    UpdateDialog(
        state = updateState,
        onDownload = updateViewModel::downloadAndInstall,
        onCancelDownload = updateViewModel::cancelDownload,
        onOpenInstallPermission = {
            context.startActivity(updateViewModel.createUnknownSourcesSettingsIntent())
        },
        onRetry = { release ->
            if (release != null) {
                updateViewModel.downloadAndInstall(release)
            } else {
                updateViewModel.checkManually()
            }
        },
        onDismiss = updateViewModel::dismiss,
    )
}
