package com.cryptodivpro.quant.indicator

import com.cryptodivpro.quant.model.Candle
import kotlin.math.abs
import kotlin.math.max

/**
 * MACD series aligned 1-to-1 with input candles. Undefined warmup entries are `Double.NaN`.
 */
data class MacdSeries(
    val macdLine: DoubleArray,
    val signalLine: DoubleArray,
    val histogram: DoubleArray,
)

/**
 * Pure Kotlin technical indicator implementations shared identically by Scanner, Chart, Replay,
 * Alerts, and Backtest.
 *
 * All arrays are indexed 1-to-1 with the input series; warmup indices contain `Double.NaN`.
 */
object Indicators {

    /**
     * Computes Wilder's RSI (RMA smoothing).
     *
     * - Indices `0 until period` are `Double.NaN`.
     * - Index `period` uses the simple average of the first [period] gains and losses.
     * - Subsequent indices use Wilder's recursive smoothing:
     *   `avg = (prevAvg * (period - 1) + current) / period`.
     */
    fun rsiWilder(closes: DoubleArray, period: Int = 14): DoubleArray {
        require(period >= 1) { "RSI period must be >= 1" }
        val n = closes.size
        val result = DoubleArray(n) { Double.NaN }
        if (n <= period) return result

        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val delta = closes[i] - closes[i - 1]
            if (delta > 0.0) gainSum += delta else lossSum += -delta
        }

        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = computeRsiValue(avgGain, avgLoss)

        for (i in (period + 1) until n) {
            val delta = closes[i] - closes[i - 1]
            val gain = if (delta > 0.0) delta else 0.0
            val loss = if (delta < 0.0) -delta else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            result[i] = computeRsiValue(avgGain, avgLoss)
        }
        return result
    }

    private fun computeRsiValue(avgGain: Double, avgLoss: Double): Double = when {
        avgLoss == 0.0 && avgGain == 0.0 -> 50.0
        avgLoss == 0.0 -> 100.0
        avgGain == 0.0 -> 0.0
        else -> {
            val rs = avgGain / avgLoss
            100.0 - (100.0 / (1.0 + rs))
        }
    }

    /**
     * Computes standard Exponential Moving Average (EMA) seeded with the SMA of the first [period]
     * finite values.
     */
    fun ema(values: DoubleArray, period: Int): DoubleArray {
        require(period >= 1) { "EMA period must be >= 1" }
        val n = values.size
        val result = DoubleArray(n) { Double.NaN }
        if (n < period) return result

        // Find the first contiguous run of `period` finite values to seed SMA.
        var startIdx = -1
        var count = 0
        for (i in 0 until n) {
            if (values[i].isFinite()) {
                if (count == 0) startIdx = i
                count++
                if (count == period) break
            } else {
                startIdx = -1
                count = 0
            }
        }
        if (count < period || startIdx < 0) return result

        val seedIndex = startIdx + period - 1
        var sum = 0.0
        for (i in startIdx..seedIndex) {
            sum += values[i]
        }
        var prevEma = sum / period
        result[seedIndex] = prevEma

        val k = 2.0 / (period + 1.0)
        for (i in (seedIndex + 1) until n) {
            val v = values[i]
            if (!v.isFinite()) {
                result[i] = Double.NaN
            } else {
                prevEma = (v - prevEma) * k + prevEma
                result[i] = prevEma
            }
        }
        return result
    }

    /**
     * Computes MACD (default 12 / 26 / 9):
     * - `macdLine = EMA(fast) - EMA(slow)`
     * - `signalLine = EMA(macdLine, signal)`
     * - `histogram = macdLine - signalLine`
     */
    fun macd(
        closes: DoubleArray,
        fastPeriod: Int = 12,
        slowPeriod: Int = 26,
        signalPeriod: Int = 9,
    ): MacdSeries {
        require(fastPeriod >= 1 && slowPeriod > fastPeriod && signalPeriod >= 1) {
            "Invalid MACD parameters: fast=$fastPeriod, slow=$slowPeriod, signal=$signalPeriod"
        }
        val n = closes.size
        val fastEma = ema(closes, fastPeriod)
        val slowEma = ema(closes, slowPeriod)

        val macdLine = DoubleArray(n) { i ->
            val f = fastEma[i]
            val s = slowEma[i]
            if (f.isFinite() && s.isFinite()) f - s else Double.NaN
        }

        val signalLine = ema(macdLine, signalPeriod)
        val histogram = DoubleArray(n) { i ->
            val m = macdLine[i]
            val sig = signalLine[i]
            if (m.isFinite() && sig.isFinite()) m - sig else Double.NaN
        }
        return MacdSeries(
            macdLine = macdLine,
            signalLine = signalLine,
            histogram = histogram,
        )
    }

    /**
     * Computes Wilder's Average True Range (ATR) over [candles].
     */
    fun atrWilder(candles: List<Candle>, period: Int = 14): DoubleArray {
        require(period >= 1) { "ATR period must be >= 1" }
        val n = candles.size
        val result = DoubleArray(n) { Double.NaN }
        if (n < period) return result

        val tr = DoubleArray(n)
        for (i in 0 until n) {
            val c = candles[i]
            tr[i] = if (i == 0) {
                c.high - c.low
            } else {
                val prevClose = candles[i - 1].close
                max(
                    c.high - c.low,
                    max(abs(c.high - prevClose), abs(c.low - prevClose)),
                )
            }
        }

        var sum = 0.0
        for (i in 0 until period) {
            sum += tr[i]
        }
        var atr = sum / period
        result[period - 1] = atr

        for (i in period until n) {
            atr = (atr * (period - 1) + tr[i]) / period
            result[i] = atr
        }
        return result
    }
}
