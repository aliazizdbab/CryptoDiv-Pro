package com.cryptodivpro.app.data.remote

import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.Timeframe
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

enum class WsConnectionState {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
}

sealed interface KlineStreamEvent {
    data class CandleUpdate(val symbol: String, val timeframe: Timeframe, val candle: Candle) : KlineStreamEvent
    data object Reconnected : KlineStreamEvent
}

/**
 * Manages Binance public WebSocket streams (`wss://data-stream.binance.vision`) with automatic
 * exponential backoff reconnection (handling Binance's 24-hour connection limit) and reconnect
 * signals so repositories can backfill any missed candle gaps via REST.
 */
@Singleton
class BinanceWebSocketManager @Inject constructor(
    baseClient: OkHttpClient,
    private val json: Json,
) {
    private val wsClient: OkHttpClient = baseClient.newBuilder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _tickerConnectionState = MutableStateFlow(WsConnectionState.DISCONNECTED)
    val tickerConnectionState: StateFlow<WsConnectionState> = _tickerConnectionState.asStateFlow()

    /**
     * Streams all market mini-tickers (`!miniTicker@arr`) with automatic reconnection.
     */
    fun observeAllMiniTickers(): Flow<List<MiniTickerWsDto>> = callbackFlow {
        var currentSocket: WebSocket? = null
        var attempt = 0

        fun connect() {
            if (!isActive) return
            _tickerConnectionState.value =
                if (attempt == 0) WsConnectionState.CONNECTING else WsConnectionState.RECONNECTING
            val request = Request.Builder()
                .url("$WS_BASE_URL/ws/!miniTicker@arr")
                .build()

            currentSocket = wsClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        attempt = 0
                        _tickerConnectionState.value = WsConnectionState.CONNECTED
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        runCatching {
                            json.decodeFromString<List<MiniTickerWsDto>>(text)
                        }.onSuccess { tickers ->
                            trySend(tickers)
                        }
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        scheduleReconnect()
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        scheduleReconnect()
                    }

                    private fun scheduleReconnect() {
                        if (!isActive) return
                        _tickerConnectionState.value = WsConnectionState.RECONNECTING
                        val backoffMs = min(1_000L * (1L shl min(attempt, 5)), 30_000L)
                        attempt++
                        launch {
                            delay(backoffMs)
                            connect()
                        }
                    }
                },
            )
        }

        connect()

        awaitClose {
            _tickerConnectionState.value = WsConnectionState.DISCONNECTED
            currentSocket?.close(1000, "Collector closed")
        }
    }

    /**
     * Streams live kline updates for a single [symbol] and [timeframe].
     * Emits [KlineStreamEvent.Reconnected] after any disconnect so callers can fill candle gaps via REST.
     */
    fun observeKlineStream(symbol: String, timeframe: Timeframe): Flow<KlineStreamEvent> = callbackFlow {
        var currentSocket: WebSocket? = null
        var attempt = 0
        var hasConnectedOnce = false
        val streamName = "${symbol.lowercase()}@kline_${timeframe.apiValue}"

        fun connect() {
            if (!isActive) return
            val request = Request.Builder()
                .url("$WS_BASE_URL/ws/$streamName")
                .build()

            currentSocket = wsClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        val isReconnect = hasConnectedOnce
                        hasConnectedOnce = true
                        attempt = 0
                        if (isReconnect) {
                            trySend(KlineStreamEvent.Reconnected)
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        runCatching {
                            json.decodeFromString<KlineWsEnvelope>(text)
                        }.onSuccess { envelope ->
                            val candle = envelope.kline?.toCandle() ?: return@onSuccess
                            trySend(KlineStreamEvent.CandleUpdate(symbol.uppercase(), timeframe, candle))
                        }
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        scheduleReconnect()
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        scheduleReconnect()
                    }

                    private fun scheduleReconnect() {
                        if (!isActive) return
                        val backoffMs = min(1_000L * (1L shl min(attempt, 5)), 30_000L)
                        attempt++
                        launch {
                            delay(backoffMs)
                            connect()
                        }
                    }
                },
            )
        }

        connect()

        awaitClose {
            currentSocket?.close(1000, "Collector closed")
        }
    }

    companion object {
        const val WS_BASE_URL = "wss://data-stream.binance.vision"
    }
}
