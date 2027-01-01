package com.cryptodivpro.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CryptoDivDarkColorScheme = darkColorScheme(
    primary = CryptoDivColors.Accent,
    onPrimary = CryptoDivColors.Background,
    secondary = CryptoDivColors.Bull,
    onSecondary = CryptoDivColors.Background,
    tertiary = CryptoDivColors.Bear,
    onTertiary = CryptoDivColors.TextPrimary,
    background = CryptoDivColors.Background,
    onBackground = CryptoDivColors.TextPrimary,
    surface = CryptoDivColors.Surface,
    onSurface = CryptoDivColors.TextPrimary,
    surfaceVariant = CryptoDivColors.Input,
    onSurfaceVariant = CryptoDivColors.TextMuted,
    outline = CryptoDivColors.Border,
    error = CryptoDivColors.Bear,
    onError = CryptoDivColors.TextPrimary,
)

@Composable
fun CryptoDivProTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CryptoDivDarkColorScheme,
        content = content,
    )
}
