package com.cryptodivpro.quant.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuantModelsTest {

    @Test
    fun timeframeApiRoundTripIsExact() {
        assertEquals(Timeframe.M15, Timeframe.fromApiValue("15m"))
        assertEquals(Timeframe.H1, Timeframe.fromApiValue("1h"))
        assertEquals(Timeframe.H4, Timeframe.fromApiValue("4h"))
        assertEquals(Timeframe.D1, Timeframe.fromApiValue("1d"))
        assertNull(Timeframe.fromApiValue("5m"))
    }

    @Test
    fun deduplicationKeysFollowSpec() {
        val signal = DivergenceSignal(
            symbol = "BTCUSDT",
            timeframe = Timeframe.H1,
            indicator = IndicatorType.RSI,
            type = DivergenceType.REGULAR_BULL,
            firstPivotIndex = 100,
            secondPivotIndex = 120,
            confirmIndex = 125,
            firstPivotTimeMs = 1_700_000_000_000L,
            secondPivotTimeMs = 1_700_072_000_000L,
            confirmTimeMs = 1_700_090_000_000L,
            firstPivotPrice = 42_000.0,
            secondPivotPrice = 41_500.0,
            firstPivotOscillator = 28.0,
            secondPivotOscillator = 33.5,
        )
        assertEquals(
            "BTCUSDT_1h_REGULAR_BULL_1700072000000",
            signal.deduplicationKey,
        )
        assertEquals(
            "BTCUSDT_1h_RSI_REGULAR_BULL_1700072000000",
            signal.indicatorKey,
        )
        assertEquals(5, signal.confirmationDelayBars)
    }
}
