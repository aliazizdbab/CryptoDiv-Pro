package com.cryptodivpro.app.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cryptodivpro.app.R
import com.cryptodivpro.app.data.remote.WsConnectionState
import com.cryptodivpro.app.data.repository.DataFreshness
import com.cryptodivpro.app.ui.format.MarketFormatter
import com.cryptodivpro.app.ui.theme.CryptoDivColors
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.IndicatorType
import com.cryptodivpro.quant.model.Timeframe

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    onPairSelected: (symbol: String, timeframe: Timeframe) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScannerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val removedFormat = stringResource(R.string.watchlist_removed_snackbar)
    val undoLabel = stringResource(R.string.action_undo)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ScannerEvent.WatchlistRemoved -> {
                    val result = snackbarHostState.showSnackbar(
                        message = String.format(removedFormat, event.snapshot.symbol),
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoRemoveFromWatchlist(event.snapshot)
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CryptoDivColors.Background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScannerHeader(
                freshness = state.freshness,
                wsState = state.wsState,
                totalPairsCount = state.totalPairsCount,
                onRefresh = viewModel::refresh,
            )

            // Instant search input
            OutlinedTextField(
                value = state.filters.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = {
                    Text(
                        text = stringResource(R.string.scanner_search_hint),
                        color = CryptoDivColors.TextMuted,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = CryptoDivColors.TextMuted)
                },
                trailingIcon = {
                    if (state.filters.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = CryptoDivColors.TextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CryptoDivColors.Input,
                    unfocusedContainerColor = CryptoDivColors.Input,
                    focusedBorderColor = CryptoDivColors.Accent,
                    unfocusedBorderColor = CryptoDivColors.Border,
                    focusedTextColor = CryptoDivColors.TextPrimary,
                    unfocusedTextColor = CryptoDivColors.TextPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )

            // Filter rows: Favorites + Timeframes + Indicators + Divergence types
            ScannerFiltersBar(
                filters = state.filters,
                favoritesCount = state.favoritesCount,
                onFavoritesToggle = viewModel::onFavoritesOnlyToggled,
                onTimeframeSelected = viewModel::onTimeframeSelected,
                onIndicatorSelected = viewModel::onIndicatorFilterSelected,
                onDivergenceSelected = viewModel::onDivergenceFilterSelected,
            )

            // Offline / Stale / Error banner
            if (state.freshness == DataFreshness.OFFLINE ||
                state.freshness == DataFreshness.STALE ||
                state.freshness == DataFreshness.ERROR
            ) {
                StatusBanner(
                    freshness = state.freshness,
                    errorMessage = state.errorMessage,
                    onRetry = viewModel::refresh,
                )
            }

            // Column headers
            MarketListHeaderRow()
            HorizontalDivider(color = CryptoDivColors.Border, thickness = 0.5.dp)

            when {
                state.freshness == DataFreshness.LOADING && state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = CryptoDivColors.Accent)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.scanner_loading),
                                color = CryptoDivColors.TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                state.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.filters.favoritesOnly) {
                                stringResource(R.string.scanner_empty_watchlist)
                            } else {
                                stringResource(R.string.scanner_empty_results)
                            },
                            color = CryptoDivColors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }

                else -> {
                    val isReorderable = state.filters.favoritesOnly && state.filters.searchQuery.isBlank()
                    var draggingIndex by remember { mutableIntStateOf(-1) }
                    var dragDeltaY by remember { mutableFloatStateOf(0f) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 80.dp),
                    ) {
                        itemsIndexed(
                            items = state.items,
                            key = { _, item -> item.pair.symbol },
                        ) { index, item ->
                            val rowContent: @Composable () -> Unit = {
                                MarketPairRow(
                                    item = item,
                                    showWatchlistActions = state.filters.favoritesOnly || item.isFavorite,
                                    showDragHandle = isReorderable,
                                    isDragging = draggingIndex == index,
                                    onClick = { onPairSelected(item.pair.symbol, state.filters.timeframe) },
                                    onStarClick = { viewModel.toggleWatchlist(item.pair.symbol) },
                                    onPinClick = { viewModel.togglePinned(item.pair.symbol) },
                                    onBellClick = { viewModel.toggleAlerts(item.pair.symbol) },
                                    dragHandleModifier = if (isReorderable) {
                                        Modifier.pointerInput(item.pair.symbol, state.items.size) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggingIndex = index
                                                    dragDeltaY = 0f
                                                },
                                                onDragEnd = {
                                                    draggingIndex = -1
                                                    dragDeltaY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingIndex = -1
                                                    dragDeltaY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragDeltaY += dragAmount.y
                                                    val thresholdPx = 96f
                                                    if (dragDeltaY > thresholdPx && draggingIndex in 0 until state.items.lastIndex) {
                                                        val target = draggingIndex + 1
                                                        viewModel.moveWatchlistItem(draggingIndex, target)
                                                        draggingIndex = target
                                                        dragDeltaY = 0f
                                                    } else if (dragDeltaY < -thresholdPx && draggingIndex > 0) {
                                                        val target = draggingIndex - 1
                                                        viewModel.moveWatchlistItem(draggingIndex, target)
                                                        draggingIndex = target
                                                        dragDeltaY = 0f
                                                    }
                                                },
                                            )
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                            }

                            if (item.isFavorite) {
                                val dismissState = rememberSwipeToDismissBoxState()
                                LaunchedEffect(dismissState.currentValue) {
                                    if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                                        viewModel.removeFromWatchlistWithUndo(item.pair.symbol)
                                        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                                    }
                                }
                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    backgroundContent = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(CryptoDivColors.Bear.copy(alpha = 0.2f))
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.CenterEnd,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Delete,
                                                contentDescription = stringResource(R.string.watchlist_remove),
                                                tint = CryptoDivColors.Bear,
                                            )
                                        }
                                    },
                                    content = { rowContent() },
                                )
                            } else {
                                rowContent()
                            }
                            HorizontalDivider(color = CryptoDivColors.Border, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun ScannerHeader(
    freshness: DataFreshness,
    wsState: WsConnectionState,
    totalPairsCount: Int,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = CryptoDivColors.TextPrimary,
            )
            Spacer(Modifier.width(8.dp))
            val dotColor = when {
                wsState == WsConnectionState.CONNECTED && freshness == DataFreshness.LIVE -> CryptoDivColors.Bull
                freshness == DataFreshness.OFFLINE || freshness == DataFreshness.ERROR -> CryptoDivColors.Bear
                else -> CryptoDivColors.Accent
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            if (totalPairsCount > 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$totalPairsCount USDT",
                    style = MaterialTheme.typography.labelSmall,
                    color = CryptoDivColors.TextMuted,
                )
            }
        }
        IconButton(onClick = onRefresh) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.action_refresh),
                tint = CryptoDivColors.Accent,
            )
        }
    }
}

