package net.cculture.intouch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Keet-style canvas: near-black rooms, one bright gradient, and type that does the
// talking. Mint, azure, blue and a little violet — the same family as the website.
val KeetCanvas = Color(0xFF07070B)
val KeetCanvasDeep = Color(0xFF050508)
val KeetSurface = Color(0xFF121219)
val KeetSurfaceRaised = Color(0xFF1A1A24)
val KeetSurfaceMuted = Color(0xFF23232F)
val KeetLine = Color(0xFF2C2C3B)
val KeetText = Color(0xFFF4F3FA)
val KeetTextDim = Color(0xFFA7A4BA)
val KeetTextFaint = Color(0xFF6F6C82)

val KeetViolet = Color(0xFF8B5CF6)
val KeetPurple = Color(0xFFA855F7)
val KeetBlue = Color(0xFF3B82F6)
val KeetAzure = Color(0xFF38BDF8)
val KeetMint = Color(0xFF34D399)
val KeetPink = Color(0xFFF472B6)
val KeetRose = Color(0xFFFB7185)

/** The signature sweep: violet through azure into mint. */
val KeetSweep = listOf(KeetViolet, KeetBlue, KeetMint)

/** A warmer variant for avatars and badges. */
val KeetGlow = listOf(KeetPurple, KeetBlue, KeetAzure)

val KeetHeroBrush: Brush
    get() = Brush.linearGradient(
        colors = listOf(KeetPurple, KeetViolet, KeetBlue, KeetMint),
    )

val KeetButtonBrush: Brush
    get() = Brush.linearGradient(
        colors = listOf(KeetViolet, KeetBlue),
    )

val KeetMintBrush: Brush
    get() = Brush.linearGradient(
        colors = listOf(KeetAzure, KeetMint),
    )

private val KeetColors = darkColorScheme(
    primary = KeetViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2A1E4D),
    onPrimaryContainer = Color(0xFFEDE7FF),
    secondary = KeetMint,
    onSecondary = KeetCanvas,
    secondaryContainer = Color(0xFF0E3A31),
    onSecondaryContainer = Color(0xFFC8FFF0),
    tertiary = KeetAzure,
    onTertiary = KeetCanvas,
    background = KeetCanvas,
    onBackground = KeetText,
    surface = KeetSurface,
    onSurface = KeetText,
    surfaceVariant = KeetSurfaceRaised,
    onSurfaceVariant = KeetTextDim,
    outline = KeetLine,
    outlineVariant = Color(0xFF20202B),
    error = KeetRose,
    onError = KeetCanvasDeep,
)

private val KeetTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.2).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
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
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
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
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    // InTouch is dark by design: a private room, not a document. Keet's contrast is
    // part of the reading experience, so the app does not flip to a light scheme.
    MaterialTheme(
        colorScheme = KeetColors,
        typography = KeetTypography,
        content = content,
    )
}
