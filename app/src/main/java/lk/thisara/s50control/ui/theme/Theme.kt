package lk.thisara.s50control.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Brand palette
val Indigo = Color(0xFF4F46E5)
val IndigoDark = Color(0xFF3730A3)
val Sky = Color(0xFF0EA5E9)
val Teal = Color(0xFF0D9488)
val Emerald = Color(0xFF10B981)
val Violet = Color(0xFF7C3AED)
val Fuchsia = Color(0xFFC026D3)
val Amber = Color(0xFFF59E0B)
val Orange = Color(0xFFF97316)
val Rose = Color(0xFFE11D48)
val Slate = Color(0xFF475569)

// Signal quality
val Good = Color(0xFF16A34A)
val Fair = Color(0xFFF59E0B)
val Poor = Color(0xFFDC2626)

/** Gradient used for each section header. */
object Gradients {
    val Home = listOf(Indigo, Sky)
    val Wifi = listOf(Teal, Sky)
    val Xray = listOf(Violet, Fuchsia)
    val Messages = listOf(Orange, Rose)
    val Data = listOf(Emerald, Teal)
    val More = listOf(Slate, Indigo)
    val Login = listOf(IndigoDark, Indigo, Sky)
}

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Teal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    tertiary = Violet,
    error = Rose,
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2F7),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF312E81),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF2DD4BF),
    secondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFFA78BFA),
    error = Color(0xFFFB7185),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1F2937),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1F2937),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

/** True when the app is drawn in dark mode (follows the Appearance setting, not only the system). */
val LocalIsDark = staticCompositionLocalOf { false }

/** mode: "system", "light" or "dark". */
@Composable
fun S50Theme(mode: String = "system", content: @Composable () -> Unit) {
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalIsDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
