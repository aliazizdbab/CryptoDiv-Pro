package com.cryptodivpro.app.data.repository

import com.cryptodivpro.app.data.local.CachedCandleEntity
import com.cryptodivpro.app.data.local.CandleDao
import com.cryptodivpro.app.data.remote.BinanceApiService
import com.cryptodivpro.app.data.remote.BinanceKlineParser
import com.cryptodivpro.app.data.remote.BinanceWebSocketManager
import com.cryptodivpro.app.data.remote.ExchangeSymbolDto
import com.cryptodivpro.app.data.remote.KlineStreamEvent
import com.cryptodivpro.app.data.remote.MiniTickerWsDto
import com.cryptodivpro.app.data.remote.Ticker24hDto
import com.cryptodivpro.app.data.remote.WsConnectionState
import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.divergence.DivergenceEngine
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.Timeframe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MarketRepository @Inject constructor(
    private val api: BinanceApiService,
    private val webSocketManager: BinanceWebSocketManager,
    private val candleDao: CandleDao,
) {
    private val _marketSnapshot = MutableStateFlow(MarketSnapshot())
    val marketSnapshot: StateFlow<MarketSnapshot> = _marketSnapshot.asStateFlow()

    private val _latestSignals = MutableStateFlow<Map<Pair<String, Timeframe>, DivergenceSignal>>(emptyMap())
    val latestSignals: StateFlow<Map<Pair<String, Timeframe>, DivergenceSignal>> = _latestSignals.asStateFlow()

    val wsConnectionState: StateFlow<WsConnectionState> = webSocketManager.tickerConnectionState

    private var tradingUsdtSymbols: Map<String, ExchangeSymbolDto> = emptyMap()

    /**
     * Scans [symbols] on [timeframe] using the shared `:core:quant` [DivergenceEngine] (500-candle warmup)
     * and stores the most recent confirmed non-repainting signal per (symbol, timeframe).
     */
    suspend fun scanDivergences(
        symbols: List<String>,
        timeframe: Timeframe,
        config: DivergenceConfig = DivergenceConfig(),
    ) = withContext(Dispatchers.IO) {
        for (symbol in symbols.distinct()) {
            val loaded = loadCandlesWithGapFill(symbol, timeframe, minWarmupCandles = config.minWarmupCandles)
            if (loaded.candles.isEmpty()) continue
            val analysis = DivergenceEngine.analyze(symbol, timeframe, loaded.candles, config)
            val latest = analysis.signals.lastOrNull()
            _latestSignals.update { map ->
                val next = map.toMutableMap()
                if (latest != null) {
                    next[symbol to timeframe] = latest
                } else {
                    next.remove(symbol to timeframe)
                }
                next
            }
        }
    }

    /**
     * Fetches active TRADING USDT pairs via `exchangeInfo` + `ticker/24hr` from Binance public REST.
     */
    suspend fun refreshMarketList() = withContext(Dispatchers.IO) {
        val current = _marketSnapshot.value
        if (current.pairs.isEmpty()) {
            _marketSnapshot.value = current.copy(freshness = DataFreshness.LOADING, errorMessage = null)
        }
        try {
            val exchangeInfo = api.getExchangeInfo()
            val validSymbols = filterTradingUsdtSymbols(exchangeInfo.symbols)
            tradingUsdtSymbols = validSymbols

            val tickers = api.getAllTickers24h()
            val nowMs = System.currentTimeMillis()
            val pairs = mergeTickers(validSymbols, tickers, nowMs)

            _marketSnapshot.value = MarketSnapshot(
                pairs = pairs,
                freshness = DataFreshness.LIVE,
                lastUpdatedMs = nowMs,
                errorMessage = null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            val fallbackFreshness = if (current.pairs.isNotEmpty()) DataFreshness.STALE else DataFreshness.OFFLINE
            _marketSnapshot.value = current.copy(
                freshness = fallbackFreshness,
                errorMessage = e.localizedMessage ?: "Network unavailable.",
            )
        } catch (e: Exception) {
            val fallbackFreshness = if (current.pairs.isNotEmpty()) DataFreshness.STALE else DataFreshness.ERROR
            _marketSnapshot.value = current.copy(
                freshness = fallbackFreshness,
                errorMessage = e.localizedMessage ?: "Failed to load Binance market data.",
            )
        }
    }

    /**
     * Collects live `!miniTicker@arr` WebSocket updates and merges them into [marketSnapshot].
     */
    suspend fun collectLiveMarketUpdates() {
        webSocketManager.observeAllMiniTickers().collect { updates ->
            val current = _marketSnapshot.value
            if (current.pairs.isEmpty()) return@collect
            val nowMs = System.currentTimeMillis()
            val updated = applyMiniTickerUpdates(current.pairs, updates, nowMs)
            _marketSnapshot.value = current.copy(
                pairs = updated,
                freshness = DataFreshness.LIVE,
                lastUpdatedMs = nowMs,
                errorMessage = null,
            )
        }
    }

    /**
     * Loads candles for [symbol] and [timeframe] from Room cache, then fetches any missing
     * gap candles from Binance REST and persists them. Guarantees at least [minWarmupCandles]
     * when available on Binance.
     */
    suspend fun loadCandlesWithGapFill(
        symbol: String,
        timeframe: Timeframe,
        minWarmupCandles: Int = 500,
    ): CandleLoadResult = withContext(Dispatchers.IO) {
        val cached = candleDao.getCandles(symbol, timeframe.apiValue).map { it.toDomain() }
        val nowMs = System.currentTimeMillis()

        try {
            val fetched = if (cached.size < minWarmupCandles) {
                val limit = minWarmupCandles.coerceIn(500, 1000)
                api.getKlines(symbol = symbol, interval = timeframe.apiValue, limit = limit)
                    .mapNotNull { BinanceKlineParser.parseRow(it, nowMs) }
            } else {
                val gapStartMs = computeGapStartTimeMs(cached, timeframe)
                api.getKlines(
                    symbol = symbol,
                    interval = timeframe.apiValue,
                    limit = 1000,
                    startTimeMs = gapStartMs,
                ).mapNotNull { BinanceKlineParser.parseRow(it, nowMs) }
            }

            if (fetched.isNotEmpty()) {
                candleDao.upsertAll(fetched.map { it.toEntity(symbol, timeframe) })
            }

            val merged = mergeCandles(cached, fetched)
            CandleLoadResult(
                candles = merged,
                freshness = DataFreshness.LIVE,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cached.isNotEmpty()) {
                CandleLoadResult(
                    candles = cached,
                    freshness = if (e is IOException) DataFreshness.OFFLINE else DataFreshness.STALE,
                    errorMessage = e.localizedMessage,
                )
            } else {
                CandleLoadResult(
                    candles = emptyList(),
                    freshness = if (e is IOException) DataFreshness.OFFLINE else DataFreshness.ERROR,
                    errorMessage = e.localizedMessage ?: "Failed to load candles.",
                )
            }
        }
    }

    /**
     * Loads paginated historical candles covering `[startTimeMs - warmupBars * interval, endTimeMs]`
     * so BacktestEngine always warms up indicators before the evaluation window begins.
     */
    suspend fun loadHistoricalRangeForBacktest(
        symbol: String,
        timeframe: Timeframe,
        startTimeMs: Long,
        endTimeMs: Long,
        warmupBars: Int = 500,
    ): CandleLoadResult = withContext(Dispatchers.IO) {
        val fetchStart = (startTimeMs - warmupBars.toLong() * timeframe.intervalMs).coerceAtLeast(0L)
        val nowMs = System.currentTimeMillis()
        val collected = LinkedHashMap<Long, Candle>()

        try {
            var cursor = fetchStart
            var pages = 0
            while (cursor < endTimeMs && pages < 12) {
                val rows = api.getKlines(
                    symbol = symbol.uppercase(),
                    interval = timeframe.apiValue,
                    limit = 1000,
                    startTimeMs = cursor,
                    endTimeMs = endTimeMs,
                )
                if (rows.isEmpty()) break
                val parsed = rows.mapNotNull { BinanceKlineParser.parseRow(it, nowMs) }
                if (parsed.isEmpty()) break
                for (c in parsed) {
                    collected[c.openTimeMs] = c
                }
                val lastOpen = parsed.last().openTimeMs
                if (lastOpen <= cursor || parsed.size < 1000) break
                cursor = lastOpen + timeframe.intervalMs
                pages++
            }
            val sorted = collected.values.sortedBy { it.openTimeMs }
            CandleLoadResult(candles = sorted, freshness = DataFreshness.LIVE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cached = candleDao.getCandles(symbol.uppercase(), timeframe.apiValue).map { it.toDomain() }
            CandleLoadResult(
                candles = cached,
                freshness = if (e is IOException) DataFreshness.OFFLINE else DataFreshness.ERROR,
                errorMessage = e.localizedMessage ?: "Failed to fetch historical candles.",
            )
        }
    }

    /**
     * Streams live kline updates for [symbol]/[timeframe], persisting closed candles to Room and
     * triggering a REST gap-fill automatically whenever the WebSocket reconnects.
     */
    fun observeLiveCandles(symbol: String, timeframe: Timeframe): Flow<KlineStreamEvent> =
        webSocketManager.observeKlineStream(symbol, timeframe).onEach { event ->
            when (event) {
                is KlineStreamEvent.CandleUpdate -> {
                    if (event.candle.isClosed) {
                        candleDao.upsertAll(listOf(event.candle.toEntity(symbol, timeframe)))
                    }
                }

                KlineStreamEvent.Reconnected -> {
                    loadCandlesWithGapFill(symbol, timeframe)
                }
            }
        }

    companion object {
        fun filterTradingUsdtSymbols(symbols: List<ExchangeSymbolDto>): Map<String, ExchangeSymbolDto> =
            symbols
                .filter { it.status == "TRADING" && it.quoteAsset == "USDT" }
                .associateBy { it.symbol }

        fun mergeTickers(
            validSymbols: Map<String, ExchangeSymbolDto>,
            tickers: List<Ticker24hDto>,
            nowMs: Long,
        ): List<MarketPair> = tickers
            .mapNotNull { ticker ->
                val info = validSymbols[ticker.symbol] ?: return@mapNotNull null
                val price = ticker.lastPrice.toDoubleOrNull() ?: return@mapNotNull null
                val changePct = ticker.priceChangePercent.toDoubleOrNull() ?: 0.0
                val quoteVol = ticker.quoteVolume.toDoubleOrNull() ?: 0.0
                MarketPair(
                    symbol = info.symbol,
                    baseAsset = info.baseAsset,
                    quoteAsset = info.quoteAsset,
                    lastPrice = price,
                    priceChangePercent24h = changePct,
                    quoteVolume24h = quoteVol,
                    lastUpdatedMs = nowMs,
                )
            }
            .sortedByDescending { it.quoteVolume24h }

        fun applyMiniTickerUpdates(
            existing: List<MarketPair>,
            updates: List<MiniTickerWsDto>,
            nowMs: Long,
        ): List<MarketPair> {
            if (updates.isEmpty()) return existing
            val bySymbol = updates.associateBy { it.symbol }
            return existing.map { pair ->
                val ws = bySymbol[pair.symbol] ?: return@map pair
                val close = ws.closePrice.toDoubleOrNull() ?: pair.lastPrice
                val open = ws.openPrice.toDoubleOrNull()
                val pct = if (open != null && open > 0.0) {
                    ((close - open) / open) * 100.0
                } else {
                    pair.priceChangePercent24h
                }
                val vol = ws.quoteVolume.toDoubleOrNull() ?: pair.quoteVolume24h
                pair.copy(
                    lastPrice = close,
                    priceChangePercent24h = pct,
                    quoteVolume24h = vol,
                    lastUpdatedMs = nowMs,
                )
            }
        }

        fun computeGapStartTimeMs(cached: List<Candle>, timeframe: Timeframe): Long? {
            val last = cached.maxByOrNull { it.openTimeMs } ?: return null
            // Re-fetch from the last cached bar open time to refresh it if it closed since last sync.
            return (last.openTimeMs - timeframe.intervalMs).coerceAtLeast(0L)
        }

        fun mergeCandles(existing: List<Candle>, incoming: List<Candle>): List<Candle> {
            val map = LinkedHashMap<Long, Candle>(existing.size + incoming.size)
            for (c in existing) map[c.openTimeMs] = c
            for (c in incoming) map[c.openTimeMs] = c
            return map.values.sortedBy { it.openTimeMs }
        }
    }
}

private fun CachedCandleEntity.toDomain(): Candle = Candle(
    openTimeMs = openTimeMs,
    open = open,
    high = high,
    low = low,
    close = close,
    volume = volume,
    closeTimeMs = closeTimeMs,
    isClosed = isClosed,
)

private fun Candle.toEntity(symbol: String, timeframe: Timeframe): CachedCandleEntity =
    CachedCandleEntity(
        symbol = symbol,
        timeframe = timeframe.apiValue,
        openTimeMs = openTimeMs,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume,
        closeTimeMs = closeTimeMs,
        isClosed = isClosed,
    )
