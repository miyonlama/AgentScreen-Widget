package dev.miyonlama.agentwidget.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class AppDestination { Browse, MyWidgets, Settings }

fun destinationLabel(destination: AppDestination): String = when (destination) {
    AppDestination.Browse -> "Browse"
    AppDestination.MyWidgets -> "My widgets"
    AppDestination.Settings -> "Settings"
}

fun useRail(widthDp: Int): Boolean = widthDp >= 600

private val LightColors = lightColorScheme(
    primary = Color(0xFF32644C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7E8D4),
    onPrimaryContainer = Color(0xFF20392C),
    background = Color(0xFFF6F9F5),
    onBackground = Color(0xFF20392C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF20392C),
    surfaceVariant = Color(0xFFE4EEE3),
    onSurfaceVariant = Color(0xFF5C6D60),
    outline = Color(0xFFC6D4C6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA5D5B3),
    onPrimary = Color(0xFF101A14),
    primaryContainer = Color(0xFF2C513A),
    onPrimaryContainer = Color(0xFFE3EFE3),
    background = Color(0xFF101A14),
    onBackground = Color(0xFFE3EFE3),
    surface = Color(0xFF19261D),
    onSurface = Color(0xFFE3EFE3),
    surfaceVariant = Color(0xFF22372A),
    onSurfaceVariant = Color(0xFFB4C7B8),
    outline = Color(0xFF465B4B),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
