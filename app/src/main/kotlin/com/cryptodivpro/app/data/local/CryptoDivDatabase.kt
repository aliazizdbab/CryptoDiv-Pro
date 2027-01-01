package com.cryptodivpro.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

@Entity(
    tableName = "cached_candles",
    primaryKeys = ["symbol", "timeframe", "openTimeMs"],
    indices = [Index(value = ["symbol", "timeframe", "openTimeMs"])],
)
data class CachedCandleEntity(
    val symbol: String,
    val timeframe: String,
    val openTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val closeTimeMs: Long,
    val isClosed: Boolean,
)

@Entity(tableName = "sent_alerts")
data class SentAlertEntity(
    @PrimaryKey
    val deduplicationKey: String,
    val symbol: String,
    val timeframe: String,
    val signalType: String,
    val confirmTimeMs: Long,
    val sentAtMs: Long,
)

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY isPinned DESC, sortOrder ASC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT * FROM watchlist WHERE symbol = :symbol LIMIT 1")
    suspend fun getBySymbol(symbol: String): WatchlistEntity?

    @Query("SELECT * FROM watchlist WHERE alertsEnabled = 1 ORDER BY isPinned DESC, sortOrder ASC")
    suspend fun getAlertEnabled(): List<WatchlistEntity>

    @Query("SELECT MAX(sortOrder) FROM watchlist")
    suspend fun getMaxSortOrder(): Int?

    @Upsert
    suspend fun upsert(item: WatchlistEntity)

    @Upsert
    suspend fun upsertAll(items: List<WatchlistEntity>)

    @Query("UPDATE watchlist SET isPinned = :isPinned WHERE symbol = :symbol")
    suspend fun setPinned(symbol: String, isPinned: Boolean)

    @Query("UPDATE watchlist SET alertsEnabled = :enabled WHERE symbol = :symbol")
    suspend fun setAlertsEnabled(symbol: String, enabled: Boolean)

    @Query("DELETE FROM watchlist WHERE symbol = :symbol")
    suspend fun deleteBySymbol(symbol: String)
}

@Dao
interface CandleDao {
    @Query(
        "SELECT * FROM cached_candles " +
            "WHERE symbol = :symbol AND timeframe = :timeframe " +
            "ORDER BY openTimeMs ASC",
    )
    suspend fun getCandles(symbol: String, timeframe: String): List<CachedCandleEntity>

    @Upsert
    suspend fun upsertAll(candles: List<CachedCandleEntity>)

    @Query("DELETE FROM cached_candles WHERE symbol = :symbol AND timeframe = :timeframe")
    suspend fun clear(symbol: String, timeframe: String)
}

@Dao
interface SentAlertDao {
    @Query("SELECT EXISTS(SELECT 1 FROM sent_alerts WHERE deduplicationKey = :key)")
    suspend fun exists(key: String): Boolean

    @Upsert
    suspend fun upsert(alert: SentAlertEntity)

    @Query("DELETE FROM sent_alerts WHERE sentAtMs < :olderThanMs")
    suspend fun pruneOlderThan(olderThanMs: Long)
}

@Database(
    entities = [WatchlistEntity::class, CachedCandleEntity::class, SentAlertEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class CryptoDivDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun candleDao(): CandleDao
    abstract fun sentAlertDao(): SentAlertDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_candles` (
                        `symbol` TEXT NOT NULL,
                        `timeframe` TEXT NOT NULL,
                        `openTimeMs` INTEGER NOT NULL,
                        `open` REAL NOT NULL,
                        `high` REAL NOT NULL,
                        `low` REAL NOT NULL,
                        `close` REAL NOT NULL,
                        `volume` REAL NOT NULL,
                        `closeTimeMs` INTEGER NOT NULL,
                        `isClosed` INTEGER NOT NULL,
                        PRIMARY KEY(`symbol`, `timeframe`, `openTimeMs`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_cached_candles_symbol_timeframe_openTimeMs`
                    ON `cached_candles` (`symbol`, `timeframe`, `openTimeMs`)
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sent_alerts` (
                        `deduplicationKey` TEXT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `timeframe` TEXT NOT NULL,
                        `signalType` TEXT NOT NULL,
                        `confirmTimeMs` INTEGER NOT NULL,
                        `sentAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`deduplicationKey`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
