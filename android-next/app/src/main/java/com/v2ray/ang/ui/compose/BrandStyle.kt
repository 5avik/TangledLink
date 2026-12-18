package com.v2ray.ang.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R

private val TerminalFont = FontFamily(
    Font(R.font.tngl_terminal_mono_regular, FontWeight.Normal),
    Font(R.font.tngl_terminal_mono_bold, FontWeight.Bold),
)
private val defaults = Typography()
val BrandTypography = Typography(
    displayLarge = defaults.displayLarge.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    displayMedium = defaults.displayMedium.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    displaySmall = defaults.displaySmall.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    headlineLarge = defaults.headlineLarge.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    headlineMedium = defaults.headlineMedium.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    headlineSmall = defaults.headlineSmall.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    titleLarge = defaults.titleLarge.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    titleMedium = defaults.titleMedium.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    titleSmall = defaults.titleSmall.copy(fontFamily = TerminalFont),
    bodyLarge = defaults.bodyLarge.copy(fontFamily = TerminalFont),
    bodyMedium = defaults.bodyMedium.copy(fontFamily = TerminalFont),
    bodySmall = defaults.bodySmall.copy(fontFamily = TerminalFont),
    labelLarge = defaults.labelLarge.copy(fontFamily = TerminalFont, fontWeight = FontWeight.Bold),
    labelMedium = defaults.labelMedium.copy(fontFamily = TerminalFont),
    labelSmall = defaults.labelSmall.copy(fontFamily = TerminalFont)
)
@Composable
fun BrandButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.heightIn(min = 52.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        content = content
    )
}
