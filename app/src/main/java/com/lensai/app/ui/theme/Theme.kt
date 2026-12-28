package com.lensai.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.lensai.app.settings.Prefs

val Charcoal = Color(0xFF121114)
val CardDark = Color(0xFF1C1A20)
val CardDarkHigh = Color(0xFF26232D)
val CalmPurple = Color(0xFF9B8CFF)
val CalmPurpleDeep = Color(0xFF6E5BE0)
val TextPrimary = Color(0xFFF2F0F5)
val TextSecondary = Color(0xFFA9A3B8)
val Divider = Color(0xFF2C2933)

private val DarkScheme = darkColorScheme(
    primary = CalmPurple,
    onPrimary = Color(0xFF15121C),
    primaryContainer = CalmPurpleDeep,
    onPrimaryContainer = Color(0xFFF2F0F5),
    secondary = Color(0xFF8F87A8),
    onSecondary = Color(0xFF15121C),
    background = Charcoal,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    surfaceVariant = CardDarkHigh,
    onSurfaceVariant = TextSecondary,
    outline = Divider,
    error = Color(0xFFFF8A8A),
)

private val LightScheme = lightColorScheme(
    primary = CalmPurpleDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4DEFF),
    onPrimaryContainer = Color(0xFF241A4D),
    secondary = Color(0xFF5F5878),
    background = Color(0xFFF6F4FA),
    onBackground = Color(0xFF17151C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17151C),
    surfaceVariant = Color(0xFFEDE9F5),
    onSurfaceVariant = Color(0xFF54506A),
    outline = Color(0xFFD6D1E2),
    error = Color(0xFFB3261E),
)

private val LensTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp),
)

@Composable
fun LensTheme(content: @Composable () -> Unit) {
    val mode = Prefs.themeMode(androidx.compose.ui.platform.LocalContext.current)
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val scheme = if (dark) DarkScheme else LightScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = scheme, typography = LensTypography, content = content)
}
