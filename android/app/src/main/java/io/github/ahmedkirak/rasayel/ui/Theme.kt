package io.github.ahmedkirak.rasayel.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ahmedkirak.rasayel.R

/** Quran text only. UI text stays in the system sans font: calm, modern contrast. */
val QuranFont = FontFamily(Font(R.font.amiri_quran))

/** Two colours Material doesn't name: the gold accent and a soft muted text. */
@Immutable
data class Extra(val gold: Color, val goldSoft: Color, val muted: Color, val hairline: Color, val heroStart: Color, val heroEnd: Color)

val LocalExtra = staticCompositionLocalOf {
    Extra(Color(0xFFB8892E), Color(0xFFF3E6C8), Color(0xFF6B675E), Color(0xFFE4DED1), Color(0xFF0F6B53), Color(0xFF0B4D3C))
}

private val Light: ColorScheme = lightColorScheme(
    primary = Color(0xFF0F6B53),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EEE3),
    onPrimaryContainer = Color(0xFF06372A),
    secondary = Color(0xFFB8892E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E6C8),
    onSecondaryContainer = Color(0xFF3D2C06),
    background = Color(0xFFF6F3EC),
    onBackground = Color(0xFF1C1B18),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFEFEADF),
    onSurfaceVariant = Color(0xFF5E5A51),
    surfaceContainerHighest = Color(0xFFEFEADF),
    surfaceContainerHigh = Color(0xFFF3EFE6),
    surfaceContainer = Color(0xFFF8F5EF),
    outline = Color(0xFFCFC8B8),
    outlineVariant = Color(0xFFE4DED1),
)

private val Dark: ColorScheme = darkColorScheme(
    primary = Color(0xFF74D6B1),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF143D31),
    onPrimaryContainer = Color(0xFFC8F2E0),
    secondary = Color(0xFFE3BD62),
    onSecondary = Color(0xFF3D2C06),
    secondaryContainer = Color(0xFF3A2F16),
    onSecondaryContainer = Color(0xFFF6E3B5),
    background = Color(0xFF0D1110),
    onBackground = Color(0xFFECEAE4),
    surface = Color(0xFF151A18),
    onSurface = Color(0xFFECEAE4),
    surfaceVariant = Color(0xFF1E2522),
    onSurfaceVariant = Color(0xFFB4BDB8),
    surfaceContainerHighest = Color(0xFF232B28),
    surfaceContainerHigh = Color(0xFF1C2320),
    surfaceContainer = Color(0xFF171D1B),
    outline = Color(0xFF3B4542),
    outlineVariant = Color(0xFF29312E),
)

private val LightExtra = Extra(Color(0xFFB8892E), Color(0xFFF3E6C8), Color(0xFF6E6A61), Color(0xFFE6E0D3), Color(0xFF127A5F), Color(0xFF0A4A3A))
private val DarkExtra = Extra(Color(0xFFE3BD62), Color(0xFF3A2F16), Color(0xFF97A19C), Color(0xFF26302C), Color(0xFF145A47), Color(0xFF0B2F26))

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val Type = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = 0.sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Big Quran text in cards and the reader. */
val QuranStyle = TextStyle(fontFamily = QuranFont, fontSize = 23.sp, lineHeight = 46.sp)

fun isDark(setting: String, system: Boolean) = when (setting) {
    "light" -> false
    "dark" -> true
    else -> system
}

@Composable
fun RasayelTheme(setting: String, content: @Composable () -> Unit) {
    val dark = isDark(setting, isSystemInDarkTheme())
    androidx.compose.runtime.CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, shapes = AppShapes, content = content)
    }
}
