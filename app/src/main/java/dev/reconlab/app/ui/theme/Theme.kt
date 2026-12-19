package dev.reconlab.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF0B0F0E)
val InkRaised = Color(0xFF121A18)
val InkHigh = Color(0xFF18221F)
val Mint = Color(0xFF37E0A0)
val Sky = Color(0xFF56C8FF)
val Amber = Color(0xFFFFC46B)
val Rose = Color(0xFFFF7A7A)
val TextHigh = Color(0xFFE8F3EF)
val TextMuted = Color(0xFF8FA8A1)
val Line = Color(0xFF243330)

val Mono = FontFamily.Monospace

private val LabColors = darkColorScheme(
    primary = Mint,
    onPrimary = Ink,
    secondary = Sky,
    onSecondary = Ink,
    tertiary = Amber,
    onTertiary = Ink,
    error = Rose,
    onError = Ink,
    background = Ink,
    onBackground = TextHigh,
    surface = InkRaised,
    onSurface = TextHigh,
    surfaceVariant = InkHigh,
    onSurfaceVariant = TextMuted,
    outline = Line,
    outlineVariant = Line,
    primaryContainer = InkHigh,
    onPrimaryContainer = Mint,
    surfaceContainer = InkRaised,
)

private val LabType = Typography(
    displaySmall = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        letterSpacing = (-1.5).sp,
    ),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = Mono, fontSize = 12.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(
        fontFamily = Mono,
        fontSize = 10.sp,
        letterSpacing = 1.2.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun ReconLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LabColors, typography = LabType, content = content)
}
