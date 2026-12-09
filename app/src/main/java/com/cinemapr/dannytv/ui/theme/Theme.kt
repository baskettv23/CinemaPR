package com.cinemapr.dannytv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF07070C)
val Surface1 = Color(0xFF12121B)
val Surface2 = Color(0xFF1C1C29)
val Orange = Color(0xFFFF6A00)
val OrangeLight = Color(0xFFFF9A3C)
val Cyan = Color(0xFF00F0FF)
val CyanDeep = Color(0xFF00A8B5)
val TextDim = Color(0xFFA3A3B5)
val Danger = Color(0xFFFF3B5C)

val NeonGradient = Brush.horizontalGradient(listOf(Orange, OrangeLight, Cyan))

private val scheme = darkColorScheme(
    primary = Orange,
    onPrimary = Color.Black,
    secondary = Cyan,
    onSecondary = Color.Black,
    background = Bg,
    onBackground = Color.White,
    surface = Surface1,
    onSurface = Color.White,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextDim,
    error = Danger
)

@Composable
fun DannyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
