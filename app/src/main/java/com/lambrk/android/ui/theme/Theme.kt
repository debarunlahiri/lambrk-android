package com.lambrk.android.ui.theme

import androidx.compose.material3.MotionScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.lambrk.android.core.datastore.DarkShade

/** Web design tokens that Material3 doesn't have a slot for. */
@Immutable
data class LambrkColors(
    val background: Color,
    val foreground: Color,
    val card: Color,
    val muted: Color,
    val accent: Color,
    val accent2: Color,
    /** Content color on top of [accent] / [fill]. */
    val onAccent: Color,
    val surface: Color,
    val border: Color,
    val error: Color,
    val success: Color,
) {
    /** Solid brand fill (black in light mode, white in dark mode). */
    val fill: Brush get() = SolidColor(accent)
}

private val LightLambrk = LambrkColors(
    LightBackground,
    LightForeground,
    LightCard,
    LightMuted,
    LightAccent,
    LightAccent2,
    LightOnAccent,
    LightSurface,
    LightBorder,
    LightError,
    LightSuccess
)
private val DarkLambrk = LambrkColors(
    DarkBackground,
    DarkForeground,
    DarkCard,
    DarkMuted,
    DarkAccent,
    DarkAccent2,
    DarkOnAccent,
    DarkSurface,
    DarkBorder,
    DarkError,
    DarkSuccess
)

/** Material 3 Expressive shape scale: rounder corners than baseline M3. */
val LambrkShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

val LocalLambrkColors = staticCompositionLocalOf { LightLambrk }

object Lambrk {
    val colors: LambrkColors @Composable get() = LocalLambrkColors.current
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LambrkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    darkShade: DarkShade = DarkShade.BLACK,
    content: @Composable () -> Unit,
) {
    val c = if (darkTheme) {
        DarkLambrk.copy(
            background = Color(darkShade.background), card = Color(darkShade.card), surface = Color(darkShade.surface),
            border = Color(darkShade.border), muted = Color(darkShade.muted),
        )
    } else LightLambrk
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent, secondary = c.accent2, onSecondary = c.onAccent,
            background = c.background, onBackground = c.foreground, surface = c.background, onSurface = c.foreground,
            surfaceVariant = c.surface, onSurfaceVariant = c.muted, surfaceContainer = c.card,
            surfaceContainerHigh = c.card, surfaceContainerLow = c.card, outline = c.border, outlineVariant = c.border,
            error = c.error,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent, secondary = c.accent2, onSecondary = c.onAccent,
            background = c.background, onBackground = c.foreground, surface = c.background, onSurface = c.foreground,
            surfaceVariant = c.surface, onSurfaceVariant = c.muted, surfaceContainer = c.card,
            surfaceContainerHigh = c.card, surfaceContainerLow = c.card, outline = c.border, outlineVariant = c.border,
            error = c.error,
        )
    }
    CompositionLocalProvider(LocalLambrkColors provides c) {
        // Expressive: components spring and overshoot a little instead of easing to a stop.
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = Typography,
            shapes = LambrkShapes,
            content = content,
        )
    }
}