@Composable
private fun ScannerFiltersBar(
    filters: ScannerFilterState,
    favoritesCount: Int,
    onFavoritesToggle: () -> Unit,
    onTimeframeSelected: (Timeframe) -> Unit,
    onIndicatorSelected: (IndicatorType?) -> Unit,
    onDivergenceSelected: (DivergenceType?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = filters.favoritesOnly,
                onClick = onFavoritesToggle,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = if (filters.favoritesOnly) CryptoDivColors.Background else CryptoDivColors.Accent,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(stringResource(R.string.filter_favorites, favoritesCount))
                },
                colors = chipColors(),
            )
            Timeframe.entries.forEach { tf ->
                FilterChip(
                    selected = filters.timeframe == tf,
                    onClick = { onTimeframeSelected(tf) },
                    label = { Text(tf.apiValue) },
                    colors = chipColors(),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = filters.indicatorFilter == null,
                onClick = { onIndicatorSelected(null) },
                label = { Text(stringResource(R.string.filter_all_indicators)) },
                colors = chipColors(),
            )
            IndicatorType.entries.forEach { ind ->
                FilterChip(
                    selected = filters.indicatorFilter == ind,
                    onClick = { onIndicatorSelected(if (filters.indicatorFilter == ind) null else ind) },
                    label = { Text(ind.name) },
                    colors = chipColors(),
                )
            }
            DivergenceType.entries.forEach { div ->
                val shortLabel = when (div) {
                    DivergenceType.REGULAR_BULL -> "Reg Bull"
                    DivergenceType.HIDDEN_BULL -> "Hid Bull"
                    DivergenceType.REGULAR_BEAR -> "Reg Bear"
                    DivergenceType.HIDDEN_BEAR -> "Hid Bear"
                }
                FilterChip(
                    selected = filters.divergenceTypeFilter == div,
                    onClick = { onDivergenceSelected(if (filters.divergenceTypeFilter == div) null else div) },
                    label = { Text(shortLabel) },
                    colors = chipColors(),
                )
            }
        }
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    containerColor = CryptoDivColors.Surface,
    labelColor = CryptoDivColors.TextMuted,
    selectedContainerColor = CryptoDivColors.Accent,
    selectedLabelColor = CryptoDivColors.Background,
)

