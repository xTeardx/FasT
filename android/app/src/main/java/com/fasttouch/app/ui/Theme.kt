package com.fasttouch.app.ui

import android.graphics.Typeface
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp

/** Google brand colors used by the Circle-to-Search style aurora. */
object Aurora {
    val Blue = Color(0xFF4285F4)
    val Red = Color(0xFFEA4335)
    val Yellow = Color(0xFFFBBC05)
    val Green = Color(0xFF34A853)
}

/** Expressive motion tokens (M3 Expressive "spatial" & "effects" springs). */
object Motion {
    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 380f)
    fun <T> spatialFast(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = 700f)
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)
    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    val offsetSpring: SpringSpec<IntOffset> = spring(dampingRatio = 0.8f, stiffness = 420f)
}

private fun systemFamily(name: String): FontFamily? = try {
    val tf = Typeface.create(name, Typeface.NORMAL)
    if (tf == Typeface.DEFAULT && name != "sans-serif") null else FontFamily(tf)
} catch (_: Exception) {
    null
}

@Composable
private fun rememberTypography(): Typography {
    return remember {
        // Pixel phones ship Google Sans as a product font; fall back to the system default elsewhere.
        val display = systemFamily("google-sans") ?: FontFamily.Default
        val text = systemFamily("google-sans-text") ?: display
        val base = Typography()
        Typography(
            displayLarge = base.displayLarge.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            displayMedium = base.displayMedium.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            displaySmall = base.displaySmall.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            headlineLarge = base.headlineLarge.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            headlineMedium = base.headlineMedium.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            headlineSmall = base.headlineSmall.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            titleLarge = base.titleLarge.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            titleMedium = base.titleMedium.copy(fontFamily = display, fontWeight = FontWeight.Medium),
            titleSmall = base.titleSmall.copy(fontFamily = text, fontWeight = FontWeight.Medium),
            bodyLarge = base.bodyLarge.copy(fontFamily = text),
            bodyMedium = base.bodyMedium.copy(fontFamily = text),
            bodySmall = base.bodySmall.copy(fontFamily = text),
            labelLarge = base.labelLarge.copy(fontFamily = text, fontWeight = FontWeight.Medium),
            labelMedium = base.labelMedium.copy(fontFamily = text, fontWeight = FontWeight.Medium),
            labelSmall = base.labelSmall.copy(fontFamily = text, fontWeight = FontWeight.Medium)
        )
    }
}

val HeroNumberStyle = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp)

private val FallbackDark = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondaryContainer = Color(0xFF2E3A4E),
    onSecondaryContainer = Color(0xFFD6E2FA),
    tertiary = Color(0xFF6DD58C),
    tertiaryContainer = Color(0xFF0F5223),
    onTertiaryContainer = Color(0xFFC4EED0),
    background = Color(0xFF0E0F12),
    surface = Color(0xFF0E0F12),
    surfaceContainerLowest = Color(0xFF0A0B0D),
    surfaceContainerLow = Color(0xFF15171B),
    surfaceContainer = Color(0xFF1B1D22),
    surfaceContainerHigh = Color(0xFF24272D),
    surfaceContainerHighest = Color(0xFF2E3138)
)

private val FallbackLight = lightColorScheme(
    primary = Color(0xFF0B57D0),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49)
)

@Composable
fun FastTouchTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme: ColorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        dark -> FallbackDark
        else -> FallbackLight
    }
    MaterialTheme(colorScheme = scheme, typography = rememberTypography(), content = content)
}
