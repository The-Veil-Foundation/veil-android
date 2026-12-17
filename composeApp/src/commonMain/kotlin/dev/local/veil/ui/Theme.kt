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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
expect fun dynamicColorScheme(darkTheme: Boolean): ColorScheme?

private val FallbackLight = lightColorScheme(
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

private val FallbackDark = darkColorScheme(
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
@Composable
fun OrbitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pitchBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = darkTheme || pitchBlack
    val base = dynamicColorScheme(dark) ?: if (dark) FallbackDark else FallbackLight
    val scheme = if (pitchBlack) pitchBlackScheme(base) else base

    MaterialExpressiveTheme(
        motionScheme = MotionScheme.expressive(),
        colorScheme = animatedColorScheme(scheme),
        typography = orbitTypography(),
        shapes = orbitShapes(),
        content = content,
    )
}

@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    val spec: androidx.compose.animation.core.AnimationSpec<androidx.compose.ui.graphics.Color> =
        if (dev.local.veil.platform.isLowRamDevice()) {
            androidx.compose.animation.core.snap()
        } else {
            androidx.compose.animation.core.tween(
                durationMillis = 200,
                easing = androidx.compose.animation.core.LinearOutSlowInEasing,
            )
        }

    @Composable
    fun animate(color: androidx.compose.ui.graphics.Color) =
        androidx.compose.animation.animateColorAsState(color, spec, label = "theme").value

    return target.copy(
        primary = animate(target.primary),
        onPrimary = animate(target.onPrimary),
        primaryContainer = animate(target.primaryContainer),
        onPrimaryContainer = animate(target.onPrimaryContainer),
        inversePrimary = animate(target.inversePrimary),
        secondary = animate(target.secondary),
        onSecondary = animate(target.onSecondary),
        secondaryContainer = animate(target.secondaryContainer),
        onSecondaryContainer = animate(target.onSecondaryContainer),
        tertiary = animate(target.tertiary),
        onTertiary = animate(target.onTertiary),
        tertiaryContainer = animate(target.tertiaryContainer),
        onTertiaryContainer = animate(target.onTertiaryContainer),
        background = animate(target.background),
        onBackground = animate(target.onBackground),
        surface = animate(target.surface),
        onSurface = animate(target.onSurface),
        surfaceVariant = animate(target.surfaceVariant),
        onSurfaceVariant = animate(target.onSurfaceVariant),
        surfaceTint = animate(target.surfaceTint),
        inverseSurface = animate(target.inverseSurface),
        inverseOnSurface = animate(target.inverseOnSurface),
        error = animate(target.error),
        onError = animate(target.onError),
        errorContainer = animate(target.errorContainer),
        onErrorContainer = animate(target.onErrorContainer),
        outline = animate(target.outline),
        outlineVariant = animate(target.outlineVariant),
        scrim = animate(target.scrim),
        surfaceBright = animate(target.surfaceBright),
        surfaceDim = animate(target.surfaceDim),
        surfaceContainer = animate(target.surfaceContainer),
        surfaceContainerHigh = animate(target.surfaceContainerHigh),
        surfaceContainerHighest = animate(target.surfaceContainerHighest),
        surfaceContainerLow = animate(target.surfaceContainerLow),
        surfaceContainerLowest = animate(target.surfaceContainerLowest),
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
