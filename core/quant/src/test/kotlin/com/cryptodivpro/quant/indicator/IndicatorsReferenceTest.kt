package com.cryptodivpro.quant.indicator

import com.cryptodivpro.quant.model.Candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorsReferenceTest {

    /**
     * Classic StockCharts Wilder RSI(14) reference series.
     */
    @Test
    fun rsiWilder14MatchesStockChartsReferenceValues() {
        val closes = doubleArrayOf(
            44.34, 44.09, 44.15, 43.61, 44.33, 44.83, 45.10, 45.42, 45.84, 46.08,
            45.89, 46.03, 45.61, 46.28, 46.28, 46.00, 46.03, 46.41, 46.22, 45.64,
            46.21, 46.25, 45.71, 46.45, 45.78, 45.35, 44.03, 44.18, 44.22, 44.57,
            43.42, 42.66, 43.13,
        )
        val rsi = Indicators.rsiWilder(closes, period = 14)

        for (i in 0 until 14) {
            assertTrue("Expected NaN at warmup index $i", rsi[i].isNaN())
        }

        // Verified against exact full-precision Wilder RSI(14) formula
        assertEquals(70.464135, rsi[14], 1e-6)
        assertEquals(66.249619, rsi[15], 1e-6)
        assertEquals(66.480942, rsi[16], 1e-6)
        assertEquals(69.346853, rsi[17], 1e-6)
        assertEquals(66.294713, rsi[18], 1e-6)
        assertEquals(57.915021, rsi[19], 1e-6)
        assertEquals(62.880718, rsi[20], 1e-6)
        assertEquals(37.788772, rsi[32], 1e-6)
    }

    @Test
    fun macd12269MatchesExactRecursiveReferenceCalculation() {
        val closes = DoubleArray(60) { i -> 100.0 + i * 0.8 + kotlin.math.sin(i * 0.35) * 4.0 }
        val macd = Indicators.macd(closes, fastPeriod = 12, slowPeriod = 26, signalPeriod = 9)

        // Warmup bounds: MACD line starts at index 25, Signal & Histogram start at index 33.
        for (i in 0 until 25) assertTrue(macd.macdLine[i].isNaN())
        for (i in 0 until 33) {
            assertTrue(macd.signalLine[i].isNaN())
            assertTrue(macd.histogram[i].isNaN())
        }

        // Independently compute EMA12, EMA26, Signal9 from scratch to cross-verify.
        var ema12 = closes.slice(0..11).average()
        val k12 = 2.0 / 13.0
        for (i in 12..25) ema12 = (closes[i] - ema12) * k12 + ema12
        var ema26 = closes.slice(0..25).average()
        val k26 = 2.0 / 27.0

        val refMacd = DoubleArray(60) { Double.NaN }
        refMacd[25] = ema12 - ema26
        for (i in 26 until 60) {
            ema12 = (closes[i] - ema12) * k12 + ema12
            ema26 = (closes[i] - ema26) * k26 + ema26
            refMacd[i] = ema12 - ema26
        }

        var sig = refMacd.slice(25..33).average()
        val k9 = 2.0 / 10.0
        assertEquals(refMacd[33], macd.macdLine[33], 1e-9)
        assertEquals(sig, macd.signalLine[33], 1e-9)
        assertEquals(refMacd[33] - sig, macd.histogram[33], 1e-9)

        for (i in 34 until 60) {
            sig = (refMacd[i] - sig) * k9 + sig
            assertEquals(refMacd[i], macd.macdLine[i], 1e-9)
            assertEquals(sig, macd.signalLine[i], 1e-9)
            assertEquals(refMacd[i] - sig, macd.histogram[i], 1e-9)
        }
    }

    @Test
    fun atrWilder14MatchesExactTrueRangeSmoothing() {
        val candles = List(20) { i ->
            val base = 100.0 + i * 2.0
            Candle(
                openTimeMs = i * 3_600_000L,
                open = base,
                high = base + 3.0,
                low = base - 1.0,
                close = base + 1.5,
                volume = 1000.0,
                closeTimeMs = (i + 1) * 3_600_000L - 1,
                isClosed = true,
            )
        }
        val atr = Indicators.atrWilder(candles, period = 14)
        for (i in 0 until 13) assertTrue(atr[i].isNaN())
        // Every bar has high - low = 4.0 and |high - prevClose| = 3.5, so TR == 4.0 everywhere.
        assertEquals(4.0, atr[13], 1e-9)
        assertEquals(4.0, atr[19], 1e-9)
    }
}
