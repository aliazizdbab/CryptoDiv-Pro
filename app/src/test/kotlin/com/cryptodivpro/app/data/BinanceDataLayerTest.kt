package com.cryptodivpro.app.data

import com.cryptodivpro.app.data.remote.BinanceKlineParser
import com.cryptodivpro.app.data.remote.BinanceRateLimitInterceptor
import com.cryptodivpro.app.data.remote.ExchangeSymbolDto
import com.cryptodivpro.app.data.remote.MiniTickerWsDto
import com.cryptodivpro.app.data.remote.Ticker24hDto
import com.cryptodivpro.app.data.repository.MarketRepository
import com.cryptodivpro.app.ui.format.MarketFormatter
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.Timeframe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BinanceDataLayerTest {

    @Test
    fun rateLimitBackoffHonorsRetryAfterAndCapsAt60Seconds() {
        assertEquals(
            5_000L,
            BinanceRateLimitInterceptor.computeBackoffDelayMs(429, retryAfterSeconds = 5L, attempt = 0),
        )
        assertEquals(
            60_000L,
            BinanceRateLimitInterceptor.computeBackoffDelayMs(418, retryAfterSeconds = 120L, attempt = 0),
        )
        assertEquals(
            2_000L,
            BinanceRateLimitInterceptor.computeBackoffDelayMs(429, retryAfterSeconds = null, attempt = 0),
        )
        assertEquals(
            4_000L,
            BinanceRateLimitInterceptor.computeBackoffDelayMs(429, retryAfterSeconds = null, attempt = 1),
        )
        assertEquals(
            10_000L,
            BinanceRateLimitInterceptor.computeBackoffDelayMs(418, retryAfterSeconds = null, attempt = 0),
        )
    }

    @Test
    fun filterTradingUsdtSymbolsExcludesNonTradingAndNonUsdtPairs() {
        val symbols = listOf(
            ExchangeSymbolDto("BTCUSDT", "TRADING", "BTC", "USDT"),
            ExchangeSymbolDto("ETHUSDT", "TRADING", "ETH", "USDT"),
            ExchangeSymbolDto("LUNAUSDT", "BREAK", "LUNA", "USDT"),
            ExchangeSymbolDto("ETHBTC", "TRADING", "ETH", "BTC"),
        )
        val filtered = MarketRepository.filterTradingUsdtSymbols(symbols)
        assertEquals(setOf("BTCUSDT", "ETHUSDT"), filtered.keys)
    }

    @Test
    fun mergeTickersAndApplyMiniTickerUpdatesComputeLivePriceAndPercent() {
        val valid = MarketRepository.filterTradingUsdtSymbols(
            listOf(
                ExchangeSymbolDto("BTCUSDT", "TRADING", "BTC", "USDT"),
                ExchangeSymbolDto("SOLUSDT", "TRADING", "SOL", "USDT"),
            ),
        )
        val tickers = listOf(
            Ticker24hDto("SOLUSDT", "180.00", "2.50", "500000000"),
            Ticker24hDto("BTCUSDT", "95000.00", "1.20", "2500000000"),
        )
        val merged = MarketRepository.mergeTickers(valid, tickers, nowMs = 1_000L)
        assertEquals("BTCUSDT", merged[0].symbol)
        assertEquals("SOLUSDT", merged[1].symbol)

        val updated = MarketRepository.applyMiniTickerUpdates(
            existing = merged,
            updates = listOf(MiniTickerWsDto("BTCUSDT", closePrice = "99000.0", openPrice = "90000.0", quoteVolume = "2600000000")),
            nowMs = 2_000L,
        )
        assertEquals(99_000.0, updated[0].lastPrice, 1e-6)
        assertEquals(10.0, updated[0].priceChangePercent24h, 1e-6)
        assertEquals(2_000L, updated[0].lastUpdatedMs)
    }

    @Test
    fun klineParserAndGapFillMergePreserveOrderAndDedup() {
        val row = Json.decodeFromString<JsonArray>(
            """[1700000000000,"40000.5","40500.0","39800.0","40250.25","123.45",1700003599999]""",
        )
        val parsedClosed = BinanceKlineParser.parseRow(row, nowMs = 1700004000000L)
        assertNotNull(parsedClosed)
        assertTrue(parsedClosed!!.isClosed)
        assertEquals(40250.25, parsedClosed.close, 1e-6)

        val parsedOpen = BinanceKlineParser.parseRow(row, nowMs = 1700001000000L)
        assertFalse(parsedOpen!!.isClosed)

        val c1 = Candle(1000L, 1.0, 2.0, 0.5, 1.5, 10.0, 1999L, true)
        val c2Old = Candle(2000L, 1.5, 2.0, 1.0, 1.6, 12.0, 2999L, false)
        val c2New = Candle(2000L, 1.5, 2.2, 1.0, 2.1, 20.0, 2999L, true)
        val c3 = Candle(3000L, 2.1, 2.5, 2.0, 2.4, 15.0, 3999L, true)

        val merged = MarketRepository.mergeCandles(listOf(c2Old, c1), listOf(c3, c2New))
        assertEquals(listOf(1000L, 2000L, 3000L), merged.map { it.openTimeMs })
        assertTrue(merged[1].isClosed)
        assertEquals(2.1, merged[1].close, 1e-6)

        val gapStart = MarketRepository.computeGapStartTimeMs(merged, Timeframe.H1)
        assertEquals(0L, gapStart)
    }

    @Test
    fun marketFormatterFormatsPricesPercentagesAndVolumes() {
        assertEquals("95,420.50", MarketFormatter.formatPrice(95420.5))
        assertEquals("0.00001234", MarketFormatter.formatPrice(0.00001234))
        assertEquals("+4.25%", MarketFormatter.formatPercent(4.25))
        assertEquals("-1.50%", MarketFormatter.formatPercent(-1.5))
        assertEquals("$1.25B", MarketFormatter.formatVolume(1_250_000_000.0))
        assertEquals("$42.50M", MarketFormatter.formatVolume(42_500_000.0))
    }
}
