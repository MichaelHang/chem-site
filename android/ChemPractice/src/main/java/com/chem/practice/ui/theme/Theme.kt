package com.chem.practice.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// 与网页版 index.html :root 变量保持一致
val Brand = Color(0xFF2B7DE9)
val BrandDark = Color(0xFF1C5FB8)
val Green = Color(0xFF2ECC71)
val Red = Color(0xFFE74C3C)
val Orange = Color(0xFFF39C12)
val Bg = Color(0xFFF5F7FA)
val TextPrimary = Color(0xFF1F2A37)
val TextMuted = Color(0xFF7A8794)
val Line = Color(0xFFE6EAEF)

private val LightColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEAFF),
    onPrimaryContainer = BrandDark,
    secondary = Green,
    background = Bg,
    onBackground = TextPrimary,
    surface = Color.White,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFEEF2F7),
    onSurfaceVariant = TextMuted,
    error = Red,
    onError = Color.White,
)

@Composable
fun ChemTheme(content: @Composable () -> Unit) {
    // 网页版是浅色主题，App 一期固定浅色（与 README 中"不做深色模式"一致）
    MaterialTheme(
        colorScheme = LightColors,
        typography = Typography(
            bodyLarge = TextStyle(fontSize = 16.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
            titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
        ),
        content = content,
    )
}
