package dk.arnested.shelters

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// The green of the app icon.
private val lightColors =
    lightColorScheme(
        primary = Color(0xFF2E5E3E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFC5E8CD),
        onPrimaryContainer = Color(0xFF0B2012),
        secondaryContainer = Color(0xFFDCE8DC),
        onSecondaryContainer = Color(0xFF17201A),
        background = Color(0xFFF8FAF5),
        onBackground = Color(0xFF191D19),
        surface = Color(0xFFF8FAF5),
        onSurface = Color(0xFF191D19),
        surfaceVariant = Color(0xFFDEE5DC),
        onSurfaceVariant = Color(0xFF434943),
        surfaceContainerLow = Color(0xFFF8FAF5),
        surfaceContainerHigh = Color(0xFFE8EDE5),
        surfaceContainerHighest = Color(0xFFE2E7DF),
        outlineVariant = Color(0xFFC3C9C0),
    )

private val darkColors =
    darkColorScheme(
        primary = Color(0xFFA2D3AD),
        onPrimary = Color(0xFF0B381B),
        primaryContainer = Color(0xFF2E5E3E),
        onPrimaryContainer = Color(0xFFDFF5E2),
        secondaryContainer = Color(0xFF38443A),
        onSecondaryContainer = Color(0xFFDCE8DC),
        background = Color(0xFF111411),
        onBackground = Color(0xFFE1E4DE),
        surface = Color(0xFF111411),
        onSurface = Color(0xFFE1E4DE),
        surfaceVariant = Color(0xFF434943),
        onSurfaceVariant = Color(0xFFC3C9C0),
        surfaceContainerLow = Color(0xFF181C18),
        surfaceContainerHigh = Color(0xFF272B27),
        surfaceContainerHighest = Color(0xFF323632),
        outlineVariant = Color(0xFF434943),
    )

@Composable
fun SheltersTheme(content: @Composable () -> Unit) {
    MaterialTheme(if (isSystemInDarkTheme()) darkColors else lightColors, content = content)
}
