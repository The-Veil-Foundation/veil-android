package dev.local.veil.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.local.veil.core.ColorTheme

@Composable
expect fun dynamicColorScheme(darkTheme: Boolean): ColorScheme?

private val DefaultLight = lightColorScheme(
    primary = Color(0xFF4944B9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4DFFF),
    onPrimaryContainer = Color(0xFF1A1058),
    secondary = Color(0xFF006B5C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB0F1DD),
    onSecondaryContainer = Color(0xFF00392D),
    tertiary = Color(0xFF914216),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC9),
    onTertiaryContainer = Color(0xFF522D06),
    background = Color(0xFFF8F8FF),
    onBackground = Color(0xFF1A1A29),
    surface = Color(0xFFF8F8FF),
    onSurface = Color(0xFF1A1A29),
    surfaceVariant = Color(0xFFDFE6F0),
    onSurfaceVariant = Color(0xFF424B58),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F0FC),
    surfaceContainer = Color(0xFFEBEAF7),
    surfaceContainerHigh = Color(0xFFE5E3F3),
    surfaceContainerHighest = Color(0xFFDEDDEE),
    outline = Color(0xFF717B88),
    outlineVariant = Color(0xFFC1CAD6),
    inverseSurface = Color(0xFF29313B),
    inverseOnSurface = Color(0xFFECF3FD),
    inversePrimary = Color(0xFFC5BDFF),
    surfaceDim = Color(0xFFD7DFE9),
    surfaceBright = Color(0xFFF8F8FF),
)

private val DefaultDark = darkColorScheme(
    primary = Color(0xFFC5BDFF),
    onPrimary = Color(0xFF241977),
    primaryContainer = Color(0xFF393485),
    onPrimaryContainer = Color(0xFFE4DFFF),
    secondary = Color(0xFF89D8BE),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF005143),
    onSecondaryContainer = Color(0xFFB0F1DD),
    tertiary = Color(0xFFFFB78D),
    onTertiary = Color(0xFF542000),
    tertiaryContainer = Color(0xFF732F06),
    onTertiaryContainer = Color(0xFFFFDCC9),
    background = Color(0xFF11111A),
    onBackground = Color(0xFFE1E8F2),
    surface = Color(0xFF11111A),
    onSurface = Color(0xFFE1E8F2),
    surfaceVariant = Color(0xFF3F4956),
    onSurfaceVariant = Color(0xFFBFC8D6),
    surfaceContainerLowest = Color(0xFF080F17),
    surfaceContainerLow = Color(0xFF191923),
    surfaceContainer = Color(0xFF1E1E2A),
    surfaceContainerHigh = Color(0xFF292936),
    surfaceContainerHighest = Color(0xFF343443),
    outline = Color(0xFF8A94A2),
    outlineVariant = Color(0xFF404957),
    inverseSurface = Color(0xFFE1E8F2),
    inverseOnSurface = Color(0xFF29313B),
    inversePrimary = Color(0xFF4944B9),
    surfaceDim = Color(0xFF11111A),
    surfaceBright = Color(0xFF343E49),
)

