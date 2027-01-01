package com.cryptodivpro.app.ui.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cryptodivpro.app.data.preferences.AppPreferencesRepository
import com.cryptodivpro.app.data.preferences.IndicatorSettings
import com.cryptodivpro.app.data.remote.KlineStreamEvent
import com.cryptodivpro.app.data.repository.DataFreshness
import com.cryptodivpro.app.data.repository.MarketRepository
import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.Timeframe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class ChartUiState(
    val symbol: String = "BTCUSDT",
    val timeframe: Timeframe = Timeframe.H1,
    val freshness: DataFreshness = DataFreshness.LOADING,
    val errorMessage: String? = null,
    val backgroundHex: String = ChartPayloadBuilder.BG_TRADINGVIEW,
    val showPositionBoxes: Boolean = true,
    val isReplayMode: Boolean = false,
    val isReplayPlaying: Boolean = false,
    val replayBarCount: Int = 0,
    val totalCandleCount: Int = 0,
    val replaySpeedMs: Long = 500L,
    val signals: List<DivergenceSignal> = emptyList(),
    val latestSignal: DivergenceSignal? = null,
    val renderPayloadJson: String? = null,
    val renderGeneration: Long = 0L,
)

@HiltViewModel
class ChartViewModel @Inject constructor(
    private val marketRepository: MarketRepository,
    private val preferences: AppPreferencesRepository,
    private val json: Json,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChartUiState())
    val uiState: StateFlow<ChartUiState> = _uiState.asStateFlow()

    private var allCandles: List<Candle> = emptyList()
    private var liveStreamJob: Job? = null
    private var replayPlayJob: Job? = null
    private var activeIndicatorSettings: IndicatorSettings = IndicatorSettings()
    private var activeConfig: DivergenceConfig = activeIndicatorSettings.toDivergenceConfig()

    init {
        viewModelScope.launch {
            preferences.indicatorSettings.collect { settings ->
                activeIndicatorSettings = settings
                activeConfig = settings.toDivergenceConfig()
                if (allCandles.isNotEmpty()) rebuildPayload(fitContent = false)
            }
        }
        viewModelScope.launch {
            preferences.chartBackgroundHex.collect { hex ->
                if (_uiState.value.backgroundHex != hex) {
                    _uiState.update { it.copy(backgroundHex = hex) }
                    if (allCandles.isNotEmpty()) rebuildPayload(fitContent = false)
                }
            }
        }
    }

    fun loadChart(symbol: String, timeframe: Timeframe) {
        stopReplayPlayback()
        liveStreamJob?.cancel()

        _uiState.update {
            it.copy(
                symbol = symbol,
                timeframe = timeframe,
                freshness = DataFreshness.LOADING,
                errorMessage = null,
                isReplayMode = false,
                isReplayPlaying = false,
            )
        }

        viewModelScope.launch {
            val loaded = marketRepository.loadCandlesWithGapFill(
                symbol = symbol,
                timeframe = timeframe,
                minWarmupCandles = activeConfig.minWarmupCandles,
            )
            allCandles = loaded.candles
            _uiState.update {
                it.copy(
                    freshness = loaded.freshness,
                    errorMessage = loaded.errorMessage,
                    totalCandleCount = allCandles.size,
                    replayBarCount = allCandles.size,
                )
            }
            rebuildPayload(fitContent = true)

            if (loaded.candles.isNotEmpty()) {
                startLiveKlineStream(symbol, timeframe)
            }
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (timeframe == _uiState.value.timeframe && allCandles.isNotEmpty()) return
        loadChart(_uiState.value.symbol, timeframe)
    }

    fun toggleBackgroundTheme() {
        val nextBg = if (_uiState.value.backgroundHex == ChartPayloadBuilder.BG_TRADINGVIEW) {
            ChartPayloadBuilder.BG_BINANCE
        } else {
            ChartPayloadBuilder.BG_TRADINGVIEW
        }
        _uiState.update { it.copy(backgroundHex = nextBg) }
        rebuildPayload(fitContent = false)
    }

    fun togglePositionBoxes() {
        _uiState.update { it.copy(showPositionBoxes = !it.showPositionBoxes) }
        rebuildPayload(fitContent = false)
    }

    fun toggleReplayMode() {
        val current = _uiState.value
        if (current.isReplayMode) {
            // Exit Replay -> restore live candles & stream
            stopReplayPlayback()
            _uiState.update {
                it.copy(
                    isReplayMode = false,
                    isReplayPlaying = false,
                    replayBarCount = allCandles.size,
                )
            }
            rebuildPayload(fitContent = true)
            startLiveKlineStream(current.symbol, current.timeframe)
        } else {
            if (allCandles.size < 20) return
            liveStreamJob?.cancel()
            val closedOnly = allCandles.filter { it.isClosed }
            val startCount = (closedOnly.size - 60).coerceAtLeast(minOf(60, closedOnly.size))
            _uiState.update {
                it.copy(
                    isReplayMode = true,
                    isReplayPlaying = false,
                    totalCandleCount = closedOnly.size,
                    replayBarCount = startCount,
                )
            }
            rebuildPayload(fitContent = true)
        }
    }

    fun stepForward() {
        val state = _uiState.value
        if (!state.isReplayMode) return
        val closedCount = allCandles.count { it.isClosed }
        if (state.replayBarCount >= closedCount) {
            stopReplayPlayback()
            return
        }
        _uiState.update { it.copy(replayBarCount = it.replayBarCount + 1) }
        rebuildPayload(fitContent = false)
    }

    fun stepBackward() {
        val state = _uiState.value
        if (!state.isReplayMode) return
        stopReplayPlayback()
        val minBars = minOf(35, state.totalCandleCount)
        if (state.replayBarCount <= minBars) return
        _uiState.update { it.copy(replayBarCount = it.replayBarCount - 1) }
        rebuildPayload(fitContent = false)
    }

    fun seekReplayTo(barCount: Int) {
        val state = _uiState.value
        if (!state.isReplayMode) return
        val closedCount = allCandles.count { it.isClosed }
        val minBars = minOf(35, closedCount)
        val clamped = barCount.coerceIn(minBars, closedCount)
        _uiState.update { it.copy(replayBarCount = clamped) }
        rebuildPayload(fitContent = false)
    }

    fun toggleReplayPlayPause() {
        val state = _uiState.value
        if (!state.isReplayMode) return
        if (state.isReplayPlaying) {
            stopReplayPlayback()
        } else {
            _uiState.update { it.copy(isReplayPlaying = true) }
            replayPlayJob = viewModelScope.launch {
                while (isActive && _uiState.value.isReplayPlaying) {
                    val closedCount = allCandles.count { it.isClosed }
                    if (_uiState.value.replayBarCount >= closedCount) {
                        stopReplayPlayback()
                        break
                    }
                    stepForward()
                    delay(_uiState.value.replaySpeedMs)
                }
            }
        }
    }

    fun cycleReplaySpeed() {
        val next = when (_uiState.value.replaySpeedMs) {
            800L -> 400L
            400L -> 150L
            else -> 800L
        }
        _uiState.update { it.copy(replaySpeedMs = next) }
    }

    private fun stopReplayPlayback() {
        replayPlayJob?.cancel()
        replayPlayJob = null
        _uiState.update { it.copy(isReplayPlaying = false) }
    }

    private fun startLiveKlineStream(symbol: String, timeframe: Timeframe) {
        liveStreamJob?.cancel()
        liveStreamJob = viewModelScope.launch {
            marketRepository.observeLiveCandles(symbol, timeframe).collect { event ->
                if (_uiState.value.isReplayMode) return@collect
                when (event) {
                    is KlineStreamEvent.CandleUpdate -> {
                        allCandles = MarketRepository.mergeCandles(allCandles, listOf(event.candle))
                        _uiState.update {
                            it.copy(
                                freshness = DataFreshness.LIVE,
                                totalCandleCount = allCandles.size,
                                replayBarCount = allCandles.size,
                            )
                        }
                        rebuildPayload(fitContent = false)
                    }

                    KlineStreamEvent.Reconnected -> {
                        val refilled = marketRepository.loadCandlesWithGapFill(
                            symbol = symbol,
                            timeframe = timeframe,
                            minWarmupCandles = activeConfig.minWarmupCandles,
                        )
                        if (refilled.candles.isNotEmpty()) {
                            allCandles = refilled.candles
                            _uiState.update {
                                it.copy(
                                    freshness = refilled.freshness,
                                    totalCandleCount = allCandles.size,
                                    replayBarCount = allCandles.size,
                                )
                            }
                            rebuildPayload(fitContent = false)
                        }
                    }
                }
            }
        }
    }

    private fun rebuildPayload(fitContent: Boolean) {
        val state = _uiState.value
        if (allCandles.isEmpty()) return

        // CRITICAL: In Replay mode, slice strictly up to replayBarCount of closed candles so
        // indicators and DivergenceEngine NEVER see future candles.
        val visibleCandles = if (state.isReplayMode) {
            allCandles.filter { it.isClosed }.take(state.replayBarCount)
        } else {
            allCandles
        }

        val built = ChartPayloadBuilder.build(
            symbol = state.symbol,
            timeframe = state.timeframe,
            visibleCandles = visibleCandles,
            config = activeConfig,
            backgroundHex = state.backgroundHex,
            rsiOverbought = activeIndicatorSettings.rsiOverbought.toDouble(),
            rsiOversold = activeIndicatorSettings.rsiOversold.toDouble(),
            showPositionBox = state.showPositionBoxes,
            fitContent = fitContent,
        )

        val serialized = json.encodeToString(built.payload)
        _uiState.update {
            it.copy(
                signals = built.analysis.signals,
                latestSignal = built.analysis.signals.lastOrNull(),
                renderPayloadJson = serialized,
                renderGeneration = it.renderGeneration + 1L,
            )
        }
    }
}
