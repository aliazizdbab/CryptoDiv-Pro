package com.cryptodivpro.app.ui.chart

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewAssetLoader
import com.cryptodivpro.app.R
import com.cryptodivpro.app.data.repository.DataFreshness
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.Timeframe

class ChartJsBridge(
    private val onReady: () -> Unit,
    private val onError: (String) -> Unit,
) {
    @JavascriptInterface
    fun onChartReady() {
        onReady()
    }

    @JavascriptInterface
    fun onChartError(message: String) {
        onError(message)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ChartScreen(
    symbol: String,
    timeframe: Timeframe,
    modifier: Modifier = Modifier,
    viewModel: ChartViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var chartReady by remember { mutableStateOf(false) }
    var jsError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(symbol, timeframe) {
        viewModel.loadChart(symbol, timeframe)
    }

    LaunchedEffect(chartReady, state.renderGeneration, state.renderPayloadJson) {
        val payload = state.renderPayloadJson ?: return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        if (chartReady) {
            wv.evaluateJavascript("window.CryptoDivChart && window.CryptoDivChart.render($payload);", null)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CryptoDivColors.Background),
    ) {
        // Top Toolbar: Symbol, Timeframes, Theme Toggle, Replay Toggle
        Box(modifier = Modifier.zIndex(2f)) {
            ChartToolbar(
                state = state,
                onTimeframeSelected = viewModel::selectTimeframe,
                onToggleTheme = viewModel::toggleBackgroundTheme,
                onToggleBoxes = viewModel::togglePositionBoxes,
                onToggleReplay = viewModel::toggleReplayMode,
            )
        }

        // Latest confirmed signal banner (shows non-repainting confirmation delay)
        state.latestSignal?.let { sig ->
            val color = when (sig.type) {
                DivergenceType.REGULAR_BULL, DivergenceType.HIDDEN_BULL -> CryptoDivColors.Bull
                DivergenceType.REGULAR_BEAR, DivergenceType.HIDDEN_BEAR -> CryptoDivColors.Bear
            }
            Surface(
                color = color.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.chart_latest_signal_banner,
                        sig.indicator.name,
                        sig.type.name.replace('_', ' '),
                        sig.confirmationDelayBars,
                    ),
                    color = color,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // Chart WebView (always LTR, strictly clipped to its weighted container)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds(),
                    factory = { ctx ->
                        val assetLoader = WebViewAssetLoader.Builder()
                            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                            .build()

                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(android.graphics.Color.parseColor(state.backgroundHex))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false

                            addJavascriptInterface(
                                ChartJsBridge(
                                    onReady = { post { chartReady = true } },
                                    onError = { err -> post { jsError = err } },
                                ),
                                "CryptoDivAndroid",
                            )

                            webChromeClient = object : WebChromeClient() {
                                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                                    if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                        post { jsError = consoleMessage.message() }
                                    }
                                    return super.onConsoleMessage(consoleMessage)
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

                                override fun onPageFinished(view: WebView, url: String?) {
                                    super.onPageFinished(view, url)
                                    post { chartReady = true }
                                }
                            }

                            loadUrl("https://appassets.androidplatform.net/assets/chart/index.html")
                            webViewRef = this
                        }
                    },
                    update = { wv ->
                        wv.setBackgroundColor(android.graphics.Color.parseColor(state.backgroundHex))
                    },
                    onRelease = { wv ->
                        webViewRef = null
                        chartReady = false
                        wv.destroy()
                    },
                )
            }

            if (state.freshness == DataFreshness.LOADING && state.renderPayloadJson == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CryptoDivColors.Background.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = CryptoDivColors.Accent)
                }
            }

            val visibleError = jsError ?: if (state.freshness == DataFreshness.ERROR ||
                (state.freshness == DataFreshness.OFFLINE && state.renderPayloadJson == null)
            ) {
                state.errorMessage ?: stringResource(R.string.status_error)
            } else {
                null
            }

            if (visibleError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CryptoDivColors.Background.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = visibleError,
                            color = CryptoDivColors.Bear,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = {
                            jsError = null
                            viewModel.loadChart(state.symbol, state.timeframe)
                        }) {
                            Text(stringResource(R.string.action_retry), color = CryptoDivColors.Accent)
                        }
                    }
                }
            }
        }

        // Replay Controls Dock
        if (state.isReplayMode) {
            ReplayControlsBar(
                barCount = state.replayBarCount,
                totalBars = state.totalCandleCount,
                isPlaying = state.isReplayPlaying,
                speedMs = state.replaySpeedMs,
                onStepBack = viewModel::stepBackward,
                onPlayPause = viewModel::toggleReplayPlayPause,
                onStepForward = viewModel::stepForward,
                onSeek = viewModel::seekReplayTo,
                onCycleSpeed = viewModel::cycleReplaySpeed,
            )
        }
    }
}

