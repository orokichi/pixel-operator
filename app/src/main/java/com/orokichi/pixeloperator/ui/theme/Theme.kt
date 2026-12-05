@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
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

/** Body / UI text. Japanese glyphs fall back to the system Noto Sans CJK JP. */
val BodyFamily = FontFamily(
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.SemiBold),
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.Bold),
)

/** Display / headline text: Google Sans Flex in its heavy, expressive weights. */
val DisplayFamily = FontFamily(
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.Bold),
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.ExtraBold),
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.Black),
    Font(googleFont = sansFlex, fontProvider = provider, weight = FontWeight.SemiBold),
)

/** Long Japanese text (logs, explanations). */
val JapaneseFamily = FontFamily(
    Font(googleFont = notoJp, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = notoJp, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = notoJp, fontProvider = provider, weight = FontWeight.Bold),
)

private val base = Typography()

private fun TextStyle.display(weight: FontWeight) = copy(fontFamily = DisplayFamily, fontWeight = weight)
private fun TextStyle.body(weight: FontWeight? = null) = copy(fontFamily = BodyFamily, fontWeight = weight ?: fontWeight)

val AppTypography = Typography(
    displayLarge = base.displayLarge.display(FontWeight.Black).copy(letterSpacing = (-1.5).sp),
    displayMedium = base.displayMedium.display(FontWeight.ExtraBold).copy(letterSpacing = (-1).sp),
    displaySmall = base.displaySmall.display(FontWeight.ExtraBold).copy(letterSpacing = (-0.5).sp),
    headlineLarge = base.headlineLarge.display(FontWeight.Bold),
    headlineMedium = base.headlineMedium.display(FontWeight.Bold),
    headlineSmall = base.headlineSmall.display(FontWeight.Bold),
    titleLarge = base.titleLarge.display(FontWeight.SemiBold),
    titleMedium = base.titleMedium.body(FontWeight.SemiBold),
    titleSmall = base.titleSmall.body(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.body(),
    bodyMedium = base.bodyMedium.body(),
    bodySmall = base.bodySmall.body(),
    labelLarge = base.labelLarge.body(FontWeight.SemiBold),
    labelMedium = base.labelMedium.body(FontWeight.Medium),
    labelSmall = base.labelSmall.body(FontWeight.Medium),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixelOperatorTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}
