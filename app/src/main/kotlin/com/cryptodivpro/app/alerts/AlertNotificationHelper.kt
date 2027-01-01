package com.cryptodivpro.app.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cryptodivpro.app.MainActivity
import com.cryptodivpro.app.R
import com.cryptodivpro.quant.model.DivergenceSignal
import com.cryptodivpro.quant.model.DivergenceType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlertNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun ensureChannelCreated() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_alerts_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postDivergenceNotification(signal: DivergenceSignal): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannelCreated()

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SYMBOL, signal.symbol)
            putExtra(EXTRA_OPEN_TIMEFRAME, signal.timeframe.apiValue)
        }

        val requestCode = signal.deduplicationKey.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val typeLabel = when (signal.type) {
            DivergenceType.REGULAR_BULL -> "Regular Bullish"
            DivergenceType.HIDDEN_BULL -> "Hidden Bullish"
            DivergenceType.REGULAR_BEAR -> "Regular Bearish"
            DivergenceType.HIDDEN_BEAR -> "Hidden Bearish"
        }

        val title = "${signal.symbol} • ${signal.timeframe.apiValue} (${signal.indicator.name})"
        val body = context.getString(
            R.string.notification_alert_body,
            typeLabel,
            signal.confirmationDelayBars,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        const val CHANNEL_ID = "cryptodiv_divergence_alerts"
        const val EXTRA_OPEN_SYMBOL = "extra_open_symbol"
        const val EXTRA_OPEN_TIMEFRAME = "extra_open_timeframe"
    }
}
