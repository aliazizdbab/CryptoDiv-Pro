package com.cryptodivpro.app.ui.backtest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cryptodivpro.app.R
import com.cryptodivpro.app.ui.format.MarketFormatter
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import com.cryptodivpro.quant.backtest.BacktestReport
import com.cryptodivpro.quant.backtest.BacktestTrade
import com.cryptodivpro.quant.backtest.EquityPoint
import com.cryptodivpro.quant.backtest.TradeExitReason
import com.cryptodivpro.quant.backtest.TradeSide
import com.cryptodivpro.quant.model.Timeframe
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BacktestScreen(
    initialSymbol: String,
    initialTimeframe: Timeframe,
    modifier: Modifier = Modifier,
    viewModel: BacktestViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialSymbol, initialTimeframe) {
        viewModel.syncSymbolIfIdle(initialSymbol, initialTimeframe)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CryptoDivColors.Background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_backtest),
                style = MaterialTheme.typography.headlineSmall,
                color = CryptoDivColors.TextPrimary,
            )
        }

        // Configuration card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
                border = BorderStroke(1.dp, CryptoDivColors.Border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = state.symbol,
                        onValueChange = viewModel::onSymbolChanged,
                        label = { Text(stringResource(R.string.backtest_symbol)) },
                        singleLine = true,
                        colors = inputColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Timeframe.entries.forEach { tf ->
                            FilterChip(
                                selected = state.timeframe == tf,
                                onClick = { viewModel.onTimeframeSelected(tf) },
                                label = { Text(tf.apiValue) },
                                colors = chipColors(),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BacktestRangePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = state.rangePreset == preset,
                                onClick = { viewModel.onRangeSelected(preset) },
                                label = { Text(preset.label) },
                                colors = chipColors(),
                            )
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = state.rrInput,
                                onValueChange = viewModel::onRrChanged,
                                label = { Text("R:R") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = inputColors(),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = state.atrBufferInput,
                                onValueChange = viewModel::onAtrBufferChanged,
                                label = { Text("ATR x") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = inputColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = state.feeInput,
                                onValueChange = viewModel::onFeeChanged,
                                label = { Text(stringResource(R.string.backtest_fee_pct)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = inputColors(),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = state.slippageInput,
                                onValueChange = viewModel::onSlippageChanged,
                                label = { Text(stringResource(R.string.backtest_slippage_pct)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = inputColors(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.backtest_rules_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = CryptoDivColors.TextMuted,
                    )

                    Button(
                        onClick = viewModel::runBacktest,
                        enabled = !state.isRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CryptoDivColors.Accent,
                            contentColor = CryptoDivColors.Background,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.isRunning) {
                            CircularProgressIndicator(
                                color = CryptoDivColors.Background,
                                strokeWidth = 2.dp,
                                modifier = Modifier.height(18.dp),
                            )
                        } else {
                            Text(stringResource(R.string.backtest_run_button), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        state.errorMessage?.let { err ->
            item {
                Text(
                    text = err,
                    color = CryptoDivColors.Bear,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        state.report?.let { report ->
            item { BacktestSummaryCard(report) }
            item { EquityCurveCard(report.equityCurve) }
            item {
                Text(
                    text = stringResource(R.string.backtest_trades_header, report.totalTrades),
                    style = MaterialTheme.typography.titleMedium,
                    color = CryptoDivColors.TextPrimary,
                )
            }
            if (report.trades.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.backtest_no_trades),
                        color = CryptoDivColors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                items(report.trades.reversed()) { trade ->
                    TradeRowCard(trade)
                }
            }
        }
    }
}

@Composable
private fun BacktestSummaryCard(report: BacktestReport) {
    val netColor = if (report.netReturnPercent >= 0.0) CryptoDivColors.Bull else CryptoDivColors.Bear
    val pfText = if (report.profitFactor.isInfinite()) "∞" else String.format(Locale.US, "%.2f", report.profitFactor)

    Card(
        colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
        border = BorderStroke(1.dp, CryptoDivColors.Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "${report.symbol} • ${report.timeframe.apiValue}",
                style = MaterialTheme.typography.titleMedium,
                color = CryptoDivColors.Accent,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricItem(
                        label = stringResource(R.string.backtest_metric_trades),
                        value = "${report.totalTrades} (${report.winningTrades}W/${report.losingTrades}L)",
                        valueColor = CryptoDivColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    MetricItem(
                        label = stringResource(R.string.backtest_metric_win_rate),
                        value = String.format(Locale.US, "%.1f%%", report.winRatePercent),
                        valueColor = CryptoDivColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricItem(
                        label = stringResource(R.string.backtest_metric_net_return),
                        value = MarketFormatter.formatPercent(report.netReturnPercent),
                        valueColor = netColor,
                        modifier = Modifier.weight(1f),
                    )
                    MetricItem(
                        label = stringResource(R.string.backtest_metric_profit_factor),
                        value = pfText,
                        valueColor = CryptoDivColors.Accent,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricItem(
                        label = stringResource(R.string.backtest_metric_max_dd),
                        value = String.format(Locale.US, "-%.2f%%", report.maxDrawdownPercent),
                        valueColor = CryptoDivColors.Bear,
                        modifier = Modifier.weight(1f),
                    )
                    MetricItem(
                        label = stringResource(R.string.backtest_metric_final_equity),
                        value = String.format(Locale.US, "$%,.2f", report.finalEquity),
                        valueColor = netColor,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricItem(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = CryptoDivColors.TextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun EquityCurveCard(points: List<EquityPoint>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
        border = BorderStroke(1.dp, CryptoDivColors.Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.backtest_equity_curve),
                style = MaterialTheme.typography.titleSmall,
                color = CryptoDivColors.TextPrimary,
            )
            Spacer(Modifier.height(10.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                if (points.size < 2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("—", color = CryptoDivColors.TextMuted)
                    }
                } else {
                    val lineColor = if (points.last().equity >= points.first().equity) {
                        CryptoDivColors.Bull
                    } else {
                        CryptoDivColors.Bear
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                    ) {
                        val minEq = points.minOf { it.equity }
                        val maxEq = points.maxOf { it.equity }
                        val span = (maxEq - minEq).takeIf { it > 0.0 } ?: 1.0

                        // Baseline (initial equity)
                        val baseY = size.height - ((points.first().equity - minEq) / span).toFloat() * size.height
                        drawLine(
                            color = CryptoDivColors.Border,
                            start = Offset(0f, baseY),
                            end = Offset(size.width, baseY),
                            strokeWidth = 1.5f,
                        )

                        val path = Path()
                        points.forEachIndexed { idx, pt ->
                            val x = (idx.toFloat() / (points.size - 1).toFloat()) * size.width
                            val y = size.height - ((pt.equity - minEq) / span).toFloat() * size.height
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(width = 4f, cap = StrokeCap.Round),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TradeRowCard(trade: BacktestTrade) {
    val sideColor = if (trade.side == TradeSide.LONG) CryptoDivColors.Bull else CryptoDivColors.Bear
    val pnlColor = if (trade.netReturnPercent >= 0.0) CryptoDivColors.Bull else CryptoDivColors.Bear
    val dateFmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)

    Card(
        colors = CardDefaults.cardColors(containerColor = CryptoDivColors.Surface),
        border = BorderStroke(1.dp, CryptoDivColors.Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${trade.side.name} • ${trade.indicator.name} ${trade.divergenceType.name.replace('_', ' ')}",
                        color = sideColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = "${MarketFormatter.formatPercent(trade.netReturnPercent)} (${
                            when (trade.exitReason) {
                                TradeExitReason.TAKE_PROFIT -> "TP"
                                TradeExitReason.STOP_LOSS -> "SL"
                                TradeExitReason.END_OF_DATA -> "END"
                            }
                        })",
                        color = pnlColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
                HorizontalDivider(color = CryptoDivColors.Border, thickness = 0.5.dp)
                Text(
                    text = "Entry ${MarketFormatter.formatPrice(trade.entryPrice)} → Exit ${MarketFormatter.formatPrice(trade.exitPrice)}",
                    color = CryptoDivColors.TextPrimary,
                    fontSize = 12.sp,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "SL ${MarketFormatter.formatPrice(trade.stopLoss)} | TP ${MarketFormatter.formatPrice(trade.takeProfit)}",
                    color = CryptoDivColors.TextMuted,
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "${dateFmt.format(Date(trade.entryTimeMs))} → ${dateFmt.format(Date(trade.exitTimeMs))}",
                    color = CryptoDivColors.TextMuted,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun inputColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = CryptoDivColors.Input,
    unfocusedContainerColor = CryptoDivColors.Input,
    focusedBorderColor = CryptoDivColors.Accent,
    unfocusedBorderColor = CryptoDivColors.Border,
    focusedTextColor = CryptoDivColors.TextPrimary,
    unfocusedTextColor = CryptoDivColors.TextPrimary,
)

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    containerColor = CryptoDivColors.Input,
    labelColor = CryptoDivColors.TextMuted,
    selectedContainerColor = CryptoDivColors.Accent,
    selectedLabelColor = CryptoDivColors.Background,
)
