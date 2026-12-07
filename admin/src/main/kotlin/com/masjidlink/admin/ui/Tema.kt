package com.masjidlink.admin.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Palet MasjidLink: hijau tua sebagai identitas, krem lembut sebagai latar, emas tua sebagai aksen. */
private val SkemaWarna = lightColorScheme(
    primary = Color(0xFF0B3D2E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6EBE1),
    onPrimaryContainer = Color(0xFF062A20),
    secondary = Color(0xFF145C45),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2F0E9),
    onSecondaryContainer = Color(0xFF0B3D2E),
    tertiary = Color(0xFF7A5C12),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF6E9C4),
    onTertiaryContainer = Color(0xFF3D2C00),
    background = Color(0xFFF6F9F7),
    onBackground = Color(0xFF14201B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14201B),
    surfaceVariant = Color(0xFFE6EEE9),
    onSurfaceVariant = Color(0xFF41504A),
    outline = Color(0xFF6F7D76),
    outlineVariant = Color(0xFFC5D0CA),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE4E1),
    onErrorContainer = Color(0xFF5C0F0A),
)

private val BentukSudut = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Tipografi dasar Material, dengan judul lebih tegas dan jarak baris lebih lega agar mudah dibaca. */
private val Huruf = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
)

@Composable
fun TemaMasjidLink(isi: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SkemaWarna, shapes = BentukSudut, typography = Huruf, content = isi)
}
