package com.cryptodivpro.app.alerts

import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.IndicatorType
import com.cryptodivpro.quant.model.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Test

class DivergenceAlertWorkerTest {

    private fun signalAt(
        indicator: IndicatorType,
        type: DivergenceType,
        pivotTimeMs: Long,
        confirmTimeMs: Long,
    ) = DivergenceSignal(
        symbol = "BTCUSDT",
        timeframe = Timeframe.H1,
        indicator = indicator,
        type = type,
        firstPivotIndex = 100,
        secondPivotIndex = 120,
        confirmIndex = 125,
        firstPivotTimeMs = pivotTimeMs - 20 * Timeframe.H1.intervalMs,
        secondPivotTimeMs = pivotTimeMs,
        confirmTimeMs = confirmTimeMs,
        firstPivotPrice = 50_000.0,
        secondPivotPrice = 49_000.0,
        firstPivotOscillator = 28.0,
        secondPivotOscillator = 34.0,
    )

    @Test
    fun filterRecentSignalsDropsStaleSignalsAndDeduplicatesByCanonicalKey() {
        val nowMs = 1_700_100_000_000L
        val hourMs = Timeframe.H1.intervalMs
        val pivotTime = nowMs - 6 * hourMs

        val stale = signalAt(
            indicator = IndicatorType.RSI,
            type = DivergenceType.REGULAR_BULL,
            pivotTimeMs = nowMs - 20 * hourMs,
            confirmTimeMs = nowMs - 10 * hourMs,
        )
        val freshRsi = signalAt(
            indicator = IndicatorType.RSI,
            type = DivergenceType.REGULAR_BULL,
            pivotTimeMs = pivotTime,
            confirmTimeMs = nowMs - hourMs,
        )
        // Same (symbol, timeframe, type, pivotTime) on MACD -> deduplicated to ONE notification!
        val freshMacdSamePivot = signalAt(
            indicator = IndicatorType.MACD,
            type = DivergenceType.REGULAR_BULL,
            pivotTimeMs = pivotTime,
            confirmTimeMs = nowMs - hourMs,
        )

        val result = DivergenceAlertWorker.filterRecentSignals(
            signals = listOf(stale, freshRsi, freshMacdSamePivot),
            timeframe = Timeframe.H1,
            nowMs = nowMs,
            maxAgeBars = 3,
        )

        assertEquals(1, result.size)
        assertEquals(freshRsi.deduplicationKey, result.first().deduplicationKey)
    }
}
