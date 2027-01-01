package com.cryptodivpro.app.ui.chart

import com.cryptodivpro.app.ui.format.MarketFormatter
import com.cryptodivpro.quant.divergence.DivergenceAnalysisResult
import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.divergence.DivergenceEngine
import com.cryptodivpro.quant.model.Candle
import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.IndicatorType
import com.cryptodivpro.quant.model.Timeframe
import java.util.Locale
import kotlin.math.abs

data class ChartBuildOutput(
    val payload: ChartRenderPayload,
    val analysis: DivergenceAnalysisResult,
)

/**
 * Transforms candles strictly visible up to the current live or replay bar into a typed
 * [ChartRenderPayload] using the single shared `:core:quant` [DivergenceEngine].
 *
 * In Replay mode, callers pass `allCandles.take(replayCount)`, guaranteeing that indicators
 * and divergence signals can never see future candles.
 */
object ChartPayloadBuilder {

    const val BG_TRADINGVIEW = "#131722"
    const val BG_BINANCE = "#0B0E11"

    private const val HIST_POS_RISING = "#26A69A"
    private const val HIST_POS_FALLING = "#B2DFDB"
    private const val HIST_NEG_FALLING = "#EF5350"
    private const val HIST_NEG_RISING = "#FFCDD2"

    fun build(
        symbol: String,
        timeframe: Timeframe,
        visibleCandles: List<Candle>,
        config: DivergenceConfig = DivergenceConfig(),
        backgroundHex: String = BG_TRADINGVIEW,
        rsiOverbought: Double = 70.0,
        rsiOversold: Double = 30.0,
        showPositionBox: Boolean = true,
        riskRewardRatio: Double = 2.0,
        atrBufferMultiplier: Double = 0.5,
        fitContent: Boolean = false,
    ): ChartBuildOutput {
        val analysis = DivergenceEngine.analyze(symbol, timeframe, visibleCandles, config)
        val closed = analysis.closedCandles

        // Render all visible candles (including current forming candle in live mode),
        // while indicators and signals are strictly computed on closed candles only.
        val candleDtos = visibleCandles.map { c ->
            ChartCandleDto(
                time = c.openTimeMs / 1000L,
                open = c.open,
                high = c.high,
                low = c.low,
                close = c.close,
            )
        }

        val rsiPoints = ArrayList<ChartLinePointDto>(closed.size)
        val macdLinePoints = ArrayList<ChartLinePointDto>(closed.size)
        val macdSignalPoints = ArrayList<ChartLinePointDto>(closed.size)
        val macdHistPoints = ArrayList<ChartHistogramPointDto>(closed.size)

        var prevHist = Double.NaN
        for (i in closed.indices) {
            val t = closed[i].openTimeMs / 1000L
            val r = analysis.rsi[i]
            if (r.isFinite()) {
                rsiPoints.add(ChartLinePointDto(t, r))
            }
            val m = analysis.macd.macdLine[i]
            if (m.isFinite()) {
                macdLinePoints.add(ChartLinePointDto(t, m))
            }
            val s = analysis.macd.signalLine[i]
            if (s.isFinite()) {
                macdSignalPoints.add(ChartLinePointDto(t, s))
            }
            val h = analysis.macd.histogram[i]
            if (h.isFinite()) {
                val color = selectMacdHistogramColor(h, prevHist)
                macdHistPoints.add(ChartHistogramPointDto(t, h, color))
                prevHist = h
            }
        }

        val priceOverlays = ArrayList<ChartDivergenceOverlayDto>(analysis.signals.size)
        val rsiOverlays = ArrayList<ChartDivergenceOverlayDto>()
        val macdOverlays = ArrayList<ChartDivergenceOverlayDto>()

        for (sig in analysis.signals) {
            val t1 = sig.firstPivotTimeMs / 1000L
            val t2 = sig.secondPivotTimeMs / 1000L
            val confirmTime = closed.getOrNull(sig.confirmIndex)?.openTimeMs?.div(1000L) ?: t2
            val isBull = sig.type == DivergenceType.REGULAR_BULL || sig.type == DivergenceType.HIDDEN_BULL
            val isHidden = sig.type == DivergenceType.HIDDEN_BULL || sig.type == DivergenceType.HIDDEN_BEAR
            val label = shortLabel(sig.type)

            priceOverlays.add(
                ChartDivergenceOverlayDto(
                    t1 = t1,
                    t2 = t2,
                    v1 = sig.firstPivotPrice,
                    v2 = sig.secondPivotPrice,
                    label = "${sig.indicator.name} $label",
                    isBull = isBull,
                    isHidden = isHidden,
                    confirmTime = confirmTime,
                ),
            )

            val oscOverlay = ChartDivergenceOverlayDto(
                t1 = t1,
                t2 = t2,
                v1 = sig.firstPivotOscillator,
                v2 = sig.secondPivotOscillator,
                label = label,
                isBull = isBull,
                isHidden = isHidden,
                confirmTime = confirmTime,
            )
            when (sig.indicator) {
                IndicatorType.RSI -> rsiOverlays.add(oscOverlay)
                IndicatorType.MACD -> macdOverlays.add(oscOverlay)
            }
        }

        val positionBoxes = if (showPositionBox) {
            buildPositionBoxes(
                signals = analysis.signals.takeLast(2),
                closedCandles = closed,
                atr = analysis.atr,
                timeframe = timeframe,
                riskRewardRatio = riskRewardRatio,
                atrBufferMultiplier = atrBufferMultiplier,
            )
        } else {
            emptyList()
        }

        val payload = ChartRenderPayload(
            symbol = symbol,
            timeframe = timeframe.apiValue,
            backgroundHex = backgroundHex,
            rsiOverbought = rsiOverbought,
            rsiOversold = rsiOversold,
            fitContent = fitContent,
            candles = candleDtos,
            rsi = rsiPoints,
            macdLine = macdLinePoints,
            macdSignal = macdSignalPoints,
            macdHistogram = macdHistPoints,
            priceDivergences = priceOverlays,
            rsiDivergences = rsiOverlays,
            macdDivergences = macdOverlays,
            positionBoxes = positionBoxes,
        )
        return ChartBuildOutput(payload = payload, analysis = analysis)
    }

