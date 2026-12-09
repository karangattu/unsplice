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

// "Studio ink" palette: warm violet-black surfaces, ultraviolet for primary actions and
// progress, tangerine reserved for ads. Every text pairing passes WCAG AA on every surface
// (weakest is Muted on SurfaceBright at 4.8:1). Keep colors.xml in sync (widget + window).
internal val UnspliceInk = Color(0xFF0C0A10)
internal val UnspliceSurface = Color(0xFF15121B)
internal val UnspliceSurfaceElevated = Color(0xFF201A2B)
internal val UnspliceSurfaceBright = Color(0xFF2C2438)
internal val UnspliceHairline = Color(0x1CFFFFFF)
internal val UnsplicePrimary = Color(0xFFA78BFA)
internal val UnspliceOnPrimary = Color(0xFF1E1240)
internal val UnsplicePrimaryContainer = Color(0xFF2A2148)
internal val UnspliceOnPrimaryContainer = Color(0xFFE3DCFF)
internal val UnspliceTangerine = Color(0xFFFFA04D)
internal val UnspliceOnTangerine = Color(0xFF331A00)
internal val UnspliceTangerineContainer = Color(0xFF3A2110)
internal val UnspliceIvory = Color(0xFFF6F1E7)
internal val UnspliceSecondary = Color(0xFFDCD4EA)
internal val UnspliceSlate = Color(0xFFABA3BE)
internal val UnspliceMuted = Color(0xFF978FA8)
internal val UnspliceOutline = Color(0xFF332B42)
internal val UnspliceOutlineVariant = Color(0xFF241E31)
internal val UnspliceTrack = Color(0xFF3B324D)
internal val UnspliceError = Color(0xFFFF8A80)
internal val UnspliceOnError = Color(0xFF380B08)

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

// Type system: Fraunces (editorial serif) for screen and episode titles, Inter for body
// copy, Space Mono for labels, timestamps and counts. Fonts are OFL-licensed and subset
// to Latin + common punctuation in res/font.
private val UnspliceDisplayFont = FontFamily(
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
    Font(R.font.fraunces_bold, FontWeight.Bold)
)

private val UnspliceSansFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

private val UnspliceMonoFont = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold)
)

private val UnspliceTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = UnspliceDisplayFont,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp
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
        fontFamily = UnspliceMonoFont,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Bold
    ),
    labelMedium = TextStyle(
        fontFamily = UnspliceMonoFont,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelSmall = TextStyle(
        fontFamily = UnspliceMonoFont,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Normal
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
