package com.cryptodivpro.quant.divergence

import com.cryptodivpro.quant.indicator.Indicators
import com.cryptodivpro.quant.indicator.MacdSeries
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.IndicatorType
import com.cryptodivpro.quant.model.Timeframe
import kotlinx.serialization.Serializable

@Serializable
data class DivergenceConfig(
    val rsiPeriod: Int = 14,
    val macdFast: Int = 12,
    val macdSlow: Int = 26,
    val macdSignal: Int = 9,
    val pivotLeft: Int = 5,
    val pivotRight: Int = 5,
    val minPivotDistance: Int = 5,
    val maxPivotDistance: Int = 60,
    val minWarmupCandles: Int = 500,
    val enableRsi: Boolean = true,
    val enableMacd: Boolean = true,
) {
    init {
        require(rsiPeriod >= 2) { "rsiPeriod must be >= 2" }
        require(macdFast >= 1 && macdSlow > macdFast && macdSignal >= 1) { "Invalid MACD periods" }
        require(pivotLeft >= 1 && pivotRight >= 1) { "Pivot bars must be >= 1" }
        require(minPivotDistance >= 1 && maxPivotDistance >= minPivotDistance) {
            "Invalid pivot distance range: $minPivotDistance..$maxPivotDistance"
        }
        require(minWarmupCandles >= 0) { "minWarmupCandles must be >= 0" }
    }
}

data class DivergenceAnalysisResult(
    val closedCandles: List<Candle>,
    val rsi: DoubleArray,
    val macd: MacdSeries,
    val atr: DoubleArray,
    val signals: List<DivergenceSignal>,
    val isWarmedUp: Boolean,
)

/**
 * Single source of truth for non-repainting RSI and MACD divergence detection.
 *
 * Non-repainting guarantees:
 * 1. Only candles with `isClosed == true` are considered.
 * 2. A pivot at bar `p` is confirmed strictly at bar `p + pivotRight`, and never earlier.
 * 3. Every emitted [DivergenceSignal] is stamped at `confirmIndex = secondPivotIndex + pivotRight`
 *    and `confirmTimeMs = closedCandles[confirmIndex].closeTimeMs`.
 * 4. Adding future candles never alters or removes any previously confirmed signal.
 */
object DivergenceEngine {

    fun analyze(
        symbol: String,
        timeframe: Timeframe,
        candles: List<Candle>,
        config: DivergenceConfig = DivergenceConfig(),
    ): DivergenceAnalysisResult {
        val closed = candles.filter { it.isClosed }
        val n = closed.size
        val closes = DoubleArray(n) { closed[it].close }
        val rsi = Indicators.rsiWilder(closes, config.rsiPeriod)
        val macd = Indicators.macd(closes, config.macdFast, config.macdSlow, config.macdSignal)
        val atr = Indicators.atrWilder(closed, period = 14)

        val isWarmedUp = n >= config.minWarmupCandles
        if (n < config.pivotLeft + config.pivotRight + config.minPivotDistance + 1) {
            return DivergenceAnalysisResult(
                closedCandles = closed,
                rsi = rsi,
                macd = macd,
                atr = atr,
                signals = emptyList(),
                isWarmedUp = isWarmedUp,
            )
        }

        val pivotLows = detectPivotLows(closed, config.pivotLeft, config.pivotRight)
        val pivotHighs = detectPivotHighs(closed, config.pivotLeft, config.pivotRight)

        val rawSignals = mutableListOf<DivergenceSignal>()

        if (config.enableRsi) {
            detectBullishDivergences(
                symbol = symbol,
                timeframe = timeframe,
                indicator = IndicatorType.RSI,
                candles = closed,
                oscillator = rsi,
                pivotLows = pivotLows,
                config = config,
                out = rawSignals,
            )
            detectBearishDivergences(
                symbol = symbol,
                timeframe = timeframe,
                indicator = IndicatorType.RSI,
                candles = closed,
                oscillator = rsi,
                pivotHighs = pivotHighs,
                config = config,
                out = rawSignals,
            )
        }

        if (config.enableMacd) {
            detectBullishDivergences(
                symbol = symbol,
                timeframe = timeframe,
                indicator = IndicatorType.MACD,
                candles = closed,
                oscillator = macd.macdLine,
                pivotLows = pivotLows,
                config = config,
                out = rawSignals,
            )
            detectBearishDivergences(
                symbol = symbol,
                timeframe = timeframe,
                indicator = IndicatorType.MACD,
                candles = closed,
                oscillator = macd.macdLine,
                pivotHighs = pivotHighs,
                config = config,
                out = rawSignals,
            )
        }

        // Deduplicate by (symbol, timeframe, indicator, type, secondPivotTimeMs) and sort chronologically
        // by confirmation index.
        val deduplicated = LinkedHashMap<String, DivergenceSignal>()
        for (signal in rawSignals.sortedWith(compareBy<DivergenceSignal> { it.confirmIndex }.thenBy { it.indicator.ordinal })) {
            deduplicated.putIfAbsent(signal.indicatorKey, signal)
        }

        return DivergenceAnalysisResult(
            closedCandles = closed,
            rsi = rsi,
            macd = macd,
            atr = atr,
            signals = deduplicated.values.toList(),
            isWarmedUp = isWarmedUp,
        )
    }

