package com.unsplice

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Refined slate-charcoal palette: neutral dark surfaces, muted teal primary harmonized
// with the app mark, warm muted amber reserved for ad breaks. Every text pairing passes
// WCAG AA on every surface. Keep colors.xml in sync (widget + window).
internal val UnspliceInk = Color(0xFF0E1013)
internal val UnspliceSurface = Color(0xFF16191E)
internal val UnspliceSurfaceElevated = Color(0xFF1F242B)
internal val UnspliceSurfaceBright = Color(0xFF282E37)
internal val UnspliceHairline = Color(0x17FFFFFF)
internal val UnsplicePrimary = Color(0xFF52B2A9)
internal val UnspliceOnPrimary = Color(0xFF081E1C)
internal val UnsplicePrimaryContainer = Color(0xFF162C2B)
internal val UnspliceOnPrimaryContainer = Color(0xFFCBECE8)
internal val UnspliceTangerine = Color(0xFFE0A458)
internal val UnspliceOnTangerine = Color(0xFF261906)
internal val UnspliceTangerineContainer = Color(0xFF2B2216)
internal val UnspliceIvory = Color(0xFFF2F4F7)
internal val UnspliceSecondary = Color(0xFFD0D5DD)
internal val UnspliceSlate = Color(0xFFA0AAB8)
internal val UnspliceMuted = Color(0xFF919BA9)
internal val UnspliceOutline = Color(0xFF2E3540)
internal val UnspliceOutlineVariant = Color(0xFF222730)
internal val UnspliceTrack = Color(0xFF323945)
internal val UnspliceError = Color(0xFFF08080)
internal val UnspliceOnError = Color(0xFF2E0B0B)

private val UnspliceColorScheme = darkColorScheme(
    primary = UnsplicePrimary,
    onPrimary = UnspliceOnPrimary,
    primaryContainer = UnsplicePrimaryContainer,
    onPrimaryContainer = UnspliceOnPrimaryContainer,
    secondary = UnspliceSecondary,
    onSecondary = UnspliceInk,
    secondaryContainer = UnspliceSurfaceElevated,
    onSecondaryContainer = UnspliceIvory,
    tertiary = UnspliceTangerine,
    onTertiary = UnspliceOnTangerine,
    background = UnspliceInk,
    onBackground = UnspliceIvory,
    surface = UnspliceSurface,
    onSurface = UnspliceIvory,
    surfaceVariant = UnspliceSurfaceElevated,
    onSurfaceVariant = UnspliceSlate,
    outline = UnspliceOutline,
    outlineVariant = UnspliceOutlineVariant,
    error = UnspliceError,
    onError = UnspliceOnError
)

// Type system: Plus Jakarta Sans for screen and episode titles, Inter for body copy,
// controls, and tabular labels. Fonts are OFL-licensed and subset to Latin + common punctuation.
private val UnspliceDisplayFont = FontFamily(
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
)

private val UnspliceSansFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

private val UnspliceTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = UnspliceDisplayFont,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = UnspliceDisplayFont,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = UnspliceSansFont,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = UnspliceSansFont,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = UnspliceSansFont,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = UnspliceSansFont,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = UnspliceSansFont,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontFamily = UnspliceSansFont,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontFamily = UnspliceSansFont,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

private val UnspliceShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
internal fun UnspliceTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = UnspliceColorScheme,
        typography = UnspliceTypography,
        shapes = UnspliceShapes,
        content = content
    )
}
