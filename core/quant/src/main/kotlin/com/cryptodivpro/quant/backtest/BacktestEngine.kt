package com.cryptodivpro.quant.backtest

import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.divergence.DivergenceEngine
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.IndicatorType
import com.cryptodivpro.quant.model.Timeframe
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max

@Serializable
data class BacktestConfig(
    val riskRewardRatio: Double = 2.0,
    val atrBufferMultiplier: Double = 0.5,
    val feePercentPerSide: Double = 0.1,
    val slippagePercent: Double = 0.05,
    val initialCapital: Double = 10_000.0,
    val startTimeMs: Long? = null,
    val endTimeMs: Long? = null,
    val divergenceConfig: DivergenceConfig = DivergenceConfig(),
) {
    init {
        require(riskRewardRatio > 0.0) { "R:R must be > 0" }
        require(atrBufferMultiplier >= 0.0) { "ATR buffer must be >= 0" }
        require(feePercentPerSide >= 0.0) { "Fee must be >= 0" }
        require(slippagePercent >= 0.0) { "Slippage must be >= 0" }
        require(initialCapital > 0.0) { "Initial capital must be > 0" }
    }
}

@Serializable
enum class TradeSide {
    LONG,
    SHORT,
}

@Serializable
enum class TradeExitReason {
    TAKE_PROFIT,
    STOP_LOSS,
    END_OF_DATA,
}

@Serializable
data class BacktestTrade(
    val side: TradeSide,
    val indicator: IndicatorType,
    val divergenceType: DivergenceType,
    val confirmTimeMs: Long,
    val entryTimeMs: Long,
    val exitTimeMs: Long,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val exitPrice: Double,
    val exitReason: TradeExitReason,
    val netReturnPercent: Double,
    val equityAfterTrade: Double,
)

@Serializable
data class EquityPoint(
    val timeMs: Long,
    val equity: Double,
)

@Serializable
data class BacktestReport(
    val symbol: String,
    val timeframe: Timeframe,
    val totalTrades: Int,
    val winningTrades: Int,
    val losingTrades: Int,
    val winRatePercent: Double,
    val netReturnPercent: Double,
    val profitFactor: Double,
    val maxDrawdownPercent: Double,
    val finalEquity: Double,
    val equityCurve: List<EquityPoint>,
    val trades: List<BacktestTrade>,
)

/**
 * Pure Kotlin backtesting engine sharing the exact same [DivergenceEngine] as Scanner, Chart, and Alerts.
 *
 * Rules:
 * - Entry at the next closed candle's open (`confirmIndex + 1`) after pivot confirmation.
 * - Stop loss placed beyond the second pivot with an ATR buffer.
 * - Fees (default 0.1% per side) and slippage (default 0.05% per side) deducted on entry & exit.
 * - Conservative intrabar rule: if both SL and TP are hit in the same candle, SL is counted.
 */
object BacktestEngine {

