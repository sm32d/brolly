package uk.sume.brolly.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import uk.sume.brolly.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

/** One saturated colour, reserved for things you can press. */
val Coral = Color(0xFFFF5A36)
val Ink = Color(0xFF0B1230)
val Sheet = Color(0xFF121833)
val OnScene = Color(0xFFFFFFFF)
val OnSceneSoft = Color(0xFFE6EBF5)

private val scheme = darkColorScheme(
    primary = Coral,
    onPrimary = Color(0xFF2B0A02),
    surface = Sheet,
    onSurface = Color(0xFFF2F5FB),
    onSurfaceVariant = Color(0xFFC3CBE0),
    background = Ink,
    onBackground = Color(0xFFF2F5FB),
    surfaceContainer = Sheet,
    surfaceContainerHigh = Color(0xFF1A2142),
    outlineVariant = Color(0xFF2E3760),
)

private const val TNUM = "tnum"

private fun style(size: Float, weight: FontWeight, line: Float, tracking: Float = 0f, tnum: Boolean = true) =
    TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp, fontFeatureSettings = if (tnum) TNUM else null)

private val heroFont = FontFamily(
    Font(R.font.space_grotesk, weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(FontVariation.weight(300))),
)

private val type = Typography(
    displayLarge = style(92f, FontWeight.Light, 92f, -2f, tnum = false).copy(fontFamily = heroFont),
    headlineMedium = style(26f, FontWeight.SemiBold, 32f),
    titleLarge = style(21f, FontWeight.SemiBold, 27f),
    titleMedium = style(17f, FontWeight.Medium, 23f),
    bodyLarge = style(19f, FontWeight.Medium, 26f),
    bodyMedium = style(15f, FontWeight.Normal, 21f),
    labelLarge = style(14f, FontWeight.Medium, 20f, 0.1f),
    labelMedium = style(12f, FontWeight.Normal, 16f, 0.1f),
    labelSmall = style(11f, FontWeight.Normal, 14f, 0.1f),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun BrollyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
}
