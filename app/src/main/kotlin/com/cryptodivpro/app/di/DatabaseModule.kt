package com.cryptodivpro.app.di

import android.content.Context
import androidx.room.Room
import com.cryptodivpro.app.data.local.CandleDao
import com.cryptodivpro.app.data.local.CryptoDivDatabase
import com.cryptodivpro.app.data.local.SentAlertDao
import com.cryptodivpro.app.data.local.WatchlistDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CryptoDivDatabase =
        Room.databaseBuilder(
            context,
            CryptoDivDatabase::class.java,
            "cryptodiv_pro.db",
        )
            .addMigrations(
                CryptoDivDatabase.MIGRATION_1_2,
                CryptoDivDatabase.MIGRATION_2_3,
            )
            .build()

    @Provides
    fun provideWatchlistDao(database: CryptoDivDatabase): WatchlistDao =
        database.watchlistDao()

    @Provides
    fun provideCandleDao(database: CryptoDivDatabase): CandleDao =
        database.candleDao()

    @Provides
    fun provideSentAlertDao(database: CryptoDivDatabase): SentAlertDao =
        database.sentAlertDao()
}
