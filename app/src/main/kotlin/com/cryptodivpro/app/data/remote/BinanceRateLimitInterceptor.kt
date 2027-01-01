package com.cryptodivpro.app.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.math.pow

/**
 * Respects Binance public REST rate limits:
 * - Monitors `X-MBX-USED-WEIGHT-1M` and paces requests when approaching the 1-minute ceiling.
 * - Honors `Retry-After` on HTTP 429 (Too Many Requests) and 418 (IP Ban) with exponential backoff.
 */
class BinanceRateLimitInterceptor(
    private val maxRetries: Int = 3,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : Interceptor {

    private val backoffUntilMs = AtomicLong(0L)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0

        while (true) {
            val waitMs = backoffUntilMs.get() - clockMs()
            if (waitMs > 0L) {
                sleeper(waitMs)
            }

            val response = chain.proceed(request)

            // Proactively slow down if 1-minute weight usage nears 85% of Binance's 6000 limit.
            val usedWeight = response.header("X-MBX-USED-WEIGHT-1M")?.toIntOrNull()
            if (usedWeight != null && usedWeight >= WEIGHT_SOFT_LIMIT) {
                backoffUntilMs.set(clockMs() + SOFT_PACE_DELAY_MS)
            }

            if ((response.code == 429 || response.code == 418) && attempt < maxRetries) {
                val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                val delayMs = computeBackoffDelayMs(
                    statusCode = response.code,
                    retryAfterSeconds = retryAfterSec,
                    attempt = attempt,
                )
                response.close()
                backoffUntilMs.set(clockMs() + delayMs)
                attempt++
                continue
            }

            return response
        }
    }

    companion object {
        private const val WEIGHT_SOFT_LIMIT = 5_000
        private const val SOFT_PACE_DELAY_MS = 1_500L
        private const val MAX_BACKOFF_MS = 60_000L

        fun computeBackoffDelayMs(
            statusCode: Int,
            retryAfterSeconds: Long?,
            attempt: Int,
        ): Long {
            if (retryAfterSeconds != null && retryAfterSeconds > 0L) {
                return min(retryAfterSeconds * 1_000L, MAX_BACKOFF_MS)
            }
            val baseMs = if (statusCode == 418) 10_000L else 2_000L
            val expMs = (baseMs * 2.0.pow(attempt.toDouble())).toLong()
            return min(expMs, MAX_BACKOFF_MS)
        }
    }
}
