package com.cryptodivpro.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey
    val symbol: String,
    val sortOrder: Int,
    val isPinned: Boolean = false,
    val alertsEnabled: Boolean = false,
    val addedAtMs: Long,
)

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY isPinned DESC, sortOrder ASC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Upsert
    suspend fun upsert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE symbol = :symbol")
    suspend fun deleteBySymbol(symbol: String)
}

@Database(
    entities = [WatchlistEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class CryptoDivDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
}
