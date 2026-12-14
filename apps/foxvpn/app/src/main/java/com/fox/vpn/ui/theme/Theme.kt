package com.fox.vpn.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fox.vpn.store.Settings

private val LightColors = lightColorScheme(
    primary = FoxOrange,
    onPrimary = FoxWhite,
    primaryContainer = FoxCoral,
    onPrimaryContainer = FoxInk,
    secondary = FoxTeal,
    onSecondary = FoxWhite,
    secondaryContainer = FoxGreen,
    onSecondaryContainer = FoxInk,
    background = FoxCream,
    onBackground = FoxInk,
    surface = FoxWhite,
    onSurface = FoxInk,
    surfaceVariant = FoxCream,
    onSurfaceVariant = FoxGray,
    error = FoxRed,
)

private val DarkColors = darkColorScheme(
    primary = HappViolet,
    onPrimary = FoxWhite,
    primaryContainer = FoxOrangeDim,
    onPrimaryContainer = FoxWhite,
    secondary = HappMint,
    onSecondary = Color(0xFF0B0E15),
    background = HappBackground,
    onBackground = HappText,
    surface = HappSurface,
    onSurface = HappText,
    surfaceVariant = HappSurfaceHigh,
    onSurfaceVariant = HappTextDim,
    error = HappRed,
)

private val FoxTypography = Typography(
    headlineLarge = Typography().headlineLarge.copy(fontWeight = FontWeight.Bold),
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyMedium = Typography().bodyMedium,
    labelSmall = Typography().labelSmall.copy(fontSize = 11.sp),
)

private val FoxShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun FoxTheme(
    settings: Settings = Settings(),
    content: @Composable () -> Unit,
) {
    val dark = when (settings.themeMode) {
        Settings.THEME_DARK -> true
        Settings.THEME_LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val activity = context as? Activity
    androidx.compose.runtime.LaunchedEffect(dark) {
        val window = activity?.window ?: return@LaunchedEffect
        val decor = window.decorView
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val insetsController = window.insetsController
            insetsController?.setSystemBarsAppearance(
                if (dark) 0 else android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
            )
        } else {
            @Suppress("DEPRECATION")
            decor.systemUiVisibility =
                if (dark) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = FoxTypography,
        shapes = FoxShapes,
        content = content,
    )
}
