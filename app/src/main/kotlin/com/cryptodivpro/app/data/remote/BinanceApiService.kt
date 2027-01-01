package com.cryptodivpro.app.data.remote

import kotlinx.serialization.json.JsonArray
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Public Binance Spot market data REST API (`https://data-api.binance.vision`).
 * No API keys or private trading endpoints are used.
 */
interface BinanceApiService {

    @GET("api/v3/exchangeInfo")
    suspend fun getExchangeInfo(): ExchangeInfoResponse

    @GET("api/v3/ticker/24hr")
    suspend fun getAllTickers24h(): List<Ticker24hDto>

    @GET("api/v3/klines")
    suspend fun getKlines(
        @Query("symbol") symbol: String,
        @Query("interval") interval: String,
        @Query("limit") limit: Int = 500,
        @Query("startTime") startTimeMs: Long? = null,
        @Query("endTime") endTimeMs: Long? = null,
    ): List<JsonArray>

    companion object {
        const val BASE_URL = "https://data-api.binance.vision/"
    }
}
