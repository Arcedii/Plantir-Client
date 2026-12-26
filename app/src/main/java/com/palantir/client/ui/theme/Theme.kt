package com.palantir.client.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PalantirBg = Color(0xFF0D1117)
val PalantirCard = Color(0xFF161B22)
val PalantirBorder = Color(0xFF262F3A)
val PalantirAccent = Color(0xFF38BDF8)
val PalantirText = Color(0xFFE6EDF3)
val PalantirMuted = Color(0xFF8B949E)
val PalantirOk = Color(0xFF34D399)
val PalantirWarn = Color(0xFFFBBF24)
val PalantirSun = Color(0xFFEAB308)

private val Scheme = darkColorScheme(
    primary = PalantirAccent,
    background = PalantirBg,
    surface = PalantirCard,
    onPrimary = Color(0xFF0D1117),
    onBackground = PalantirText,
    onSurface = PalantirText,
)

@Composable
fun PalantirTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        content = content,
    )
}
