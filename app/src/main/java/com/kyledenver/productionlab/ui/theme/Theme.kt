package com.kyledenver.productionlab.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kyledenver.productionlab.R

/** Names and values match the color variables in the Figma file. */
object Colors {
    val Ink = Color(0xFF06302A)
    val InkSoft = Color(0xFF3D625A)
    val Mint = Color(0xFF2FD6A3)
    val MintPale = Color(0xFFC9F5E4)
    val MintDeep = Color(0xFF08705A)
    val Pine = Color(0xFF053A31)
    val PineLight = Color(0xFF0A5A4A)
    val Ground = Color(0xFFEEFBF6)
    val Sun = Color(0xFFFFD34D)
    val OnPineSoft = Color(0xFFB5E6D6)
}

private val Inter = FontFamily(
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)
private val InstrumentSerif = FontFamily(Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic))

object Type {
    private fun inter(size: Int, weight: FontWeight, line: Double = 1.25, spacing: Double = 0.0) = TextStyle(
        fontFamily = Inter, fontWeight = weight, fontSize = size.sp, lineHeight = (size * line).sp,
        letterSpacing = spacing.em, color = Colors.Ink, fontFeatureSettings = "tnum",
    )

    val Title = inter(34, FontWeight.SemiBold, 1.15, -0.04)
    val TitleAccent = TextStyle(
        fontFamily = InstrumentSerif, fontStyle = FontStyle.Italic, fontSize = 41.sp, lineHeight = 46.sp,
        letterSpacing = (-0.02).em, color = Colors.MintDeep,
    )
    val NumberXL = inter(58, FontWeight.SemiBold, 1.1, -0.05)
    val NumberL = inter(31, FontWeight.SemiBold, 1.1, -0.04)
    val NumberM = inter(19, FontWeight.SemiBold, 1.2, -0.02)
    val Heading = inter(17, FontWeight.SemiBold, 1.25, -0.015)
    val Body = inter(15, FontWeight.Medium, 1.35)
    val Label = inter(15, FontWeight.SemiBold, 1.25, -0.01)
    val Small = inter(13, FontWeight.Medium, 1.38)
}

@Composable
fun ProductionLabTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Colors.Pine, onPrimary = Color.White,
        primaryContainer = Colors.MintPale, onPrimaryContainer = Colors.Ink,
        secondary = Colors.MintDeep, onSecondary = Color.White,
        secondaryContainer = Colors.MintPale, onSecondaryContainer = Colors.Ink,
        tertiary = Colors.MintDeep, onTertiary = Color.White,
        tertiaryContainer = Colors.MintPale, onTertiaryContainer = Colors.Ink,
        background = Colors.Ground, onBackground = Colors.Ink,
        surface = Colors.Ground, onSurface = Colors.Ink, onSurfaceVariant = Colors.InkSoft,
        surfaceContainerLow = Colors.Ground, surfaceContainer = Colors.Ground,
        surfaceContainerHigh = Colors.Ground, surfaceContainerHighest = Color.White,
        outline = Colors.MintDeep, outlineVariant = Colors.MintPale,
    ),
    typography = MaterialTheme.typography.copy(
        bodyLarge = Type.Body, bodyMedium = Type.Body, bodySmall = Type.Small,
        titleLarge = Type.NumberM, titleMedium = Type.Heading, labelLarge = Type.Label, labelMedium = Type.Small,
    ),
    content = content,
)
