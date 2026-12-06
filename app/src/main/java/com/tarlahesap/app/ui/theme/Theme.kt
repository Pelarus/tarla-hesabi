package com.tarlahesap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF3B6A2A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBCF1A2),
    onPrimaryContainer = Color(0xFF062100),
    secondary = Color(0xFF7A5900),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDEA0),
    onSecondaryContainer = Color(0xFF261900),
    tertiary = Color(0xFF6B4F3A),
    tertiaryContainer = Color(0xFFF5DCC8),
    background = Color(0xFFF9FAF0),
    surface = Color(0xFFF9FAF0),
    surfaceContainer = Color(0xFFEDEFE4),
    surfaceContainerHigh = Color(0xFFE7E9DE),
    error = Color(0xFFBA1A1A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA1D488),
    onPrimary = Color(0xFF0E3900),
    primaryContainer = Color(0xFF245113),
    onPrimaryContainer = Color(0xFFBCF1A2),
    secondary = Color(0xFFF2BF48),
    onSecondary = Color(0xFF402D00),
    secondaryContainer = Color(0xFF5C4300),
    onSecondaryContainer = Color(0xFFFFDEA0),
    tertiary = Color(0xFFD8C1AD),
    tertiaryContainer = Color(0xFF523A27),
    background = Color(0xFF11140E),
    surface = Color(0xFF11140E),
    surfaceContainer = Color(0xFF1D2019),
    surfaceContainerHigh = Color(0xFF282B23),
)

/** Kâr için yeşil, zarar için kırmızı tonları. */
object Tones {
    @Composable fun positive() = if (isSystemInDarkTheme()) Color(0xFF8BD872) else Color(0xFF2E6B1C)
    @Composable fun negative() = MaterialTheme.colorScheme.error
}

@Composable
fun TarlaHesapTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
