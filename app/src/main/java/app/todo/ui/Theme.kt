package app.todo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    background = Color(0xFFF2F2F7),
    surface = Color.White,
    onBackground = Color.Black,
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF8E8E93),
    primary = Color(0xFF007AFF),
    onPrimary = Color.White,
    outline = Color(0xFFC7C7CC),
    outlineVariant = Color(0xFFE5E5EA),
    surfaceVariant = Color(0xFFE5E5EA),
    secondaryContainer = Color.White,
    onSecondaryContainer = Color.Black,
    error = Color(0xFFFF3B30),
)

private val DarkColors = darkColorScheme(
    background = Color.Black,
    surface = Color(0xFF1C1C1E),
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFF8E8E93),
    primary = Color(0xFF0A84FF),
    onPrimary = Color.White,
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFF38383A),
    surfaceVariant = Color(0xFF2C2C2E),
    secondaryContainer = Color(0xFF636366),
    onSecondaryContainer = Color.White,
    error = Color(0xFFFF453A),
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    bodyLarge = TextStyle(fontSize = 17.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun TodoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
