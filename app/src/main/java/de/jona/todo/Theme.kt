package de.jona.todo

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Farben für die Dringlichkeit der Aufgaben
val Red = Color(0xFFE5484D)
val RedDeep = Color(0xFFB4232A)
val Amber = Color(0xFFF97316)       // dunkelgelb, fast rot: heute fällig
val AmberDeep = Color(0xFFE0480C)
val Yellow = Color(0xFFFDE68A)      // hellgelb: in den nächsten 7 Tagen
val YellowDeep = Color(0xFFFACC15)
val Green = Color(0xFF30A46C)
val GreenDeep = Color(0xFF18794E)
val Ink = Color(0xFF1B1B1F)

/** Hauptfarbe, Verlaufsfarbe und Textfarbe einer Karte je nach Dringlichkeit. */
fun Urgency.colors(): Triple<Color, Color, Color> = when (this) {
    Urgency.OVERDUE -> Triple(Red, RedDeep, Color.White)
    Urgency.TODAY -> Triple(Amber, AmberDeep, Color.White)
    Urgency.WEEK -> Triple(Yellow, YellowDeep, Ink)
    Urgency.LATER -> Triple(Green, GreenDeep, Color.White)
}

/** Farben der Gewohnheits-Karten im Karussell (Verlauf, Text). */
val HabitColors = Triple(Color(0xFF7C66DC), Color(0xFF4C3BA8), Color.White)

/** Farbe für eine Quote: ab 90 % grün, ab 80 % gelb, ab 50 % rot, darunter schwarz. */
fun quotaColor(quota: Float): Color = when {
    quota >= 0.9f -> Green
    quota >= 0.8f -> YellowDeep
    quota >= 0.5f -> Red
    else -> Color(0xFF111111)
}

private val Accent = Color(0xFF5B5BD6)

private val LightColors = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    background = Color(0xFFF6F5F2),
    surface = Color(0xFFF6F5F2),
    surfaceVariant = Color(0xFFEAE8E3),
    surfaceContainer = Color(0xFFFFFFFF),
    onBackground = Ink,
    onSurface = Ink,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9B9EF0),
    onPrimary = Ink,
    background = Color(0xFF111113),
    surface = Color(0xFF111113),
    surfaceVariant = Color(0xFF26262B),
    surfaceContainer = Color(0xFF1C1C20),
)

private val AppTypography = Typography().let { base ->
    base.copy(
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}

