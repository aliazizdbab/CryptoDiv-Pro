package com.cryptodivpro.app.data.remote

import com.cryptodivpro.quant.model.Candle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
data class ExchangeInfoResponse(
    val symbols: List<ExchangeSymbolDto> = emptyList(),
)

@Serializable
data class ExchangeSymbolDto(
    val symbol: String,
    val status: String,
    val baseAsset: String,
    val quoteAsset: String,
)

@Serializable
data class Ticker24hDto(
    val symbol: String,
    val lastPrice: String,
    val priceChangePercent: String,
    val quoteVolume: String,
)

/**
 * WebSocket `!miniTicker@arr` item from `wss://data-stream.binance.vision`.
 */
@Serializable
data class MiniTickerWsDto(
    @SerialName("s") val symbol: String,
    @SerialName("c") val closePrice: String,
    @SerialName("o") val openPrice: String,
    @SerialName("q") val quoteVolume: String,
)

/**
 * WebSocket `<symbol>@kline_<interval>` envelope.
 */
@Serializable
data class KlineWsEnvelope(
    @SerialName("s") val symbol: String = "",
    @SerialName("k") val kline: KlineWsData? = null,
)

@Serializable
data class KlineWsData(
    @SerialName("t") val openTimeMs: Long,
    @SerialName("T") val closeTimeMs: Long,
    @SerialName("i") val interval: String,
    @SerialName("o") val open: String,
    @SerialName("h") val high: String,
    @SerialName("l") val low: String,
    @SerialName("c") val close: String,
    @SerialName("v") val volume: String,
    @SerialName("x") val isClosed: Boolean,
) {
    fun toCandle(): Candle? {
        val o = open.toDoubleOrNull() ?: return null
        val h = high.toDoubleOrNull() ?: return null
        val l = low.toDoubleOrNull() ?: return null
        val c = close.toDoubleOrNull() ?: return null
        val v = volume.toDoubleOrNull() ?: return null
        return Candle(
            openTimeMs = openTimeMs,
            open = o,
            high = h,
            low = l,
            close = c,
            volume = v,
            closeTimeMs = closeTimeMs,
            isClosed = isClosed,
        )
    }
}

object BinanceKlineParser {
    /**
     * Parses a Binance `/api/v3/klines` JSON array row into a [Candle].
     * Format: [openTime, open, high, low, close, volume, closeTime, ...]
     */
    fun parseRow(row: JsonArray, nowMs: Long = System.currentTimeMillis()): Candle? {
        if (row.size < 7) return null
        val openTime = row[0].jsonPrimitive.longOrNull ?: return null
        val open = row[1].jsonPrimitive.doubleOrNull ?: return null
        val high = row[2].jsonPrimitive.doubleOrNull ?: return null
        val low = row[3].jsonPrimitive.doubleOrNull ?: return null
        val close = row[4].jsonPrimitive.doubleOrNull ?: return null
        val volume = row[5].jsonPrimitive.doubleOrNull ?: return null
        val closeTime = row[6].jsonPrimitive.longOrNull ?: return null
        return Candle(
            openTimeMs = openTime,
            open = open,
            high = high,
            low = low,
            close = close,
            volume = volume,
            closeTimeMs = closeTime,
            isClosed = closeTime < nowMs,
        )
    }
}
