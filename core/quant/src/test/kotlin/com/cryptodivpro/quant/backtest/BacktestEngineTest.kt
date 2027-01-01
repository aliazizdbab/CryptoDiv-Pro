package com.cryptodivpro.quant.backtest

import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.divergence.DivergenceEngine
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class BacktestEngineTest {

    private fun buildTrendingDataset(): List<Candle> {
        val closes = ArrayList<Double>(650)
        for (i in 0 until 500) {
            closes.add(100.0 + sin(i * 0.22) * 3.0)
        }
        fun rampTo(target: Double, steps: Int) {
            val start = closes.last()
            for (s in 1..steps) {
                closes.add(start + (target - start) * (s.toDouble() / steps))
            }
        }
        // Regular Bull setup followed by rally
        rampTo(115.0, 10)
        rampTo(80.0, 6)
        rampTo(96.0, 8)
        rampTo(86.0, 8)
        rampTo(78.5, 10)
        rampTo(95.0, 10)
        rampTo(145.0, 30)

        val startMs = 1_700_000_000_000L
        return closes.mapIndexed { i, close ->
            val open = if (i == 0) close else closes[i - 1]
            val openTime = startMs + i * Timeframe.H1.intervalMs
            Candle(
                openTimeMs = openTime,
                open = open,
                high = close + 0.3,
                low = close - 0.3,
                close = close,
                volume = 1_000.0,
                closeTimeMs = openTime + Timeframe.H1.intervalMs - 1L,
                isClosed = true,
            )
        }
    }

    @Test
    fun backtestUsesIdenticalSignalsAndEntersOnNextOpenAfterConfirmation() {
        val candles = buildTrendingDataset()
        val divConfig = DivergenceConfig(pivotLeft = 5, pivotRight = 5, minWarmupCandles = 500)
        val analysis = DivergenceEngine.analyze("BTCUSDT", Timeframe.H1, candles, divConfig)
        assertTrue("Expected at least 1 signal", analysis.signals.isNotEmpty())

        val report = BacktestEngine.run(
            symbol = "BTCUSDT",
            timeframe = Timeframe.H1,
            candles = candles,
            config = BacktestConfig(
                riskRewardRatio = 2.0,
                feePercentPerSide = 0.1,
                slippagePercent = 0.05,
                divergenceConfig = divConfig,
            ),
        )

        assertTrue("Expected at least 1 executed trade", report.totalTrades >= 1)
        val firstTrade = report.trades.first()
        val firstSig = analysis.signals.distinctBy { it.deduplicationKey }.first()
        assertEquals(firstSig.confirmTimeMs, firstTrade.confirmTimeMs)
        assertEquals(candles[firstSig.confirmIndex + 1].openTimeMs, firstTrade.entryTimeMs)
        assertEquals(report.totalTrades + 1, report.equityCurve.size)
    }

    @Test
    fun sameCandleSlAndTpHitCountsAsStopLoss() {
        val candles = buildTrendingDataset().toMutableList()
        val divConfig = DivergenceConfig(pivotLeft = 5, pivotRight = 5, minWarmupCandles = 500)
        val analysis = DivergenceEngine.analyze("BTCUSDT", Timeframe.H1, candles, divConfig)
        val firstSig = analysis.signals.distinctBy { it.deduplicationKey }.first()
        val entryIdx = firstSig.confirmIndex + 1

        // Make the entry candle a massive volatile bar that breaches BOTH SL and TP!
        val orig = candles[entryIdx]
        candles[entryIdx] = orig.copy(
            high = orig.open * 3.0,
            low = orig.open * 0.1,
        )

        val report = BacktestEngine.run(
            symbol = "BTCUSDT",
            timeframe = Timeframe.H1,
            candles = candles,
            config = BacktestConfig(divergenceConfig = divConfig),
        )

        assertTrue(report.trades.isNotEmpty())
        assertEquals(TradeExitReason.STOP_LOSS, report.trades.first().exitReason)
        assertTrue(report.trades.first().netReturnPercent < 0.0)
    }

    @Test
    fun higherFeesReduceNetReturn() {
        val candles = buildTrendingDataset()
        val lowFee = BacktestEngine.run(
            "BTCUSDT",
            Timeframe.H1,
            candles,
            BacktestConfig(feePercentPerSide = 0.0, slippagePercent = 0.0),
        )
        val highFee = BacktestEngine.run(
            "BTCUSDT",
            Timeframe.H1,
            candles,
            BacktestConfig(feePercentPerSide = 0.5, slippagePercent = 0.2),
        )
        assertTrue(lowFee.netReturnPercent > highFee.netReturnPercent)
    }
}
