package com.v2ray.ang.ui.compose

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val desktopDark = darkColorScheme(
    background = Color(0xFF061712),
    surface = Color(0xFF0A2019),
    surfaceContainer = Color(0xFF0A2019),
    surfaceContainerLow = Color(0xFF081B15),
    surfaceContainerHigh = Color(0xFF153A2D),
    surfaceVariant = Color(0xFF153A2D),
    outline = Color(0xFFADBBAF),
    outlineVariant = Color(0xFF43675B),
    onBackground = Color(0xFFE6EBE3),
    onSurface = Color(0xFFE6EBE3),
    onSurfaceVariant = Color(0xFFADBBAF),
    primary = Color(0xFF72F9AB),
    onPrimary = Color(0xFF102622),
    primaryContainer = Color(0xFF153A2D),
    onPrimaryContainer = Color(0xFF72F9AB),
    secondary = Color(0xFFADBBAF),
    tertiary = Color(0xFFF4CF8A),
    error = Color(0xFFFFAAA8),
)

internal val desktopLight = lightColorScheme(
    background = Color(0xFFEAFBF1),
    surface = Color(0xFFF2FFF7),
    surfaceContainer = Color.White,
    surfaceContainerLow = Color(0xFFF3F7F5),
    surfaceContainerHigh = Color(0xFFE1EEE7),
    surfaceVariant = Color(0xFFE1EEE7),
    outline = Color(0xFF587067),
    outlineVariant = Color(0xFFB7CCC2),
    onBackground = Color(0xFF162F28),
    onSurface = Color(0xFF162F28),
    onSurfaceVariant = Color(0xFF46615A),
    primary = Color(0xFF00583D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1EEE7),
    onPrimaryContainer = Color(0xFF00583D),
    secondary = Color(0xFF46615A),
    tertiary = Color(0xFF815710),
    error = Color(0xFFA63139),
)

internal val desktopShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp),
)
