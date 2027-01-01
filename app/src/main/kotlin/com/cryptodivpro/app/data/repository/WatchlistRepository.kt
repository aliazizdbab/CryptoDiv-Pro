package com.cryptodivpro.app.data.repository

import com.cryptodivpro.app.data.local.WatchlistDao
import com.cryptodivpro.app.data.local.WatchlistEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchlistRepository @Inject constructor(
    private val watchlistDao: WatchlistDao,
) {
    fun observeWatchlist(): Flow<List<WatchlistEntity>> = watchlistDao.observeAll()

    suspend fun toggleWatchlist(symbol: String) {
        val existing = watchlistDao.getBySymbol(symbol)
        if (existing != null) {
            watchlistDao.deleteBySymbol(symbol)
        } else {
            val nextOrder = (watchlistDao.getMaxSortOrder() ?: -1) + 1
            watchlistDao.upsert(
                WatchlistEntity(
                    symbol = symbol,
                    sortOrder = nextOrder,
                    isPinned = false,
                    alertsEnabled = false,
                    addedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun removeWithSnapshot(symbol: String): WatchlistEntity? {
        val existing = watchlistDao.getBySymbol(symbol) ?: return null
        watchlistDao.deleteBySymbol(symbol)
        return existing
    }

    suspend fun restoreItem(item: WatchlistEntity) {
        watchlistDao.upsert(item)
    }

    suspend fun togglePinned(symbol: String) {
        val existing = watchlistDao.getBySymbol(symbol) ?: return
        watchlistDao.setPinned(symbol, !existing.isPinned)
    }

    suspend fun toggleAlerts(symbol: String) {
        val existing = watchlistDao.getBySymbol(symbol)
        if (existing != null) {
            watchlistDao.setAlertsEnabled(symbol, !existing.alertsEnabled)
        } else {
            val nextOrder = (watchlistDao.getMaxSortOrder() ?: -1) + 1
            watchlistDao.upsert(
                WatchlistEntity(
                    symbol = symbol,
                    sortOrder = nextOrder,
                    isPinned = false,
                    alertsEnabled = true,
                    addedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun reorder(orderedSymbols: List<String>) {
        val currentBySymbol = watchlistDao.observeAll().first().associateBy { it.symbol }
        val updated = orderedSymbols.mapIndexedNotNull { index, symbol ->
            currentBySymbol[symbol]?.copy(sortOrder = index)
        }
        if (updated.isNotEmpty()) {
            watchlistDao.upsertAll(updated)
        }
    }
}
