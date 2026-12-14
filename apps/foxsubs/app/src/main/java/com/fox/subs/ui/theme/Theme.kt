package com.fox.subs.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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

val Teal = Color(0xFF00A896)
val TealDark = Color(0xFF026873)
val TealLight = Color(0xFF7FD8CE)
val FoxOrange = Color(0xFFFF6B35)
val Cream = Color(0xFFF4F7F5)
val Ink = Color(0xFF1F2A2E)
val Gray = Color(0xFF7C8A88)
val White = Color(0xFFFFFFFF)
val Green = Color(0xFF2EC4B6)
val Red = Color(0xFFE63946)
val Amber = Color(0xFFF4A100)

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = White,
    primaryContainer = TealLight,
    onPrimaryContainer = Ink,
    secondary = FoxOrange,
    onSecondary = White,
    background = Cream,
    onBackground = Ink,
    surface = White,
    onSurface = Ink,
    surfaceVariant = Cream,
    onSurfaceVariant = Gray,
    error = Red,
)

private val DarkColors = darkColorScheme(
    primary = Teal,
    onPrimary = White,
    secondary = FoxOrange,
    onSecondary = White,
    background = Color(0xFF12181A),
    onBackground = White,
    surface = Color(0xFF1C2426),
    onSurface = White,
    surfaceVariant = Color(0xFF182022),
    onSurfaceVariant = Gray,
    error = Red,
)

private val SubsTypography = Typography(
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

private val SubsShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SubsTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = SubsTypography,
        shapes = SubsShapes,
        content = content,
    )
}

@Composable
fun statusColor(status: com.fox.subs.model.SubStatus): Color = when (status) {
    com.fox.subs.model.SubStatus.ACTIVE -> Green
    com.fox.subs.model.SubStatus.EXPIRED -> Red
    com.fox.subs.model.SubStatus.EXHAUSTED -> Amber
    com.fox.subs.model.SubStatus.SUSPENDED -> Gray
}