private val OceanLight = lightColorScheme(
    primary = Color(0xFF0061A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1E4FF),
    onPrimaryContainer = Color(0xFF001D36),
    secondary = Color(0xFF006A6A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF9CF1F0),
    onSecondaryContainer = Color(0xFF002020),
    tertiary = Color(0xFF535E8E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDDE1FF),
    onTertiaryContainer = Color(0xFF0D1B46),
    background = Color(0xFFF6FAFF),
    onBackground = Color(0xFF181C20),
    surface = Color(0xFFF6FAFF),
    onSurface = Color(0xFF181C20),
    surfaceVariant = Color(0xFFDFE3EB),
    onSurfaceVariant = Color(0xFF42474E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF4FA),
    surfaceContainer = Color(0xFFE9EFF5),
    surfaceContainerHigh = Color(0xFFE3E9EF),
    surfaceContainerHighest = Color(0xFFDDE3EA),
    outline = Color(0xFF72777F),
    outlineVariant = Color(0xFFC2C7CF),
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFF9ECAFF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF00497D),
    onPrimaryContainer = Color(0xFFD1E4FF),
    secondary = Color(0xFF80D5D4),
    onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF004F4F),
    onSecondaryContainer = Color(0xFF9CF1F0),
    tertiary = Color(0xFFBCC5FB),
    onTertiary = Color(0xFF24305C),
    tertiaryContainer = Color(0xFF3B4675),
    onTertiaryContainer = Color(0xFFDDE1FF),
    background = Color(0xFF0F1419),
    onBackground = Color(0xFFE0E2E8),
    surface = Color(0xFF0F1419),
    onSurface = Color(0xFFE0E2E8),
    surfaceVariant = Color(0xFF42474E),
    onSurfaceVariant = Color(0xFFC2C7CF),
    surfaceContainerLowest = Color(0xFF0A0E13),
    surfaceContainerLow = Color(0xFF171C22),
    surfaceContainer = Color(0xFF1B2026),
    surfaceContainerHigh = Color(0xFF252A30),
    surfaceContainerHighest = Color(0xFF30353B),
    outline = Color(0xFF8C9199),
    outlineVariant = Color(0xFF42474E),
)

private val ForestLight = lightColorScheme(
    primary = Color(0xFF1E6B47),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA7F2C5),
    onPrimaryContainer = Color(0xFF002112),
    secondary = Color(0xFF4D6356),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD0E8D8),
    onSecondaryContainer = Color(0xFF0A1F15),
    tertiary = Color(0xFF3C6472),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC0E9FA),
    onTertiaryContainer = Color(0xFF001F28),
    background = Color(0xFFF5FBF5),
    onBackground = Color(0xFF171D19),
    surface = Color(0xFFF5FBF5),
    onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDCE5DD),
    onSurfaceVariant = Color(0xFF404943),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5EF),
    surfaceContainer = Color(0xFFE9EFE9),
    surfaceContainerHigh = Color(0xFFE3E9E3),
    surfaceContainerHighest = Color(0xFFDDE4DE),
    outline = Color(0xFF707972),
    outlineVariant = Color(0xFFC0C9C1),
)

private val ForestDark = darkColorScheme(
    primary = Color(0xFF8CD5AA),
    onPrimary = Color(0xFF003821),
    primaryContainer = Color(0xFF005232),
    onPrimaryContainer = Color(0xFFA7F2C5),
    secondary = Color(0xFFB4CCBC),
    onSecondary = Color(0xFF203529),
    secondaryContainer = Color(0xFF364B3F),
    onSecondaryContainer = Color(0xFFD0E8D8),
    tertiary = Color(0xFFA4CDDD),
    onTertiary = Color(0xFF053542),
    tertiaryContainer = Color(0xFF234C59),
    onTertiaryContainer = Color(0xFFC0E9FA),
    background = Color(0xFF0F1511),
    onBackground = Color(0xFFDFE4DE),
    surface = Color(0xFF0F1511),
    onSurface = Color(0xFFDFE4DE),
    surfaceVariant = Color(0xFF404943),
    onSurfaceVariant = Color(0xFFC0C9C1),
    surfaceContainerLowest = Color(0xFF0A100C),
    surfaceContainerLow = Color(0xFF171D19),
    surfaceContainer = Color(0xFF1B211D),
    surfaceContainerHigh = Color(0xFF252C27),
    surfaceContainerHighest = Color(0xFF303632),
    outline = Color(0xFF8A938C),
    outlineVariant = Color(0xFF404943),
)

private val SunsetLight = lightColorScheme(
    primary = Color(0xFFA23F16),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBCE),
    onPrimaryContainer = Color(0xFF380D00),
    secondary = Color(0xFF77574B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCE),
    onSecondaryContainer = Color(0xFF2C160D),
    tertiary = Color(0xFF6B5E2F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E2A7),
    onTertiaryContainer = Color(0xFF231B00),
    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF221A17),
    surface = Color(0xFFFFF8F6),
    onSurface = Color(0xFF221A17),
    surfaceVariant = Color(0xFFF5DDD5),
    onSurfaceVariant = Color(0xFF53433E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1EC),
    surfaceContainer = Color(0xFFFCEAE3),
    surfaceContainerHigh = Color(0xFFF6E4DD),
    surfaceContainerHighest = Color(0xFFF0DED7),
    outline = Color(0xFF85736D),
    outlineVariant = Color(0xFFD8C2BA),
)

