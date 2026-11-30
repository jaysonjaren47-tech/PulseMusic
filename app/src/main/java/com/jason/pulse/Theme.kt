package com.jason.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

data class PulseColors(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val divider: Color,
    val bar: Color,
    val isDark: Boolean,
)

private val AccentPink = Color(0xFFFF2D55)

val DarkPalette = PulseColors(
    background = Color(0xFF0B0B0D),
    surface = Color(0xFF1C1C1E),
    surfaceHigh = Color(0xFF2C2C2E),
    text = Color.White,
    secondary = Color(0xFF9A9AA1),
    accent = AccentPink,
    divider = Color(0xFF2C2C2E),
    bar = Color(0xFF1C1C1E),
    isDark = true,
)

val AmoledPalette = DarkPalette.copy(background = Color.Black, surface = Color(0xFF121214), bar = Color(0xFF151517))

val LightPalette = PulseColors(
    background = Color(0xFFF2F2F7),
    surface = Color.White,
    surfaceHigh = Color(0xFFE5E5EA),
    text = Color.Black,
    secondary = Color(0xFF6C6C70),
    accent = Color(0xFFFF2D55),
    divider = Color(0xFFD1D1D6),
    bar = Color.White,
    isDark = false,
)

val LocalPulseColors = staticCompositionLocalOf { DarkPalette }

val colors: PulseColors
    @Composable get() = LocalPulseColors.current

@Composable
fun PulseTheme(content: @Composable () -> Unit) {
    val dark = when (Prefs.themeMode) {
        "light" -> false
        "dark", "amoled" -> true
        else -> isSystemInDarkTheme()
    }
    val palette = when {
        !dark -> LightPalette
        Prefs.themeMode == "amoled" -> AmoledPalette
        else -> DarkPalette
    }
    CompositionLocalProvider(LocalPulseColors provides palette) {
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            ProvideTextStyle(TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium)) { content() }
        }
    }
}

/** The "liquid glass" look used in the Phone and Messages apps: translucent tint, soft highlight, bright rim. */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), tint: Color = colors.bar): Modifier {
    if (!Prefs.glass) return this.clip(shape).background(tint)
    val dark = colors.isDark
    return this
        .clip(shape)
        .background(tint.copy(alpha = if (dark) 0.78f else 0.82f))
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.12f else 0.35f), Color.Transparent)))
        .border(
            1.dp,
            Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.32f else 0.8f), Color.White.copy(alpha = 0.04f))),
            shape,
        )
}
