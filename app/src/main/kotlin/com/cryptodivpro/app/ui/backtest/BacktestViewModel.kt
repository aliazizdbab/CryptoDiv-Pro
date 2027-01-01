package com.cryptodivpro.app.ui.backtest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cryptodivpro.app.data.preferences.AppPreferencesRepository
import com.cryptodivpro.app.data.repository.MarketRepository
import com.cryptodivpro.quant.backtest.BacktestConfig
import com.cryptodivpro.quant.backtest.BacktestEngine
import com.cryptodivpro.quant.backtest.BacktestReport
import com.cryptodivpro.quant.model.Timeframe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class BacktestRangePreset(val days: Int, val label: String) {
    DAYS_7(7, "7D"),
    DAYS_30(30, "30D"),
    DAYS_90(90, "90D"),
    DAYS_180(180, "180D"),
}

data class BacktestUiState(
    val symbol: String = "BTCUSDT",
    val timeframe: Timeframe = Timeframe.H1,
    val rangePreset: BacktestRangePreset = BacktestRangePreset.DAYS_30,
    val rrInput: String = "2.0",
    val feeInput: String = "0.10",
    val slippageInput: String = "0.05",
    val atrBufferInput: String = "0.5",
    val isRunning: Boolean = false,
    val errorMessage: String? = null,
    val report: BacktestReport? = null,
)

@HiltViewModel
class BacktestViewModel @Inject constructor(
    private val marketRepository: MarketRepository,
    private val preferences: AppPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BacktestUiState())
    val uiState: StateFlow<BacktestUiState> = _uiState.asStateFlow()

    fun syncSymbolIfIdle(symbol: String, timeframe: Timeframe) {
        if (_uiState.value.report == null && !_uiState.value.isRunning) {
            _uiState.update { it.copy(symbol = symbol, timeframe = timeframe) }
        }
    }

    fun onSymbolChanged(value: String) {
        _uiState.update { it.copy(symbol = value.uppercase().trim()) }
    }

    fun onTimeframeSelected(tf: Timeframe) {
        _uiState.update { it.copy(timeframe = tf) }
    }

    fun onRangeSelected(preset: BacktestRangePreset) {
        _uiState.update { it.copy(rangePreset = preset) }
    }

    fun onRrChanged(value: String) = _uiState.update { it.copy(rrInput = value) }
    fun onFeeChanged(value: String) = _uiState.update { it.copy(feeInput = value) }
    fun onSlippageChanged(value: String) = _uiState.update { it.copy(slippageInput = value) }
    fun onAtrBufferChanged(value: String) = _uiState.update { it.copy(atrBufferInput = value) }

    fun runBacktest() {
        val state = _uiState.value
        val symbol = state.symbol.trim().uppercase()
        if (symbol.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid USDT symbol (e.g. BTCUSDT).") }
            return
        }

        val rr = state.rrInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 2.0
        val fee = state.feeInput.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.1
        val slippage = state.slippageInput.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.05
        val atrBuffer = state.atrBufferInput.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.5

        _uiState.update { it.copy(isRunning = true, errorMessage = null) }

        viewModelScope.launch {
            val endMs = System.currentTimeMillis()
            val startMs = endMs - state.rangePreset.days.toLong() * 24L * 60L * 60L * 1000L
            val divConfig = preferences.indicatorSettings.first().toDivergenceConfig()

            val loaded = marketRepository.loadHistoricalRangeForBacktest(
                symbol = symbol,
                timeframe = state.timeframe,
                startTimeMs = startMs,
                endTimeMs = endMs,
                warmupBars = divConfig.minWarmupCandles,
            )

            if (loaded.candles.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        errorMessage = loaded.errorMessage ?: "No historical candles returned for $symbol.",
                    )
                }
                return@launch
            }

            val report = withContext(Dispatchers.Default) {
                BacktestEngine.run(
                    symbol = symbol,
                    timeframe = state.timeframe,
                    candles = loaded.candles,
                    config = BacktestConfig(
                        riskRewardRatio = rr,
                        atrBufferMultiplier = atrBuffer,
                        feePercentPerSide = fee,
                        slippagePercent = slippage,
                        startTimeMs = startMs,
                        endTimeMs = endMs,
                        divergenceConfig = divConfig,
                    ),
                )
            }

            _uiState.update {
                it.copy(
                    isRunning = false,
                    errorMessage = loaded.errorMessage,
                    report = report,
                )
            }
        }
    }
}