    fun run(
        symbol: String,
        timeframe: Timeframe,
        candles: List<Candle>,
        config: BacktestConfig = BacktestConfig(),
    ): BacktestReport {
        val analysis = DivergenceEngine.analyze(symbol, timeframe, candles, config.divergenceConfig)
        val closed = analysis.closedCandles

        if (closed.isEmpty()) {
            return emptyReport(symbol, timeframe, config.initialCapital)
        }

        val slippage = config.slippagePercent / 100.0
        val feeRate = config.feePercentPerSide / 100.0

        var equity = config.initialCapital
        var peakEquity = equity
        var maxDrawdownPct = 0.0
        var grossProfit = 0.0
        var grossLoss = 0.0

        val equityCurve = mutableListOf(
            EquityPoint(
                timeMs = config.startTimeMs ?: closed.first().openTimeMs,
                equity = equity,
            ),
        )
        val trades = mutableListOf<BacktestTrade>()

        // Deduplicate simultaneous RSI/MACD signals on the exact same confirmation bar so we don't
        // double-enter on one candle, and only consider signals within the requested date range.
        val eligibleSignals = analysis.signals
            .distinctBy { it.deduplicationKey }
            .filter { sig ->
                val entryIdx = sig.confirmIndex + 1
                if (entryIdx >= closed.size) return@filter false
                val entryTime = closed[entryIdx].openTimeMs
                val afterStart = config.startTimeMs == null || entryTime >= config.startTimeMs
                val beforeEnd = config.endTimeMs == null || entryTime <= config.endTimeMs
                afterStart && beforeEnd
            }

        var nextFreeBarIndex = 0

        for (sig in eligibleSignals) {
            val entryIdx = sig.confirmIndex + 1
            if (entryIdx < nextFreeBarIndex || entryIdx >= closed.size) continue

            val entryCandle = closed[entryIdx]
            val isLong = sig.type == DivergenceType.REGULAR_BULL || sig.type == DivergenceType.HIDDEN_BULL
            val side = if (isLong) TradeSide.LONG else TradeSide.SHORT

            val rawEntry = entryCandle.open
            val entryPrice = if (isLong) rawEntry * (1.0 + slippage) else rawEntry * (1.0 - slippage)

            val atrValue = analysis.atr.getOrNull(sig.confirmIndex)?.takeIf { it.isFinite() }
                ?: (rawEntry * 0.005)
            val buffer = atrValue * config.atrBufferMultiplier

            val stopLoss = if (isLong) {
                minOf(sig.secondPivotPrice - buffer, entryPrice - buffer)
            } else {
                maxOf(sig.secondPivotPrice + buffer, entryPrice + buffer)
            }

            val risk = abs(entryPrice - stopLoss)
            if (risk <= 0.0 || !risk.isFinite()) continue

            val takeProfit = if (isLong) {
                entryPrice + risk * config.riskRewardRatio
            } else {
                entryPrice - risk * config.riskRewardRatio
            }

            var exitIdx = closed.lastIndex
            var exitReason = TradeExitReason.END_OF_DATA
            var rawExitPrice = closed.last().close

            for (i in entryIdx until closed.size) {
                val bar = closed[i]
                if (config.endTimeMs != null && bar.openTimeMs > config.endTimeMs) {
                    exitIdx = (i - 1).coerceAtLeast(entryIdx)
                    rawExitPrice = closed[exitIdx].close
                    exitReason = TradeExitReason.END_OF_DATA
                    break
                }

                val slHit = if (isLong) bar.low <= stopLoss else bar.high >= stopLoss
                val tpHit = if (isLong) bar.high >= takeProfit else bar.low <= takeProfit

                // Conservative rule: if both SL and TP are hit in the same candle, count SL.
                if (slHit) {
                    exitIdx = i
                    rawExitPrice = stopLoss
                    exitReason = TradeExitReason.STOP_LOSS
                    break
                } else if (tpHit) {
                    exitIdx = i
                    rawExitPrice = takeProfit
                    exitReason = TradeExitReason.TAKE_PROFIT
                    break
                }
            }

            val exitPrice = if (isLong) {
                rawExitPrice * (1.0 - slippage)
            } else {
                rawExitPrice * (1.0 + slippage)
            }

            val grossReturn = if (isLong) {
                (exitPrice - entryPrice) / entryPrice
            } else {
                (entryPrice - exitPrice) / entryPrice
            }
            // Deduct entry + exit fees
            val netReturn = (1.0 + grossReturn) * (1.0 - feeRate) * (1.0 - feeRate) - 1.0
            val pnlDollar = equity * netReturn
            equity += pnlDollar

            if (pnlDollar >= 0.0) grossProfit += pnlDollar else grossLoss += abs(pnlDollar)

            if (equity > peakEquity) peakEquity = equity
            val ddPct = if (peakEquity > 0.0) ((peakEquity - equity) / peakEquity) * 100.0 else 0.0
            maxDrawdownPct = max(maxDrawdownPct, ddPct)

            val exitTimeMs = closed[exitIdx].closeTimeMs
            trades.add(
                BacktestTrade(
                    side = side,
                    indicator = sig.indicator,
                    divergenceType = sig.type,
                    confirmTimeMs = sig.confirmTimeMs,
                    entryTimeMs = entryCandle.openTimeMs,
                    exitTimeMs = exitTimeMs,
                    entryPrice = entryPrice,
                    stopLoss = stopLoss,
                    takeProfit = takeProfit,
                    exitPrice = exitPrice,
                    exitReason = exitReason,
                    netReturnPercent = netReturn * 100.0,
                    equityAfterTrade = equity,
                ),
            )
            equityCurve.add(EquityPoint(timeMs = exitTimeMs, equity = equity))
            nextFreeBarIndex = exitIdx + 1
        }

        val totalTrades = trades.size
        val wins = trades.count { it.netReturnPercent > 0.0 }
        val losses = totalTrades - wins
        val winRate = if (totalTrades > 0) (wins.toDouble() / totalTrades) * 100.0 else 0.0
        val netReturnPct = ((equity - config.initialCapital) / config.initialCapital) * 100.0
        val profitFactor = when {
            grossLoss > 0.0 -> grossProfit / grossLoss
            grossProfit > 0.0 -> Double.POSITIVE_INFINITY
            else -> 0.0
        }

        return BacktestReport(
            symbol = symbol,
            timeframe = timeframe,
            totalTrades = totalTrades,
            winningTrades = wins,
            losingTrades = losses,
            winRatePercent = winRate,
            netReturnPercent = netReturnPct,
            profitFactor = profitFactor,
            maxDrawdownPercent = maxDrawdownPct,
            finalEquity = equity,
            equityCurve = equityCurve,
            trades = trades,
        )
    }

    private fun emptyReport(symbol: String, timeframe: Timeframe, initialCapital: Double): BacktestReport =
        BacktestReport(
            symbol = symbol,
            timeframe = timeframe,
            totalTrades = 0,
            winningTrades = 0,
            losingTrades = 0,
            winRatePercent = 0.0,
            netReturnPercent = 0.0,
            profitFactor = 0.0,
            maxDrawdownPercent = 0.0,
            finalEquity = initialCapital,
            equityCurve = listOf(EquityPoint(0L, initialCapital)),
            trades = emptyList(),
        )
}
