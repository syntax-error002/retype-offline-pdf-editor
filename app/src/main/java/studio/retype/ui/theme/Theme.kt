package studio.retype.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/* ───────────────────────── Palette ─────────────────────────
 * The answer booklet: cool ruled paper, pale blue rules, blue-black pen
 * ink for every action, margin red reserved for the margin rule, errors
 * and "changed", and the examiner's green tick for "matches".          */

val Ink = Color(0xFF1C2F7A)        // blue-black pen ink
val InkSoft = Color(0xFFC7CEE8)
val InkDeep = Color(0xFF111E57)
val Mint = Color(0xFF1B7A4B)       // examiner's tick
val Ember = Color(0xFFC8262E)      // margin red
val Amber = Color(0xFF8F5400)      // pencil query (≥4.5:1 on white)
val Rule = Color(0xFFC9D6EA)       // ruled line

private val LightScheme = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E7F6),
    onPrimaryContainer = Color(0xFF0E1A4D),
    secondary = Color(0xFF4F5868),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E8EE),
    onSecondaryContainer = Color(0xFF161B24),
    tertiary = Mint,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9EEDF),
    onTertiaryContainer = Color(0xFF0B3A22),
    background = Color(0xFFF7F8F6),
    onBackground = Color(0xFF15181D),
    surface = Color(0xFFF7F8F6),
    onSurface = Color(0xFF15181D),
    surfaceVariant = Color(0xFFE8EBEE),
    onSurfaceVariant = Color(0xFF545B66),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F3F3),
    surfaceContainer = Color(0xFFECEEEF),
    surfaceContainerHigh = Color(0xFFE6E9EB),
    surfaceContainerHighest = Color(0xFFDFE3E6),
    outline = Color(0xFFB4BCC8),
    outlineVariant = Rule,
    error = Ember,
    onError = Color.White,
    errorContainer = Color(0xFFFBE3E3),
    onErrorContainer = Color(0xFF5E0A0E),
    inverseSurface = Color(0xFF1C2027),
    inverseOnSurface = Color(0xFFEEF0F2),
    inversePrimary = Color(0xFFAFC0FF),
    scrim = Color(0xFF0B0E14),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFAFC0FF),
    onPrimary = Color(0xFF0E1A4D),
    primaryContainer = Color(0xFF26387F),
    onPrimaryContainer = Color(0xFFDDE3FF),
    secondary = Color(0xFFB8C0CC),
    onSecondary = Color(0xFF232933),
    secondaryContainer = Color(0xFF2A303A),
    onSecondaryContainer = Color(0xFFDDE2EA),
    tertiary = Color(0xFF7FD3A2),
    onTertiary = Color(0xFF00391F),
    tertiaryContainer = Color(0xFF14432A),
    onTertiaryContainer = Color(0xFFBDEBCC),
    background = Color(0xFF101318),
    onBackground = Color(0xFFE6E9EE),
    surface = Color(0xFF101318),
    onSurface = Color(0xFFE6E9EE),
    surfaceVariant = Color(0xFF262B33),
    onSurfaceVariant = Color(0xFFA9B1BD),
    surfaceContainerLowest = Color(0xFF0B0D11),
    surfaceContainerLow = Color(0xFF161A20),
    surfaceContainer = Color(0xFF1A1E25),
    surfaceContainerHigh = Color(0xFF21262E),
    surfaceContainerHighest = Color(0xFF2A3039),
    outline = Color(0xFF4A525E),
    outlineVariant = Color(0xFF2C3440),
    error = Color(0xFFFF8A8A),
    onError = Color(0xFF5E0A0E),
    errorContainer = Color(0xFF4A1416),
    onErrorContainer = Color(0xFFFFDADA),
    inverseSurface = Color(0xFFE6E9EE),
    inverseOnSurface = Color(0xFF1A1E25),
    inversePrimary = Ink,
    scrim = Color.Black,
)

/** Extra tokens Material doesn't name. */
@Immutable
data class RetypeColors(
    val canvas: Color,        // the desk the pages sit on
    val paperShadow: Color,
    val selection: Color,
    val selectionFill: Color,
    val success: Color,
    val warning: Color,
    val glass: Color,
    val rule: Color,          // ruled line between rows
    val margin: Color,        // the booklet's red margin rule
)

val LocalRetypeColors = staticCompositionLocalOf {
    RetypeColors(Color.Gray, Color.Black, Ink, Ink.copy(alpha = .1f), Mint, Amber, Color.White, Rule, Ember)
}

/* ───────────────────────── Type ─────────────────────────
 * Roboto does the work. Printed booklet labels (masthead, section
 * heads, field labels) use the system condensed cut; numbers are
 * tabular so page counts and sizes line up down the ruled rows.     */

private val Sans = FontFamily.Default
val Printed = FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))
private const val TNUM = "tnum"

private val RetypeTypography = Typography(
    displayLarge = TextStyle(fontFamily = Printed, fontWeight = FontWeight.Bold, fontSize = 48.sp, lineHeight = 52.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = Printed, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-0.4).sp),
    displaySmall = TextStyle(fontFamily = Printed, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.3).sp),
    headlineLarge = TextStyle(fontFamily = Printed, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp),
    headlineMedium = TextStyle(fontFamily = Printed, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.1).sp),
    headlineSmall = TextStyle(fontFamily = Printed, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.15.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp, fontFeatureSettings = TNUM),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp, fontFeatureSettings = TNUM),
    labelSmall = TextStyle(fontFamily = Printed, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp),
)

/** Booklet corners: nearly square, a sheet is a sheet. Only sheets that slide up from the bottom soften. */
private val RetypeShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(6.dp),
)

enum class ThemeMode { System, Light, Dark }

@Composable
fun RetypeTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val scheme: ColorScheme = if (dark) DarkScheme else LightScheme
    val extra = if (dark) RetypeColors(
        canvas = Color(0xFF0B0D11),
        paperShadow = Color.Black,
        selection = Color(0xFFAFC0FF),
        selectionFill = Color(0xFFAFC0FF).copy(alpha = .14f),
        success = Color(0xFF7FD3A2),
        warning = Color(0xFFE9B35C),
        glass = Color(0xFF1A1E25),
        rule = Color(0xFF2C3440),
        margin = Color(0xFFE0585E),
    ) else RetypeColors(
        canvas = Color(0xFFDCE0E4),
        paperShadow = Color(0xFF1B2433),
        selection = Ink,
        selectionFill = Ink.copy(alpha = .08f),
        success = Mint,
        warning = Amber,
        glass = Color.White,
        rule = Rule,
        margin = Ember,
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalRetypeColors provides extra) {
        MaterialTheme(colorScheme = scheme, typography = RetypeTypography, shapes = RetypeShapes, content = content)
    }
}

object RetypeTheme {
    val colors: RetypeColors
        @Composable get() = LocalRetypeColors.current
}
