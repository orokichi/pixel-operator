@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orokichi.pixeloperator.R

private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private val sansFlex = GoogleFont("Google Sans Flex")
private val notoJp = GoogleFont("Noto Sans JP")

private fun flex(vararg weights: FontWeight) = FontFamily(
    weights.map { Font(googleFont = sansFlex, fontProvider = provider, weight = it) }
)

/** Google Sans Flex across the whole weight range (downloadable). Japanese glyphs fall back to the system CJK font. */
val BrandFamily = flex(
    FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black,
)

/** Kept for compatibility with older call sites. */
val BodyFamily = BrandFamily
val DisplayFamily = BrandFamily

/** Long Japanese text (reasoning, logs, explanations). */
val JapaneseFamily = FontFamily(
    Font(googleFont = notoJp, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = notoJp, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = notoJp, fontProvider = provider, weight = FontWeight.Bold),
)

private val base = Typography()

private fun TextStyle.w(weight: FontWeight, tracking: Float? = null) =
    copy(fontFamily = BrandFamily, fontWeight = weight, letterSpacing = tracking?.sp ?: letterSpacing)

/**
 * Baseline styles stay calm (Regular/Medium); the *Emphasized set goes heavy and tight so one element
 * per screen can carry the hierarchy (M3 Expressive "guide attention with typography").
 */
val AppTypography = Typography(
    displayLarge = base.displayLarge.w(FontWeight.Medium, -0.5f),
    displayMedium = base.displayMedium.w(FontWeight.Medium, -0.25f),
    displaySmall = base.displaySmall.w(FontWeight.Medium),
    headlineLarge = base.headlineLarge.w(FontWeight.Medium),
    headlineMedium = base.headlineMedium.w(FontWeight.Medium),
    headlineSmall = base.headlineSmall.w(FontWeight.Medium),
    titleLarge = base.titleLarge.w(FontWeight.Medium),
    titleMedium = base.titleMedium.w(FontWeight.Medium),
    titleSmall = base.titleSmall.w(FontWeight.Medium),
    bodyLarge = base.bodyLarge.w(FontWeight.Normal),
    bodyMedium = base.bodyMedium.w(FontWeight.Normal),
    bodySmall = base.bodySmall.w(FontWeight.Normal),
    labelLarge = base.labelLarge.w(FontWeight.Medium),
    labelMedium = base.labelMedium.w(FontWeight.Medium),
    labelSmall = base.labelSmall.w(FontWeight.Medium),
    displayLargeEmphasized = base.displayLargeEmphasized.w(FontWeight.Black, -1.5f),
    displayMediumEmphasized = base.displayMediumEmphasized.w(FontWeight.ExtraBold, -1f),
    displaySmallEmphasized = base.displaySmallEmphasized.w(FontWeight.ExtraBold, -0.5f),
    headlineLargeEmphasized = base.headlineLargeEmphasized.w(FontWeight.Bold, -0.25f),
    headlineMediumEmphasized = base.headlineMediumEmphasized.w(FontWeight.Bold),
    headlineSmallEmphasized = base.headlineSmallEmphasized.w(FontWeight.Bold),
    titleLargeEmphasized = base.titleLargeEmphasized.w(FontWeight.Bold),
    titleMediumEmphasized = base.titleMediumEmphasized.w(FontWeight.Bold),
    titleSmallEmphasized = base.titleSmallEmphasized.w(FontWeight.Bold),
    bodyLargeEmphasized = base.bodyLargeEmphasized.w(FontWeight.SemiBold),
    bodyMediumEmphasized = base.bodyMediumEmphasized.w(FontWeight.SemiBold),
    bodySmallEmphasized = base.bodySmallEmphasized.w(FontWeight.SemiBold),
    labelLargeEmphasized = base.labelLargeEmphasized.w(FontWeight.Bold),
    labelMediumEmphasized = base.labelMediumEmphasized.w(FontWeight.Bold),
    labelSmallEmphasized = base.labelSmallEmphasized.w(FontWeight.Bold),
)

/** Rounder than baseline: soft containers contrast with the abstract MaterialShapes accents. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
    largeIncreased = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(36.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

// Fallback scheme seeded from the app icon: deep blue (#1B2A8C) to light purple (#B9A8FF).
private val FallbackLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF3446B8), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF), onPrimaryContainer = Color(0xFF0B1667),
    secondary = Color(0xFF5B5D72), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0F9), onSecondaryContainer = Color(0xFF181A2C),
    tertiary = Color(0xFF6E4FC8), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE9DDFF), onTertiaryContainer = Color(0xFF250066),
    error = Color(0xFFBA1A1A), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE3E1EC), onSurfaceVariant = Color(0xFF46464F),
    outline = Color(0xFF777680), outlineVariant = Color(0xFFC7C5D0),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFEFEDF4), surfaceContainerHigh = Color(0xFFE9E7EF),
    surfaceContainerHighest = Color(0xFFE4E1E9),
)

private val FallbackDark: ColorScheme = darkColorScheme(
    primary = Color(0xFFB9C3FF), onPrimary = Color(0xFF14228A),
    primaryContainer = Color(0xFF2B3AA6), onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFC4C4DD), onSecondary = Color(0xFF2D2F42),
    secondaryContainer = Color(0xFF434559), onSecondaryContainer = Color(0xFFE0E0F9),
    tertiary = Color(0xFFD0BCFF), onTertiary = Color(0xFF3C1A98),
    tertiaryContainer = Color(0xFF5535AF), onTertiaryContainer = Color(0xFFE9DDFF),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121318), onBackground = Color(0xFFE4E1E9),
    surface = Color(0xFF121318), onSurface = Color(0xFFE4E1E9),
    surfaceVariant = Color(0xFF46464F), onSurfaceVariant = Color(0xFFC7C5D0),
    outline = Color(0xFF91909A), outlineVariant = Color(0xFF46464F),
    surfaceContainerLowest = Color(0xFF0D0E13), surfaceContainerLow = Color(0xFF1B1B21),
    surfaceContainer = Color(0xFF1F1F25), surfaceContainerHigh = Color(0xFF292A2F),
    surfaceContainerHighest = Color(0xFF34343A),
)

@Composable
fun PixelOperatorTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> FallbackDark
        else -> FallbackLight
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = AppMotion,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}

/**
 * The app's motion scheme for non-composable contexts (AnimatedContent transitionSpec lambdas).
 * Same instance the theme provides, so springs stay consistent.
 */
val AppMotion: MotionScheme = MotionScheme.expressive()