private val SunsetDark = darkColorScheme(
    primary = Color(0xFFFFB599),
    onPrimary = Color(0xFF5C1A00),
    primaryContainer = Color(0xFF812904),
    onPrimaryContainer = Color(0xFFFFDBCE),
    secondary = Color(0xFFE7BDB0),
    onSecondary = Color(0xFF442A20),
    secondaryContainer = Color(0xFF5D4035),
    onSecondaryContainer = Color(0xFFFFDBCE),
    tertiary = Color(0xFFD8C68D),
    onTertiary = Color(0xFF3A3005),
    tertiaryContainer = Color(0xFF52461A),
    onTertiaryContainer = Color(0xFFF5E2A7),
    background = Color(0xFF1A120F),
    onBackground = Color(0xFFF0DED7),
    surface = Color(0xFF1A120F),
    onSurface = Color(0xFFF0DED7),
    surfaceVariant = Color(0xFF53433E),
    onSurfaceVariant = Color(0xFFD8C2BA),
    surfaceContainerLowest = Color(0xFF140D0A),
    surfaceContainerLow = Color(0xFF221A17),
    surfaceContainer = Color(0xFF271E1B),
    surfaceContainerHigh = Color(0xFF322825),
    surfaceContainerHighest = Color(0xFF3D322F),
    outline = Color(0xFFA08D86),
    outlineVariant = Color(0xFF53433E),
)

private val LavenderLight = lightColorScheme(
    primary = Color(0xFF6B4FA2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEBDDFF),
    onPrimaryContainer = Color(0xFF25005A),
    secondary = Color(0xFF635B70),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE9DEF8),
    onSecondaryContainer = Color(0xFF1F182B),
    tertiary = Color(0xFF7E5260),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD9E3),
    onTertiaryContainer = Color(0xFF31101D),
    background = Color(0xFFFEF7FF),
    onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFEF7FF),
    onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF49454E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F1FA),
    surfaceContainer = Color(0xFFF2ECF4),
    surfaceContainerHigh = Color(0xFFECE6EE),
    surfaceContainerHighest = Color(0xFFE6E0E9),
    outline = Color(0xFF7A757F),
    outlineVariant = Color(0xFFCAC4CF),
)

private val LavenderDark = darkColorScheme(
    primary = Color(0xFFD4BBFF),
    onPrimary = Color(0xFF3B1E70),
    primaryContainer = Color(0xFF533788),
    onPrimaryContainer = Color(0xFFEBDDFF),
    secondary = Color(0xFFCDC2DB),
    onSecondary = Color(0xFF342D40),
    secondaryContainer = Color(0xFF4B4358),
    onSecondaryContainer = Color(0xFFE9DEF8),
    tertiary = Color(0xFFF0B7C8),
    onTertiary = Color(0xFF4A2532),
    tertiaryContainer = Color(0xFF643B48),
    onTertiaryContainer = Color(0xFFFFD9E3),
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E0E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    surfaceVariant = Color(0xFF49454E),
    onSurfaceVariant = Color(0xFFCAC4CF),
    surfaceContainerLowest = Color(0xFF0F0D13),
    surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF211F26),
    surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
    outline = Color(0xFF948F99),
    outlineVariant = Color(0xFF49454E),
)

private val MonochromeLight = lightColorScheme(
    primary = Color(0xFF2B2B2E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2E2E6),
    onPrimaryContainer = Color(0xFF161618),
    secondary = Color(0xFF56565B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8E8EC),
    onSecondaryContainer = Color(0xFF1D1D20),
    tertiary = Color(0xFF6B6B70),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEEEEF1),
    onTertiaryContainer = Color(0xFF222226),
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF18181B),
    surface = Color(0xFFFAFAFC),
    onSurface = Color(0xFF18181B),
    surfaceVariant = Color(0xFFE4E4E8),
    onSurfaceVariant = Color(0xFF4C4C52),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3F6),
    surfaceContainer = Color(0xFFEDEDF0),
    surfaceContainerHigh = Color(0xFFE7E7EB),
    surfaceContainerHighest = Color(0xFFE0E0E5),
    outline = Color(0xFF787880),
    outlineVariant = Color(0xFFC8C8CE),
)

