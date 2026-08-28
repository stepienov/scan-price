package pl.scanprice.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

val Gold = Color(0xFFF5C518)
val Mint = Color(0xFF7DFFB3)
val Night = Color(0xFF0B0B0D)
val Panel = Color(0xFF1C1C21)
val PanelBorder = Color(0xFF3A3A44)
val Muted = Color(0xFFB7B7C2)

val ScanColorScheme = darkColorScheme(
    primary = Gold,
    onPrimary = Color(0xFF1A1400),
    secondary = Mint,
    background = Night,
    surface = Panel,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Muted,
)
