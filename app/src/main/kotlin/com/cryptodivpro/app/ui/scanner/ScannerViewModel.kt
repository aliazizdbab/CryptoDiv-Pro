package com.cryptodivpro.app.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cryptodivpro.app.data.local.WatchlistEntity
import com.cryptodivpro.app.data.remote.WsConnectionState
import com.cryptodivpro.app.data.repository.DataFreshness
import com.cryptodivpro.app.data.repository.MarketPair
import com.cryptodivpro.app.data.repository.MarketRepository
import com.cryptodivpro.app.data.repository.WatchlistRepository
import com.cryptodivpro.quant.model.DivergenceType
import com.cryptodivpro.quant.model.IndicatorType
import com.cryptodivpro.quant.model.Timeframe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ScannerFilterState(
    val searchQuery: String = "",
    val timeframe: Timeframe = Timeframe.H1,
    val indicatorFilter: IndicatorType? = null,
    val divergenceTypeFilter: DivergenceType? = null,
    val favoritesOnly: Boolean = false,
)

data class ScannerRowItem(
    val pair: MarketPair,
    val isFavorite: Boolean,
    val isPinned: Boolean,
    val alertsEnabled: Boolean,
    val sortOrder: Int,
)

data class ScannerUiState(
    val items: List<ScannerRowItem> = emptyList(),
    val filters: ScannerFilterState = ScannerFilterState(),
    val freshness: DataFreshness = DataFreshness.LOADING,
    val wsState: WsConnectionState = WsConnectionState.DISCONNECTED,
    val errorMessage: String? = null,
    val totalPairsCount: Int = 0,
    val favoritesCount: Int = 0,
)

sealed interface ScannerEvent {
    data class WatchlistRemoved(val snapshot: WatchlistEntity) : ScannerEvent
}

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val marketRepository: MarketRepository,
    private val watchlistRepository: WatchlistRepository,
) : ViewModel() {

    private val filters = MutableStateFlow(ScannerFilterState())
    private val _events = MutableSharedFlow<ScannerEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ScannerEvent> = _events.asSharedFlow()

    val uiState: StateFlow<ScannerUiState> = combine(
        marketRepository.marketSnapshot,
        watchlistRepository.observeWatchlist(),
        filters,
        marketRepository.wsConnectionState,
        marketRepository.latestSignals,
    ) { snapshot, watchlist, filterState, wsState, latestSignals ->
        val watchlistBySymbol = watchlist.associateBy { it.symbol }
        val query = filterState.searchQuery.trim().uppercase()

        val rows = snapshot.pairs.asSequence()
            .filter { pair ->
                if (query.isEmpty()) true
                else pair.symbol.contains(query) || pair.baseAsset.contains(query)
            }
            .map { pair ->
                val wl = watchlistBySymbol[pair.symbol]
                val signal = latestSignals[pair.symbol to filterState.timeframe]
                ScannerRowItem(
                    pair = pair.copy(latestSignal = signal),
                    isFavorite = wl != null,
                    isPinned = wl?.isPinned == true,
                    alertsEnabled = wl?.alertsEnabled == true,
                    sortOrder = wl?.sortOrder ?: Int.MAX_VALUE,
                )
            }
            .filter { row ->
                if (filterState.favoritesOnly && !row.isFavorite) return@filter false
                val sig = row.pair.latestSignal
                if (filterState.indicatorFilter != null && sig?.indicator != filterState.indicatorFilter) {
                    return@filter false
                }
                if (filterState.divergenceTypeFilter != null && sig?.type != filterState.divergenceTypeFilter) {
                    return@filter false
                }
                true
            }
            .let { seq ->
                if (filterState.favoritesOnly) {
                    seq.sortedWith(compareByDescending<ScannerRowItem> { it.isPinned }.thenBy { it.sortOrder })
                } else {
                    seq.sortedWith(
                        compareByDescending<ScannerRowItem> { it.isPinned }
                            .thenByDescending { it.pair.latestSignal != null }
                            .thenByDescending { it.pair.quoteVolume24h },
                    )
                }
            }
            .toList()

        ScannerUiState(
            items = rows,
            filters = filterState,
            freshness = snapshot.freshness,
            wsState = wsState,
            errorMessage = snapshot.errorMessage,
            totalPairsCount = snapshot.pairs.size,
            favoritesCount = watchlist.size,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ScannerUiState(),
    )

    init {
        refresh()
        viewModelScope.launch {
            marketRepository.collectLiveMarketUpdates()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            marketRepository.refreshMarketList()
            scanTopAndWatchlist(filters.value.timeframe)
        }
    }

    private fun scanTopAndWatchlist(timeframe: Timeframe) {
        viewModelScope.launch {
            val current = uiState.value
            val targets = buildList {
                current.items.filter { it.isFavorite }.forEach { add(it.pair.symbol) }
                marketRepository.marketSnapshot.value.pairs.take(20).forEach { add(it.symbol) }
            }.distinct()
            if (targets.isNotEmpty()) {
                marketRepository.scanDivergences(targets, timeframe)
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        filters.update { it.copy(searchQuery = query) }
    }

    fun onTimeframeSelected(timeframe: Timeframe) {
        filters.update { it.copy(timeframe = timeframe) }
        scanTopAndWatchlist(timeframe)
    }

    fun onIndicatorFilterSelected(indicator: IndicatorType?) {
        filters.update { it.copy(indicatorFilter = indicator) }
    }

    fun onDivergenceFilterSelected(type: DivergenceType?) {
        filters.update { it.copy(divergenceTypeFilter = type) }
    }

    fun onFavoritesOnlyToggled() {
        filters.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    }

    fun toggleWatchlist(symbol: String) {
        viewModelScope.launch {
            watchlistRepository.toggleWatchlist(symbol)
        }
    }

    fun removeFromWatchlistWithUndo(symbol: String) {
        viewModelScope.launch {
            val removed = watchlistRepository.removeWithSnapshot(symbol)
            if (removed != null) {
                _events.emit(ScannerEvent.WatchlistRemoved(removed))
            }
        }
    }

    fun undoRemoveFromWatchlist(snapshot: WatchlistEntity) {
        viewModelScope.launch {
            watchlistRepository.restoreItem(snapshot)
        }
    }

    fun togglePinned(symbol: String) {
        viewModelScope.launch {
            watchlistRepository.togglePinned(symbol)
        }
    }

    fun toggleAlerts(symbol: String) {
        viewModelScope.launch {
            watchlistRepository.toggleAlerts(symbol)
        }
    }

    fun moveWatchlistItem(fromIndex: Int, toIndex: Int) {
        val currentItems = uiState.value.items
        if (fromIndex !in currentItems.indices || toIndex !in currentItems.indices) return
        val mutable = currentItems.map { it.pair.symbol }.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        viewModelScope.launch {
            watchlistRepository.reorder(mutable)
        }
    }
}
