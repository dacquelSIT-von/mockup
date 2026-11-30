package com.example.mockup_mobapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

private val CampusBlue = Color(0xFF174A7E)
private val LightColors = lightColorScheme(
    primary = CampusBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEAF7),
    onPrimaryContainer = Color(0xFF102F4F),
    secondary = Color(0xFF52677A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EAF0),
    onSecondaryContainer = Color(0xFF263746),
    background = Color(0xFFFAF9F6),
    onBackground = Color(0xFF1B1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1C1E),
    surfaceVariant = Color(0xFFF0EEE9),
    onSurfaceVariant = Color(0xFF45474A),
    outline = Color(0xFF74777A),
    outlineVariant = Color(0xFFD9D7D2),
    error = Color(0xFFB3261E),
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA8C8EB),
    onPrimary = Color(0xFF12395F),
    primaryContainer = Color(0xFF244F78),
    onPrimaryContainer = Color(0xFFDCEAF7),
    secondary = Color(0xFFB7C9D9),
    onSecondary = Color(0xFF263746),
    secondaryContainer = Color(0xFF3A4D5D),
    onSecondaryContainer = Color(0xFFE3EAF0),
    background = Color(0xFF121416),
    onBackground = Color(0xFFE3E2DF),
    surface = Color(0xFF191C1F),
    onSurface = Color(0xFFE3E2DF),
    surfaceVariant = Color(0xFF292D31),
    onSurfaceVariant = Color(0xFFC4C7CB),
    outline = Color(0xFF8E9296),
    outlineVariant = Color(0xFF45494D),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val AppTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(lineHeight = 24.sp),
        bodyMedium = bodyMedium.copy(lineHeight = 22.sp)
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LostFoundTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

object AppSpacing {
    val screen = 20.dp
    val section = 16.dp
    val element = 8.dp
}
