package com.cryptodivpro.app.ui.chart

import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class ChartPayloadBuilderTest {

    @Test
    fun macdHistogramUsesFourDistinctColorsForSlopeAndSign() {
        assertEquals("#26A69A", ChartPayloadBuilder.selectMacdHistogramColor(0.5, 0.2))
        assertEquals("#B2DFDB", ChartPayloadBuilder.selectMacdHistogramColor(0.3, 0.5))
        assertEquals("#EF5350", ChartPayloadBuilder.selectMacdHistogramColor(-0.5, -0.2))
        assertEquals("#FFCDD2", ChartPayloadBuilder.selectMacdHistogramColor(-0.2, -0.5))
    }

    @Test
    fun replaySliceNeverLeaksFutureCandlesIndicatorsOrSignals() {
        val startMs = 1_700_000_000_000L
        val candles = List(140) { i ->
            val close = 100.0 + sin(i * 0.25) * 10.0 + i * 0.05
            val openTime = startMs + i * Timeframe.H1.intervalMs
            Candle(
                openTimeMs = openTime,
                open = close - 0.1,
                high = close + 0.5,
                low = close - 0.5,
                close = close,
                volume = 500.0,
                closeTimeMs = openTime + Timeframe.H1.intervalMs - 1L,
                isClosed = true,
            )
        }

        val replayCount = 90
        val replaySlice = candles.take(replayCount)
        val maxAllowedTimeSec = replaySlice.last().openTimeMs / 1000L

        val built = ChartPayloadBuilder.build(
            symbol = "BTCUSDT",
            timeframe = Timeframe.H1,
            visibleCandles = replaySlice,
            config = DivergenceConfig(minWarmupCandles = 50),
            fitContent = false,
        )

        assertEquals(replayCount, built.payload.candles.size)
        assertTrue(built.payload.candles.all { it.time <= maxAllowedTimeSec })
        assertTrue(built.payload.rsi.all { it.time <= maxAllowedTimeSec })
        assertTrue(built.payload.macdLine.all { it.time <= maxAllowedTimeSec })
        assertTrue(built.payload.macdHistogram.all { it.time <= maxAllowedTimeSec })
        assertTrue(built.payload.priceDivergences.all { it.confirmTime <= maxAllowedTimeSec })

        for (box in built.payload.positionBoxes) {
            if (box.isLong) {
                assertTrue(box.tp > box.entry && box.entry > box.sl)
            } else {
                assertTrue(box.tp < box.entry && box.entry < box.sl)
            }
            assertEquals("1:2.0", box.rrLabel)
        }
    }
}
