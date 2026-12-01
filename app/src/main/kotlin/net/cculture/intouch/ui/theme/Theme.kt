package net.cculture.intouch.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// InTouch is a quiet room, not a dashboard. Ink and paper, one warm accent.
val Ink = Color(0xFF121014)
val InkRaised = Color(0xFF1B181F)
val InkLine = Color(0xFF2B2730)
val Paper = Color(0xFFF3EDE3)
val PaperDim = Color(0xFFB9B0A2)
val Amber = Color(0xFFE3A75B)
val Sage = Color(0xFF8FBFB0)
val Rose = Color(0xFFD98B8B)

private val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Ink,
    primaryContainer = Color(0xFF3A2C1B),
    onPrimaryContainer = Color(0xFFF6DCB8),
    secondary = Sage,
    onSecondary = Ink,
    background = Ink,
    onBackground = Paper,
    surface = InkRaised,
    onSurface = Paper,
    surfaceVariant = Color(0xFF262230),
    onSurfaceVariant = PaperDim,
    outline = InkLine,
    error = Rose,
    onError = Ink,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF8A5A1E),
    onPrimary = Paper,
    secondary = Color(0xFF2F5E52),
    onSecondary = Paper,
    background = Color(0xFFF7F1E7),
    onBackground = Color(0xFF1D1A1F),
    surface = Color(0xFFFFFBF3),
    onSurface = Color(0xFF1D1A1F),
    surfaceVariant = Color(0xFFEDE4D6),
    onSurfaceVariant = Color(0xFF5A5348),
    outline = Color(0xFFD6CBB9),
    error = Color(0xFF8C2F2F),
)

private val IntouchTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 21.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        letterSpacing = 0.4.sp,
    ),
)

@Composable
fun InTouchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = IntouchTypography,
        content = content,
    )
}
