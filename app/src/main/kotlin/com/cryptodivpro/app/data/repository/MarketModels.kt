package com.cryptodivpro.app.data.repository

import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.DivergenceSignal

enum class DataFreshness {
    LOADING,
    LIVE,
    STALE,
    OFFLINE,
    ERROR,
}

data class MarketPair(
    val symbol: String,
    val baseAsset: String,
    val quoteAsset: String = "USDT",
    val lastPrice: Double,
    val priceChangePercent24h: Double,
    val quoteVolume24h: Double,
    val lastUpdatedMs: Long,
    val latestSignal: DivergenceSignal? = null,
)

data class MarketSnapshot(
    val pairs: List<MarketPair> = emptyList(),
    val freshness: DataFreshness = DataFreshness.LOADING,
    val lastUpdatedMs: Long = 0L,
    val errorMessage: String? = null,
)

data class CandleLoadResult(
    val candles: List<Candle>,
    val freshness: DataFreshness,
    val errorMessage: String? = null,
)
