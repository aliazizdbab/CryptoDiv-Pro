package com.cryptodivpro.quant.divergence

import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class DivergenceEngineTest {

    private fun buildCandlesFromCloses(
        closes: List<Double>,
        timeframe: Timeframe = Timeframe.H1,
        wickSize: Double = 0.25,
    ): List<Candle> {
        val startMs = 1_700_000_000_000L
        return closes.mapIndexed { i, close ->
            val prev = if (i == 0) close else closes[i - 1]
            val open = prev
            val high = close + wickSize
            val low = close - wickSize
            val openTime = startMs + i * timeframe.intervalMs
            Candle(
                openTimeMs = openTime,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_000.0,
                closeTimeMs = openTime + timeframe.intervalMs - 1L,
                isClosed = true,
            )
        }
    }

    /**
     * Generates a rich 700-bar synthetic market with controlled trends and swings that produces
     * all four divergence types (Regular Bull, Hidden Bull, Regular Bear, Hidden Bear).
     */
    private fun buildAllFourTypesDataset(): List<Candle> {
        val closes = ArrayList<Double>(720)
        // 500-bar warmup oscillation around 100.0
        for (i in 0 until 500) {
            closes.add(100.0 + sin(i * 0.22) * 3.0)
        }

        fun rampTo(target: Double, steps: Int) {
            val start = closes.last()
            for (s in 1..steps) {
                closes.add(start + (target - start) * (s.toDouble() / steps))
            }
        }

        // 1) REGULAR BULL: sharp drop to deep oversold low (p1), bounce, then slower grind to slightly lower low (p2)
        rampTo(115.0, 10)
        rampTo(80.0, 6)   // p1: very sharp drop -> very low RSI
        rampTo(96.0, 8)   // bounce
        rampTo(86.0, 8)   // gradual decline
        rampTo(78.5, 10)  // p2: lower price low than 80.0, but slower drop -> higher RSI low!
        rampTo(98.0, 10)  // confirm right pivot bars (5+)

        // 2) HIDDEN BULL: uptrend with shallow first pullback (high RSI), rally, then sharp pullback to higher low (lower RSI)
        rampTo(130.0, 14)
        rampTo(124.0, 6)  // p1: mild dip -> high RSI
        rampTo(140.0, 10) // strong rally
        rampTo(126.0, 6)  // p2: higher low (126 > 124), sharper 14-point drop -> lower RSI!
        rampTo(142.0, 10) // confirm

        // 3) REGULAR BEAR: sharp rally to overbought high (p1), pullback, then slower grind to slightly higher high (p2)
        rampTo(120.0, 10)
        rampTo(155.0, 6)  // p1: explosive rally -> very high RSI
        rampTo(140.0, 8)  // pullback
        rampTo(150.0, 8)
        rampTo(157.0, 10) // p2: higher price high than 155.0, slower climb -> lower RSI!
        rampTo(138.0, 10) // confirm

        // 4) HIDDEN BEAR: downtrend with mild first bounce (low RSI), selloff, then sharp bounce to lower high (higher RSI)
        rampTo(105.0, 14)
        rampTo(111.0, 6)  // p1: small bounce -> low RSI
        rampTo(95.0, 10)  // sharp selloff
        rampTo(109.0, 6)  // p2: lower high (109 < 111), sharper 14-point bounce -> higher RSI!
        rampTo(94.0, 10)  // confirm

        return buildCandlesFromCloses(closes)
    }

    @Test
    fun detectsAllFourDivergenceTypesWithValidConfirmationDelay() {
        val candles = buildAllFourTypesDataset()
        val result = DivergenceEngine.analyze(
            symbol = "BTCUSDT",
            timeframe = Timeframe.H1,
            candles = candles,
            config = DivergenceConfig(pivotLeft = 5, pivotRight = 5, minWarmupCandles = 500),
        )

        assertTrue("Expected warmup flag to be true for ${candles.size} candles", result.isWarmedUp)

        val detectedTypes = result.signals.map { it.type }.toSet()
        assertTrue("Missing REGULAR_BULL in $detectedTypes", DivergenceType.REGULAR_BULL in detectedTypes)
        assertTrue("Missing HIDDEN_BULL in $detectedTypes", DivergenceType.HIDDEN_BULL in detectedTypes)
        assertTrue("Missing REGULAR_BEAR in $detectedTypes", DivergenceType.REGULAR_BEAR in detectedTypes)
        assertTrue("Missing HIDDEN_BEAR in $detectedTypes", DivergenceType.HIDDEN_BEAR in detectedTypes)

        for (sig in result.signals) {
            assertEquals(5, sig.confirmationDelayBars)
            assertEquals(sig.secondPivotIndex + 5, sig.confirmIndex)
            assertEquals(result.closedCandles[sig.confirmIndex].closeTimeMs, sig.confirmTimeMs)
            val dist = sig.secondPivotIndex - sig.firstPivotIndex
            assertTrue("Pivot distance $dist out of 5..60", dist in 5..60)
        }
    }

    @Test
    fun strictNonRepaintingInvariantHoldsAcrossEveryBarAndUnclosedCandle() {
        val candles = buildAllFourTypesDataset()
        val config = DivergenceConfig(pivotLeft = 5, pivotRight = 5, minWarmupCandles = 500)
        val fullResult = DivergenceEngine.analyze("ETHUSDT", Timeframe.H4, candles, config)
        val fullByKey = fullResult.signals.associateBy { it.indicatorKey }

        var previousSignals = emptyMap<String, DivergenceSignal>()

        for (k in 500..candles.size) {
            val prefix = candles.take(k)
            val stepResult = DivergenceEngine.analyze("ETHUSDT", Timeframe.H4, prefix, config)
            val currentByKey = stepResult.signals.associateBy { it.indicatorKey }

            // 1) No signal may claim a confirmation bar beyond the current closed bar (k - 1).
            for (sig in stepResult.signals) {
                assertTrue(
                    "Signal confirmed at ${sig.confirmIndex} with only $k bars!",
                    sig.confirmIndex <= k - 1,
                )
            }

            // 2) Every previously emitted signal must still exist with 100% identical values.
            for ((key, prevSig) in previousSignals) {
                val nowSig = currentByKey[key]
                assertEquals("Signal repainted or vanished at bar $k: $key", prevSig, nowSig)
            }

            // 3) Every signal emitted at bar k must still exist identically in the full series.
            for ((key, sig) in currentByKey) {
                assertEquals("Signal changed later in full series: $key", sig, fullByKey[key])
            }

            previousSignals = currentByKey
        }

        // 4) Appending an unclosed candle with an extreme price spike must NEVER change signals.
        val last = candles.last()
        val unclosedSpike = Candle(
            openTimeMs = last.openTimeMs + Timeframe.H4.intervalMs,
            open = last.close,
            high = last.close * 3.0,
            low = last.close * 0.2,
            close = last.close * 2.5,
            volume = 999_999.0,
            closeTimeMs = last.closeTimeMs + Timeframe.H4.intervalMs,
            isClosed = false,
        )
        val withUnclosed = DivergenceEngine.analyze(
            symbol = "ETHUSDT",
            timeframe = Timeframe.H4,
            candles = candles + unclosedSpike,
            config = config,
        )
        assertEquals(fullResult.signals, withUnclosed.signals)
    }

    @Test
    fun pivotDistanceOutsideConfiguredRangeProducesNoSignals() {
        val candles = buildAllFourTypesDataset()
        // Restrict maxPivotDistance to 1 while pivotLeft/Right=5 makes adjacent pivots >= 6 bars apart.
        val result = DivergenceEngine.analyze(
            symbol = "SOLUSDT",
            timeframe = Timeframe.M15,
            candles = candles,
            config = DivergenceConfig(
                pivotLeft = 5,
                pivotRight = 5,
                minPivotDistance = 1,
                maxPivotDistance = 3,
                minWarmupCandles = 500,
            ),
        )
        assertTrue("Expected zero signals when maxPivotDistance < minimum possible pivot spacing", result.signals.isEmpty())
    }
}