@Composable
private fun StatusBanner(
    freshness: DataFreshness,
    errorMessage: String?,
    onRetry: () -> Unit,
) {
    val bannerColor = if (freshness == DataFreshness.STALE) CryptoDivColors.Accent else CryptoDivColors.Bear
    val text = when (freshness) {
        DataFreshness.OFFLINE -> stringResource(R.string.status_offline)
        DataFreshness.STALE -> stringResource(R.string.status_stale)
        else -> errorMessage ?: stringResource(R.string.status_error)
    }

    Surface(
        color = bannerColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = text,
                color = bannerColor,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry), color = CryptoDivColors.Accent)
            }
        }
    }
}

@Composable
private fun MarketListHeaderRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.scanner_col_pair_vol),
            style = MaterialTheme.typography.labelSmall,
            color = CryptoDivColors.TextMuted,
            modifier = Modifier.weight(1.3f),
        )
        Text(
            text = stringResource(R.string.scanner_col_price),
            style = MaterialTheme.typography.labelSmall,
            color = CryptoDivColors.TextMuted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.scanner_col_change),
            style = MaterialTheme.typography.labelSmall,
            color = CryptoDivColors.TextMuted,
        )
    }
}

@Composable
private fun MarketPairRow(
    item: ScannerRowItem,
    showWatchlistActions: Boolean,
    showDragHandle: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    onStarClick: () -> Unit,
    onPinClick: () -> Unit,
    onBellClick: () -> Unit,
    dragHandleModifier: Modifier,
) {
    val rowBg = if (isDragging) CryptoDivColors.Input else CryptoDivColors.Background
    val changeColor = if (item.pair.priceChangePercent24h >= 0.0) CryptoDivColors.Bull else CryptoDivColors.Bear

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDragHandle) {
            Icon(
                imageVector = Icons.Filled.DragHandle,
                contentDescription = stringResource(R.string.watchlist_drag_reorder),
                tint = CryptoDivColors.TextMuted,
                modifier = dragHandleModifier
                    .padding(end = 4.dp)
                    .size(20.dp),
            )
        }

        // Gold star toggle
        IconButton(
            onClick = onStarClick,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = stringResource(R.string.watchlist_toggle_star),
                tint = if (item.isFavorite) CryptoDivColors.Accent else CryptoDivColors.TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }

        // Left: Pair + Volume (LTR for ticker & numbers)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                modifier = Modifier
                    .weight(1.25f)
                    .padding(start = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.pair.baseAsset,
                        color = CryptoDivColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "/${item.pair.quoteAsset}",
                        color = CryptoDivColors.TextMuted,
                        fontSize = 11.sp,
                    )
                }
                Text(
                    text = "Vol ${MarketFormatter.formatVolume(item.pair.quoteVolume24h)}",
                    color = CryptoDivColors.TextMuted,
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
            }

            // Middle: Price (tabular figures, LTR)
            Text(
                text = MarketFormatter.formatPrice(item.pair.lastPrice),
                color = CryptoDivColors.TextPrimary,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f),
            )

            // Right: 24h % pill + optional divergence badge + watchlist pin/bell
            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(changeColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = MarketFormatter.formatPercent(item.pair.priceChangePercent24h),
                        color = changeColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }

                item.pair.latestSignal?.let { signal ->
                    val badgeColor = when (signal.type) {
                        DivergenceType.REGULAR_BULL, DivergenceType.HIDDEN_BULL -> CryptoDivColors.Bull
                        DivergenceType.REGULAR_BEAR, DivergenceType.HIDDEN_BEAR -> CryptoDivColors.Bear
                    }
                    val badgeText = when (signal.type) {
                        DivergenceType.REGULAR_BULL -> "Reg Bull"
                        DivergenceType.HIDDEN_BULL -> "Hid Bull"
                        DivergenceType.REGULAR_BEAR -> "Reg Bear"
                        DivergenceType.HIDDEN_BEAR -> "Hid Bear"
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${signal.indicator.name} $badgeText (+${signal.confirmationDelayBars}b)",
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (showWatchlistActions) {
            IconButton(
                onClick = onPinClick,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = if (item.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(R.string.watchlist_toggle_pin),
                    tint = if (item.isPinned) CryptoDivColors.Accent else CryptoDivColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onBellClick,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = if (item.alertsEnabled) Icons.Filled.Notifications else Icons.Filled.NotificationsNone,
                    contentDescription = stringResource(R.string.watchlist_toggle_bell),
                    tint = if (item.alertsEnabled) CryptoDivColors.Accent else CryptoDivColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