    fun selectMacdHistogramColor(current: Double, previous: Double): String {
        val rising = !previous.isFinite() || current >= previous
        return when {
            current >= 0.0 && rising -> HIST_POS_RISING
            current >= 0.0 && !rising -> HIST_POS_FALLING
            current < 0.0 && !rising -> HIST_NEG_FALLING
            else -> HIST_NEG_RISING
        }
    }

    private fun buildPositionBoxes(
        signals: List<DivergenceSignal>,
        closedCandles: List<Candle>,
        atr: DoubleArray,
        timeframe: Timeframe,
        riskRewardRatio: Double,
        atrBufferMultiplier: Double,
    ): List<ChartPositionBoxDto> {
        if (signals.isEmpty() || closedCandles.isEmpty()) return emptyList()
        val intervalSec = timeframe.intervalMs / 1000L

        return signals.mapNotNull { sig ->
            val entryIdx = (sig.confirmIndex + 1).coerceAtMost(closedCandles.lastIndex)
            val entryCandle = closedCandles[entryIdx]
            val entry = if (sig.confirmIndex + 1 <= closedCandles.lastIndex) {
                entryCandle.open
            } else {
                closedCandles[sig.confirmIndex].close
            }
            val atrVal = atr.getOrNull(sig.confirmIndex)?.takeIf { it.isFinite() } ?: (entry * 0.005)
            val buffer = atrVal * atrBufferMultiplier
            val isLong = sig.type == DivergenceType.REGULAR_BULL || sig.type == DivergenceType.HIDDEN_BULL

            val sl = if (isLong) {
                minOf(sig.secondPivotPrice - buffer, entry - buffer)
            } else {
                maxOf(sig.secondPivotPrice + buffer, entry + buffer)
            }
            val risk = abs(entry - sl)
            if (risk <= 0.0) return@mapNotNull null

            val tp = if (isLong) entry + risk * riskRewardRatio else entry - risk * riskRewardRatio
            val startTime = entryCandle.openTimeMs / 1000L
            val endTime = startTime + intervalSec * 12L

            ChartPositionBoxDto(
                startTime = startTime,
                endTime = endTime,
                entry = entry,
                sl = sl,
                tp = tp,
                isLong = isLong,
                entryLabel = MarketFormatter.formatPrice(entry),
                slLabel = MarketFormatter.formatPrice(sl),
                tpLabel = MarketFormatter.formatPrice(tp),
                rrLabel = String.format(Locale.US, "1:%.1f", riskRewardRatio),
            )
        }
    }

    private fun shortLabel(type: DivergenceType): String = when (type) {
        DivergenceType.REGULAR_BULL -> "Reg Bull"
        DivergenceType.HIDDEN_BULL -> "Hid Bull"
        DivergenceType.REGULAR_BEAR -> "Reg Bear"
        DivergenceType.HIDDEN_BEAR -> "Hid Bear"
    }
}
