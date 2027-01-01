package com.cryptodivpro.app.ui.format

import java.util.Locale
import kotlin.math.abs

object MarketFormatter {

    fun formatPrice(price: Double): String {
        val absPrice = abs(price)
        return when {
            absPrice >= 1_000.0 -> String.format(Locale.US, "%,.2f", price)
            absPrice >= 1.0 -> String.format(Locale.US, "%.4f", price)
            absPrice >= 0.01 -> String.format(Locale.US, "%.5f", price)
            absPrice >= 0.0001 -> String.format(Locale.US, "%.6f", price)
            else -> String.format(Locale.US, "%.8f", price)
        }
    }

    fun formatPercent(pct: Double): String {
        val sign = if (pct > 0.0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", sign, pct)
    }

    fun formatVolume(quoteVolume: Double): String {
        return when {
            quoteVolume >= 1_000_000_000.0 -> String.format(Locale.US, "$%.2fB", quoteVolume / 1_000_000_000.0)
            quoteVolume >= 1_000_000.0 -> String.format(Locale.US, "$%.2fM", quoteVolume / 1_000_000.0)
            quoteVolume >= 1_000.0 -> String.format(Locale.US, "$%.1fK", quoteVolume / 1_000.0)
            else -> String.format(Locale.US, "$%.0f", quoteVolume)
        }
    }
}
