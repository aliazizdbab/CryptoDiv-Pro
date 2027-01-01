package com.cryptodivpro.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cryptodivpro.app.alerts.AlertNotificationHelper
import com.cryptodivpro.app.ui.backtest.BacktestScreen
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
import java.util.Locale

data class ChartDeepLink(
    val symbol: String,
    val timeframe: Timeframe,
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val _deepLink = MutableStateFlow<ChartDeepLink?>(null)
    private val deepLink = _deepLink.asStateFlow()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        setContent {
            val pendingLink by deepLink.collectAsStateWithLifecycle()
            CryptoDivRootScreen(
                pendingDeepLink = pendingLink,
                onDeepLinkConsumed = { _deepLink.value = null },
            )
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
    val activityContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val updateState by updateViewModel.updateState.collectAsStateWithLifecycle()
    val appLanguage by updateViewModel.appLanguage.collectAsStateWithLifecycle()
    val chartBackgroundHex by updateViewModel.chartBackgroundHex.collectAsStateWithLifecycle()
    val indicatorSettings by updateViewModel.indicatorSettings.collectAsStateWithLifecycle()
    val autoCheckUpdates by updateViewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val lastUpdateCheckMs by updateViewModel.lastUpdateCheckMs.collectAsStateWithLifecycle()
    val alertsEnabled by updateViewModel.alertsEnabled.collectAsStateWithLifecycle()
    val alertIntervalMinutes by updateViewModel.alertIntervalMinutes.collectAsStateWithLifecycle()
    val alertTimeframe by updateViewModel.alertTimeframe.collectAsStateWithLifecycle()
    val watchlistCount by updateViewModel.watchlistCount.collectAsStateWithLifecycle()
    val belledCoinsCount by updateViewModel.belledCoinsCount.collectAsStateWithLifecycle()

    val effectiveLocale = remember(appLanguage, baseConfig) {
        when (appLanguage) {
            "ar" -> Locale.forLanguageTag("ar")
            "en" -> Locale.forLanguageTag("en")
            else -> baseConfig.locales[0] ?: Locale.getDefault()
        }
    }
    val isArabic = effectiveLocale.language.equals("ar", ignoreCase = true)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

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

    // Keep LocalContext as the real ComponentActivity so hiltViewModel() and WebView work natively!
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        CryptoDivProTheme(isArabic = isArabic) {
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

                    2 -> BacktestScreen(
                        initialSymbol = selectedSymbol,
                        initialTimeframe = Timeframe.valueOf(selectedTimeframeName),
                        modifier = Modifier.padding(innerPadding),
                    )

                    else -> SettingsScreen(
                        appLanguage = appLanguage,
                        chartBackgroundHex = chartBackgroundHex,
                        indicatorSettings = indicatorSettings,
                        autoCheckUpdates = autoCheckUpdates,
                        lastUpdateCheckMs = lastUpdateCheckMs,
                        alertsEnabled = alertsEnabled,
                        alertIntervalMinutes = alertIntervalMinutes,
                        alertTimeframe = alertTimeframe,
                        watchlistCount = watchlistCount,
                        belledCoinsCount = belledCoinsCount,
                        onLanguageChanged = { newLang ->
                            if (newLang != appLanguage) {
                                LocaleHelper.saveLanguage(activityContext, newLang)
                                updateViewModel.setAppLanguage(newLang)
                                (activityContext as? Activity)?.recreate()
                            }
                        },
                        onChartBackgroundChanged = updateViewModel::setChartBackgroundHex,
                        onSaveIndicatorSettings = updateViewModel::saveIndicatorSettings,
                        onAutoCheckUpdatesChanged = updateViewModel::setAutoCheckUpdates,
                        onAlertsEnabledChanged = { enabled -> updateViewModel.setAlertsEnabled(activityContext, enabled) },
                        onAlertIntervalChanged = { mins -> updateViewModel.setAlertIntervalMinutes(activityContext, mins) },
                        onAlertTimeframeChanged = updateViewModel::setAlertTimeframe,
                        onCheckForUpdates = updateViewModel::checkManually,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }

            UpdateDialog(
                state = updateState,
                onDownload = updateViewModel::downloadAndInstall,
                onCancelDownload = updateViewModel::cancelDownload,
                onOpenInstallPermission = {
                    activityContext.startActivity(updateViewModel.createUnknownSourcesSettingsIntent())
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
    }
}