private val MonochromeDark = darkColorScheme(
    primary = Color(0xFFE4E4E8),
    onPrimary = Color(0xFF18181B),
    primaryContainer = Color(0xFF39393E),
    onPrimaryContainer = Color(0xFFF2F2F6),
    secondary = Color(0xFFC5C5CC),
    onSecondary = Color(0xFF232327),
    secondaryContainer = Color(0xFF333338),
    onSecondaryContainer = Color(0xFFE4E4E8),
    tertiary = Color(0xFFA8A8B0),
    onTertiary = Color(0xFF1F1F23),
    tertiaryContainer = Color(0xFF2F2F34),
    onTertiaryContainer = Color(0xFFDCDCE2),
    background = Color(0xFF121214),
    onBackground = Color(0xFFEAEAEE),
    surface = Color(0xFF121214),
    onSurface = Color(0xFFEAEAEE),
    surfaceVariant = Color(0xFF3D3D43),
    onSurfaceVariant = Color(0xFFC2C2C9),
    surfaceContainerLowest = Color(0xFF0C0C0E),
    surfaceContainerLow = Color(0xFF19191C),
    surfaceContainer = Color(0xFF1F1F23),
    surfaceContainerHigh = Color(0xFF29292E),
    surfaceContainerHighest = Color(0xFF333339),
    outline = Color(0xFF8C8C94),
    outlineVariant = Color(0xFF424248),
)

internal fun paletteScheme(theme: ColorTheme, dark: Boolean, dynamic: ColorScheme?): ColorScheme = when (theme) {
    ColorTheme.MATERIAL_YOU -> dynamic ?: if (dark) DefaultDark else DefaultLight
    ColorTheme.DEFAULT -> if (dark) DefaultDark else DefaultLight
    ColorTheme.OCEAN -> if (dark) OceanDark else OceanLight
    ColorTheme.FOREST -> if (dark) ForestDark else ForestLight
    ColorTheme.SUNSET -> if (dark) SunsetDark else SunsetLight
    ColorTheme.LAVENDER -> if (dark) LavenderDark else LavenderLight
    ColorTheme.MONOCHROME -> if (dark) MonochromeDark else MonochromeLight
}

private fun pitchBlackScheme(base: ColorScheme): ColorScheme = base.copy(
    background = Color(0xFF000000),
    onBackground = base.onSurface,
    surface = Color(0xFF000000),
    surfaceVariant = base.surfaceContainerHigh,
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0B0B0B),
    surfaceContainer = Color(0xFF131313),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF252525),
    outlineVariant = Color(0xFF373737),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val OrbitMotionScheme = MotionScheme.expressive()
private val OrbitTypography = orbitTypography()
private val OrbitShapes = orbitShapes()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OrbitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorTheme: ColorTheme = ColorTheme.MATERIAL_YOU,
    pitchBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = darkTheme || pitchBlack
    val dynamic = if (colorTheme == ColorTheme.MATERIAL_YOU) dynamicColorScheme(dark) else null
    val scheme = remember(colorTheme, dark, pitchBlack, dynamic) {
        val base = paletteScheme(colorTheme, dark, dynamic)
        if (pitchBlack) pitchBlackScheme(base) else base
    }

    MaterialExpressiveTheme(
        motionScheme = OrbitMotionScheme,
        colorScheme = scheme,
        typography = OrbitTypography,
        shapes = OrbitShapes,
        content = content,
    )
}

internal fun orbitShapes() = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

internal fun orbitTypography(): Typography {
    val base = Typography()

    return base.copy(
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.9).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
        labelMedium = base.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
        labelSmall = base.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    )
}
