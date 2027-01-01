package com.cryptodivpro.app.alerts

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cryptodivpro.app.data.local.SentAlertDao
import com.cryptodivpro.app.data.local.SentAlertEntity
import com.cryptodivpro.app.data.local.WatchlistDao
import com.cryptodivpro.app.data.preferences.AppPreferencesRepository
import com.cryptodivpro.app.data.repository.MarketRepository
import com.cryptodivpro.quant.divergence.DivergenceConfig
import com.cryptodivpro.quant.divergence.DivergenceEngine
import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.Timeframe
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager task (15-minute minimum interval) that checks belled watchlist coins only
 * using the shared `:core:quant` [DivergenceEngine] and sends at most one notification per signal.
 */
@HiltWorker
class DivergenceAlertWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val watchlistDao: WatchlistDao,
    private val sentAlertDao: SentAlertDao,
    private val marketRepository: MarketRepository,
    private val preferences: AppPreferencesRepository,
    private val notificationHelper: AlertNotificationHelper,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!preferences.alertsEnabled.first()) return Result.success()
        if (!notificationHelper.hasNotificationPermission()) return Result.success()

        val belledCoins = watchlistDao.getAlertEnabled()
        if (belledCoins.isEmpty()) return Result.success()

        val timeframe = preferences.alertTimeframe.first()
        val nowMs = System.currentTimeMillis()
        val config = preferences.indicatorSettings.first().toDivergenceConfig()

        // Prune sent-alert records older than 30 days to keep Room compact.
        sentAlertDao.pruneOlderThan(nowMs - THIRTY_DAYS_MS)

        for (coin in belledCoins) {
            val loaded = marketRepository.loadCandlesWithGapFill(
                symbol = coin.symbol,
                timeframe = timeframe,
                minWarmupCandles = config.minWarmupCandles,
            )
            if (loaded.candles.isEmpty()) continue

            val analysis = DivergenceEngine.analyze(
                symbol = coin.symbol,
                timeframe = timeframe,
                candles = loaded.candles,
                config = config,
            )

            val freshSignals = filterRecentSignals(
                signals = analysis.signals,
                timeframe = timeframe,
                nowMs = nowMs,
            )

            for (signal in freshSignals) {
                val key = signal.deduplicationKey
                if (sentAlertDao.exists(key)) continue

                val posted = notificationHelper.postDivergenceNotification(signal)
                if (posted) {
                    sentAlertDao.upsert(
                        SentAlertEntity(
                            deduplicationKey = key,
                            symbol = signal.symbol,
                            timeframe = signal.timeframe.apiValue,
                            signalType = signal.type.name,
                            confirmTimeMs = signal.confirmTimeMs,
                            sentAtMs = nowMs,
                        ),
                    )
                }
            }
        }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "cryptodiv_divergence_alerts"
        private const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
        const val MIN_INTERVAL_MINUTES = 15L

        /**
         * Returns only signals confirmed within the last [maxAgeBars] candles so enabling alerts
         * does not spam old historical divergences.
         */
        fun filterRecentSignals(
            signals: List<DivergenceSignal>,
            timeframe: Timeframe,
            nowMs: Long,
            maxAgeBars: Int = 3,
        ): List<DivergenceSignal> {
            val maxAgeMs = timeframe.intervalMs * maxAgeBars.toLong()
            return signals
                .filter { sig -> nowMs - sig.confirmTimeMs in 0L..maxAgeMs }
                .distinctBy { it.deduplicationKey }
        }

        fun schedule(context: Context, intervalMinutes: Long = MIN_INTERVAL_MINUTES) {
            val clampedMinutes = intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<DivergenceAlertWorker>(
                clampedMinutes,
                TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