    /**
     * Detects strict pivot lows: `low[p]` is strictly lower than the [left] bars before it and
     * the [right] bars after it. Only pivots whose confirmation bar `p + right` exists in [candles]
     * are returned.
     */
    fun detectPivotLows(candles: List<Candle>, left: Int, right: Int): IntArray {
        val n = candles.size
        val pivots = ArrayList<Int>()
        val lastCandidate = n - 1 - right
        for (p in left..lastCandidate) {
            val pivotLow = candles[p].low
            var isPivot = true
            for (i in (p - left) until p) {
                if (candles[i].low <= pivotLow) {
                    isPivot = false
                    break
                }
            }
            if (!isPivot) continue
            for (i in (p + 1)..(p + right)) {
                if (candles[i].low <= pivotLow) {
                    isPivot = false
                    break
                }
            }
            if (isPivot) pivots.add(p)
        }
        return pivots.toIntArray()
    }

    /**
     * Detects strict pivot highs: `high[p]` is strictly higher than the [left] bars before it and
     * the [right] bars after it. Only pivots whose confirmation bar `p + right` exists in [candles]
     * are returned.
     */
    fun detectPivotHighs(candles: List<Candle>, left: Int, right: Int): IntArray {
        val n = candles.size
        val pivots = ArrayList<Int>()
        val lastCandidate = n - 1 - right
        for (p in left..lastCandidate) {
            val pivotHigh = candles[p].high
            var isPivot = true
            for (i in (p - left) until p) {
                if (candles[i].high >= pivotHigh) {
                    isPivot = false
                    break
                }
            }
            if (!isPivot) continue
            for (i in (p + 1)..(p + right)) {
                if (candles[i].high >= pivotHigh) {
                    isPivot = false
                    break
                }
            }
            if (isPivot) pivots.add(p)
        }
        return pivots.toIntArray()
    }

    private fun detectBullishDivergences(
        symbol: String,
        timeframe: Timeframe,
        indicator: IndicatorType,
        candles: List<Candle>,
        oscillator: DoubleArray,
        pivotLows: IntArray,
        config: DivergenceConfig,
        out: MutableList<DivergenceSignal>,
    ) {
        for (idx in 1 until pivotLows.size) {
            val p1 = pivotLows[idx - 1]
            val p2 = pivotLows[idx]
            val distance = p2 - p1
            if (distance < config.minPivotDistance || distance > config.maxPivotDistance) continue

            val osc1 = oscillator[p1]
            val osc2 = oscillator[p2]
            if (!osc1.isFinite() || !osc2.isFinite()) continue

            val price1 = candles[p1].low
            val price2 = candles[p2].low

            val type = when {
                // Regular Bull: price lower low, oscillator higher low
                price2 < price1 && osc2 > osc1 -> DivergenceType.REGULAR_BULL
                // Hidden Bull: price higher low, oscillator lower low
                price2 > price1 && osc2 < osc1 -> DivergenceType.HIDDEN_BULL
                else -> null
            } ?: continue

            val confirmIndex = p2 + config.pivotRight
            out.add(
                DivergenceSignal(
                    symbol = symbol,
                    timeframe = timeframe,
                    indicator = indicator,
                    type = type,
                    firstPivotIndex = p1,
                    secondPivotIndex = p2,
                    confirmIndex = confirmIndex,
                    firstPivotTimeMs = candles[p1].openTimeMs,
                    secondPivotTimeMs = candles[p2].openTimeMs,
                    confirmTimeMs = candles[confirmIndex].closeTimeMs,
                    firstPivotPrice = price1,
                    secondPivotPrice = price2,
                    firstPivotOscillator = osc1,
                    secondPivotOscillator = osc2,
                    confirmationDelayBars = config.pivotRight,
                ),
            )
        }
    }

    private fun detectBearishDivergences(
        symbol: String,
        timeframe: Timeframe,
        indicator: IndicatorType,
        candles: List<Candle>,
        oscillator: DoubleArray,
        pivotHighs: IntArray,
        config: DivergenceConfig,
        out: MutableList<DivergenceSignal>,
    ) {
        for (idx in 1 until pivotHighs.size) {
            val p1 = pivotHighs[idx - 1]
            val p2 = pivotHighs[idx]
            val distance = p2 - p1
            if (distance < config.minPivotDistance || distance > config.maxPivotDistance) continue

            val osc1 = oscillator[p1]
            val osc2 = oscillator[p2]
            if (!osc1.isFinite() || !osc2.isFinite()) continue

            val price1 = candles[p1].high
            val price2 = candles[p2].high

            val type = when {
                // Regular Bear: price higher high, oscillator lower high
                price2 > price1 && osc2 < osc1 -> DivergenceType.REGULAR_BEAR
                // Hidden Bear: price lower high, oscillator higher high
                price2 < price1 && osc2 > osc1 -> DivergenceType.HIDDEN_BEAR
                else -> null
            } ?: continue

            val confirmIndex = p2 + config.pivotRight
            out.add(
                DivergenceSignal(
                    symbol = symbol,
                    timeframe = timeframe,
                    indicator = indicator,
                    type = type,
                    firstPivotIndex = p1,
                    secondPivotIndex = p2,
                    confirmIndex = confirmIndex,
                    firstPivotTimeMs = candles[p1].openTimeMs,
                    secondPivotTimeMs = candles[p2].openTimeMs,
                    confirmTimeMs = candles[confirmIndex].closeTimeMs,
                    firstPivotPrice = price1,
                    secondPivotPrice = price2,
                    firstPivotOscillator = osc1,
                    secondPivotOscillator = osc2,
                    confirmationDelayBars = config.pivotRight,
                ),
            )
        }
    }
}