@Composable
private fun ChartToolbar(
    state: ChartUiState,
    onTimeframeSelected: (Timeframe) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleBoxes: () -> Unit,
    onToggleReplay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CryptoDivColors.Surface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = state.symbol,
                    color = CryptoDivColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = state.showPositionBoxes,
                    onClick = onToggleBoxes,
                    label = { Text("R:R", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CryptoDivColors.Input,
                        labelColor = CryptoDivColors.TextMuted,
                        selectedContainerColor = CryptoDivColors.Accent,
                        selectedLabelColor = CryptoDivColors.Background,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                FilterChip(
                    selected = state.isReplayMode,
                    onClick = onToggleReplay,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    label = { Text(stringResource(R.string.chart_replay), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CryptoDivColors.Input,
                        labelColor = CryptoDivColors.TextMuted,
                        selectedContainerColor = CryptoDivColors.Accent,
                        selectedLabelColor = CryptoDivColors.Background,
                    ),
                )
                IconButton(onClick = onToggleTheme, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Contrast,
                        contentDescription = stringResource(R.string.chart_toggle_bg),
                        tint = CryptoDivColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Timeframe.entries.forEach { tf ->
                FilterChip(
                    selected = state.timeframe == tf,
                    onClick = { onTimeframeSelected(tf) },
                    label = { Text(tf.apiValue, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CryptoDivColors.Input,
                        labelColor = CryptoDivColors.TextMuted,
                        selectedContainerColor = CryptoDivColors.Accent,
                        selectedLabelColor = CryptoDivColors.Background,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ReplayControlsBar(
    barCount: Int,
    totalBars: Int,
    isPlaying: Boolean,
    speedMs: Long,
    onStepBack: () -> Unit,
    onPlayPause: () -> Unit,
    onStepForward: () -> Unit,
    onSeek: (Int) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    Surface(
        color = CryptoDivColors.Surface,
        border = BorderStroke(1.dp, CryptoDivColors.Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.chart_replay_no_future),
                    color = CryptoDivColors.Accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "$barCount / $totalBars",
                        color = CryptoDivColors.TextMuted,
                        fontSize = 11.sp,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }

            val minVal = minOf(35, totalBars).toFloat()
            val maxVal = maxOf(minVal + 1f, totalBars.toFloat())
            Slider(
                value = barCount.toFloat().coerceIn(minVal, maxVal),
                onValueChange = { onSeek(it.toInt()) },
                valueRange = minVal..maxVal,
                colors = SliderDefaults.colors(
                    thumbColor = CryptoDivColors.Accent,
                    activeTrackColor = CryptoDivColors.Accent,
                    inactiveTrackColor = CryptoDivColors.Border,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onStepBack) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.chart_replay_prev),
                        tint = CryptoDivColors.TextPrimary,
                    )
                }
                IconButton(onClick = onPlayPause) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.chart_replay_play_pause),
                        tint = CryptoDivColors.Accent,
                    )
                }
                IconButton(onClick = onStepForward) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.chart_replay_next),
                        tint = CryptoDivColors.TextPrimary,
                    )
                }
                TextButton(onClick = onCycleSpeed) {
                    val label = when (speedMs) {
                        800L -> "0.5x"
                        400L -> "1x"
                        else -> "2x"
                    }
                    Text(label, color = CryptoDivColors.TextMuted, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
