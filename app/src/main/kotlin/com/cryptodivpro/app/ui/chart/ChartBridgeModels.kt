package com.cryptodivpro.app.ui.chart

import kotlinx.serialization.Serializable

@Serializable
data class ChartCandleDto(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
)

@Serializable
data class ChartLinePointDto(
    val time: Long,
    val value: Double,
)

@Serializable
data class ChartHistogramPointDto(
    val time: Long,
    val value: Double,
    val color: String,
)

@Serializable
data class ChartDivergenceOverlayDto(
    val t1: Long,
    val t2: Long,
    val v1: Double,
    val v2: Double,
    val label: String,
    val isBull: Boolean,
    val isHidden: Boolean,
    val confirmTime: Long,
)

@Serializable
data class ChartPositionBoxDto(
    val startTime: Long,
    val endTime: Long,
    val entry: Double,
    val sl: Double,
    val tp: Double,
    val isLong: Boolean,
    val entryLabel: String,
    val slLabel: String,
    val tpLabel: String,
    val rrLabel: String,
)

@Serializable
data class ChartRenderPayload(
    val symbol: String,
    val timeframe: String,
    val backgroundHex: String,
    val rsiOverbought: Double = 70.0,
    val rsiOversold: Double = 30.0,
    val fitContent: Boolean = false,
    val candles: List<ChartCandleDto>,
    val rsi: List<ChartLinePointDto>,
    val macdLine: List<ChartLinePointDto>,
    val macdSignal: List<ChartLinePointDto>,
    val macdHistogram: List<ChartHistogramPointDto>,
    val priceDivergences: List<ChartDivergenceOverlayDto>,
    val rsiDivergences: List<ChartDivergenceOverlayDto>,
    val macdDivergences: List<ChartDivergenceOverlayDto>,
    val positionBoxes: List<ChartPositionBoxDto>,
)
