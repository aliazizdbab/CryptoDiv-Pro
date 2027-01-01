package com.cryptodivpro.quant.model

import kotlinx.serialization.Serializable

/**
 * Supported market timeframes for divergence scanning, charting, alerts, and backtesting.
 */
@Serializable
enum class Timeframe(
    val apiValue: String,
    val intervalMs: Long,
) {
    M15("15m", 15L * 60L * 1000L),
    H1("1h", 60L * 60L * 1000L),
    H4("4h", 4L * 60L * 60L * 1000L),
    D1("1d", 24L * 60L * 60L * 1000L),
    ;

    companion object {
        fun fromApiValue(value: String): Timeframe? = entries.firstOrNull { it.apiValue == value }
    }
}

/**
 * Immutable OHLCV candlestick bar.
 *
 * [openTimeMs] and [closeTimeMs] are UTC epoch milliseconds.
 * [isClosed] indicates whether the bar has finalized (required for non-repainting signals).
 */
@Serializable
data class Candle(
    val openTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val closeTimeMs: Long,
    val isClosed: Boolean = true,
)

@Serializable
enum class IndicatorType {
    RSI,
    MACD,
}

@Serializable
enum class DivergenceType {
    REGULAR_BULL,
    HIDDEN_BULL,
    REGULAR_BEAR,
    HIDDEN_BEAR,
}

/**
 * Non-repainting divergence signal confirmed at [confirmTimeMs] (when the right pivot bars close).
 *
 * A signal never exists before [confirmIndex] = [secondPivotIndex] + [confirmationDelayBars].
 */
@Serializable
data class DivergenceSignal(
    val symbol: String,
    val timeframe: Timeframe,
    val indicator: IndicatorType,
    val type: DivergenceType,
    val firstPivotIndex: Int,
    val secondPivotIndex: Int,
    val confirmIndex: Int,
    val firstPivotTimeMs: Long,
    val secondPivotTimeMs: Long,
    val confirmTimeMs: Long,
    val firstPivotPrice: Double,
    val secondPivotPrice: Double,
    val firstPivotOscillator: Double,
    val secondPivotOscillator: Double,
    val confirmationDelayBars: Int = confirmIndex - secondPivotIndex,
) {
    /**
     * Canonical deduplication key: (symbol, timeframe, type, pivot time).
     */
    val deduplicationKey: String
        get() = "${symbol}_${timeframe.apiValue}_${type.name}_$secondPivotTimeMs"

    /**
     * Indicator-scoped key so RSI and MACD signals on the same pivot can be distinguished in UI filters.
     */
    val indicatorKey: String
        get() = "${symbol}_${timeframe.apiValue}_${indicator.name}_${type.name}_$secondPivotTimeMs"
}
