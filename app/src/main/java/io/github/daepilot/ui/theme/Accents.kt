package io.github.daepilot.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A curated accent set: three brand tones plus the wallpaper hue. Neutrals
 *  stay neutral for every choice; only interactive emphasis changes colour. */
enum class AccentChoice(
    val id: String,
    val label: String,
    val hue: Float,
    val isMonochrome: Boolean = false,
) {
    GLACIER("glacier", "冰川蓝", 196f),
    OBSIDIAN("obsidian", "高级黑", 0f, isMonochrome = true),
    FOREST("forest", "森林绿", 158f),
    OCEAN("ocean", "海蓝", 208f),
    INDIGO("indigo", "靛紫", 243f),
    SYSTEM("system", "跟随壁纸", 0f),
    ;

    val swatch: Color
        get() = when {
            isSystem -> Color.Transparent
            isMonochrome -> Color(0xFF1E2024)
            else -> Color.hsl(hue, ACCENT_SATURATION, LIGHT_PRIMARY_LIGHTNESS)
        }

    val isSystem: Boolean
        get() = this == SYSTEM

    companion object {
        fun fromId(id: String?): AccentChoice =
            entries.firstOrNull { it.id == id } ?: FOREST

        /** Pastel wallpapers have no reliable hue, so the theme falls back to forest. */
        fun wallpaperHue(context: Context, dark: Boolean): Float? {
            val primary = if (dark) {
                dynamicDarkColorScheme(context).primary
            } else {
                dynamicLightColorScheme(context).primary
            }
            if (colorSaturation(primary) < 0.08f) return null
            return colorHue(primary)
        }
    }
}

internal fun colorHue(color: Color): Float {
    val r = color.red
    val g = color.green
    val b = color.blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    if (delta < 1e-5f) return 0f
    val hue = when (maxC) {
        r -> (g - b) / delta + if (g < b) 6f else 0f
        g -> (b - r) / delta + 2f
        else -> (r - g) / delta + 4f
    }
    return (hue * 60f) % 360f
}

internal fun colorSaturation(color: Color): Float {
    val maxC = max(color.red, max(color.green, color.blue))
    val minC = min(color.red, min(color.green, color.blue))
    val lightness = (maxC + minC) / 2f
    val delta = maxC - minC
    if (delta < 1e-5f) return 0f
    return delta / (1f - abs(2f * lightness - 1f)).coerceAtLeast(1e-5f)
}

internal fun accentScheme(hue: Float, dark: Boolean, monochrome: Boolean = false): ColorScheme =
    when {
        monochrome && dark -> darkObsidianScheme()
        monochrome -> lightObsidianScheme()
        dark -> darkAccentScheme(hue)
        else -> lightAccentScheme(hue)
    }

private const val ACCENT_SATURATION = 0.56f
private const val LIGHT_PRIMARY_LIGHTNESS = 0.32f
private const val DARK_PRIMARY_LIGHTNESS = 0.72f

private fun lightObsidianScheme(): ColorScheme = lightColorScheme(
    primary = Color(0xFF1C1E22),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E6EA),
    onPrimaryContainer = Color(0xFF121316),
    inversePrimary = Color(0xFFD6D9DF),
    secondary = Color(0xFF555961),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9EAEE),
    onSecondaryContainer = Color(0xFF181A1D),
    tertiary = Color(0xFF6E737D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFECEDF0),
    onTertiaryContainer = Color(0xFF181A1D),
    background = Color(0xFFF3F4F6),
    onBackground = Color(0xFF121316),
    surface = Color(0xFFFBFBFC),
    onSurface = Color(0xFF121316),
    surfaceVariant = Color(0xFFE7E8EC),
    onSurfaceVariant = Color(0xFF5F646D),
    surfaceTint = Color(0xFF1C1E22),
    inverseSurface = Color(0xFF23252A),
    inverseOnSurface = Color(0xFFF3F4F6),
    error = ErrorLight,
    onError = Color.White,
    errorContainer = Color(0xFFF6E0DD),
    onErrorContainer = Color(0xFF4A0F0A),
    outline = Color(0xFFC5C7CE),
    outlineVariant = Color(0xFFE1E2E6),
    scrim = Color.Black,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE4E5E9),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9F9FB),
    surfaceContainer = Color(0xFFF2F3F6),
    surfaceContainerHigh = Color(0xFFECEEF2),
    surfaceContainerHighest = Color(0xFFE5E7EC),
)

private fun darkObsidianScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFFE8EAEE),
    onPrimary = Color(0xFF101114),
    primaryContainer = Color(0xFF282B30),
    onPrimaryContainer = Color(0xFFE8EAEE),
    inversePrimary = Color(0xFF1C1E22),
    secondary = Color(0xFFA5AAB3),
    onSecondary = Color(0xFF101114),
    secondaryContainer = Color(0xFF1E2025),
    onSecondaryContainer = Color(0xFFE3E5EA),
    tertiary = Color(0xFFB8BDC6),
    onTertiary = Color(0xFF101114),
    tertiaryContainer = Color(0xFF212429),
    onTertiaryContainer = Color(0xFFE4E6EB),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF0F2F5),
    surface = Color(0xFF0B0C0E),
    onSurface = Color(0xFFF0F2F5),
    surfaceVariant = Color(0xFF17191C),
    onSurfaceVariant = Color(0xFF9AA0AA),
    surfaceTint = Color(0xFFE8EAEE),
    inverseSurface = Color(0xFFF0F2F5),
    inverseOnSurface = Color(0xFF101114),
    error = ErrorDark,
    onError = Color(0xFF3A0B08),
    errorContainer = Color(0xFF5A1D18),
    onErrorContainer = Color(0xFFF6DDD9),
    outline = Color(0xFF393C42),
    outlineVariant = Color(0xFF222428),
    scrim = Color.Black,
    surfaceBright = Color(0xFF222429),
    surfaceDim = Color(0xFF050506),
    surfaceContainerLowest = Color(0xFF070809),
    surfaceContainerLow = Color(0xFF0B0C0E),
    surfaceContainer = Color(0xFF101114),
    surfaceContainerHigh = Color(0xFF16181C),
    surfaceContainerHighest = Color(0xFF1C1F24),
)

private fun lightAccentScheme(h: Float): ColorScheme {
    val primary = Color.hsl(h, ACCENT_SATURATION, LIGHT_PRIMARY_LIGHTNESS)
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = Color.hsl(h, 0.26f, 0.90f),
        onPrimaryContainer = Color.hsl(h, 0.36f, 0.17f),
        inversePrimary = Color.hsl(h, 0.34f, 0.72f),
        secondary = Color(0xFF5E6461),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE9EAE7),
        onSecondaryContainer = Color(0xFF1A1C1B),
        tertiary = Color(0xFF747A76),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFECEDEA),
        onTertiaryContainer = Color(0xFF1A1C1B),
        background = Color(0xFFF4F4F1),
        onBackground = Color(0xFF17191A),
        surface = Color(0xFFFBFBF9),
        onSurface = Color(0xFF17191A),
        surfaceVariant = Color(0xFFE9E9E6),
        onSurfaceVariant = Color(0xFF6B716D),
        surfaceTint = primary,
        inverseSurface = Color(0xFF2A2D2C),
        inverseOnSurface = Color(0xFFF2F3F0),
        error = ErrorLight,
        onError = Color.White,
        errorContainer = Color(0xFFF6E0DD),
        onErrorContainer = Color(0xFF4A0F0A),
        outline = Color(0xFFC9CBC7),
        outlineVariant = Color(0xFFE3E4E1),
        scrim = Color.Black,
        surfaceBright = Color.White,
        surfaceDim = Color(0xFFE6E6E2),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAFAF8),
        surfaceContainer = Color(0xFFF4F4F1),
        surfaceContainerHigh = Color(0xFFEEEFEC),
        surfaceContainerHighest = Color(0xFFE8E9E6),
    )
}

private fun darkAccentScheme(h: Float): ColorScheme {
    val primary = Color.hsl(h, 0.50f, DARK_PRIMARY_LIGHTNESS)
    return darkColorScheme(
        primary = primary,
        onPrimary = Color.hsl(h, 0.30f, 0.12f),
        primaryContainer = Color.hsl(h, 0.24f, 0.22f),
        onPrimaryContainer = primary,
        inversePrimary = Color.hsl(h, ACCENT_SATURATION, LIGHT_PRIMARY_LIGHTNESS),
        secondary = Color(0xFFA6ACA8),
        onSecondary = Color(0xFF111312),
        secondaryContainer = Color(0xFF212522),
        onSecondaryContainer = Color(0xFFE2E5E1),
        tertiary = Color(0xFFB9C0BB),
        onTertiary = Color(0xFF111312),
        tertiaryContainer = Color(0xFF232825),
        onTertiaryContainer = Color(0xFFE3E6E2),
        background = Color(0xFF090A0A),
        onBackground = Color(0xFFECEEEA),
        surface = Color(0xFF0F1110),
        onSurface = Color(0xFFECEEEA),
        surfaceVariant = Color(0xFF1A1D1C),
        onSurfaceVariant = Color(0xFF9AA09C),
        surfaceTint = primary,
        inverseSurface = Color(0xFFECEEEA),
        inverseOnSurface = Color(0xFF111312),
        error = ErrorDark,
        onError = Color(0xFF3A0B08),
        errorContainer = Color(0xFF5A1D18),
        onErrorContainer = Color(0xFFF6DDD9),
        outline = Color(0xFF3B3F3D),
        outlineVariant = Color(0xFF242827),
        scrim = Color.Black,
        surfaceBright = Color(0xFF232624),
        surfaceDim = Color(0xFF080909),
        surfaceContainerLowest = Color(0xFF0B0C0C),
        surfaceContainerLow = Color(0xFF0E100F),
        surfaceContainer = Color(0xFF121413),
        surfaceContainerHigh = Color(0xFF171A18),
        surfaceContainerHighest = Color(0xFF1D211F),
    )
}

/** The ambient mesh needs a second, cooler hue next to the accent; two pools of
 *  the same colour read as a flat vignette instead of light bending through glass. */
private fun ambientCounter(scheme: ColorScheme, dark: Boolean, monochrome: Boolean): Color =
    if (monochrome) {
        if (dark) Color(0xFF6B778D) else Color(0xFF8C97AC)
    } else {
        Color.hsl(
            hue = (colorHue(scheme.primary) + 46f) % 360f,
            saturation = if (dark) 0.58f else 0.62f,
            lightness = if (dark) 0.54f else 0.64f,
        )
    }

/** High-translucency glass palette: deep OLED blacks in dark mode and airy
 *  crystalline whites in light mode, paired with diagonal specular rims so
 *  backdrop blur and AGSL refraction carry the depth. */
internal fun glassPalette(
    scheme: ColorScheme,
    dark: Boolean,
    monochrome: Boolean = false,
): DaeGlassPalette {
    val coolPool = if (monochrome) {
        if (dark) Color(0xFF94A3B8) else Color(0xFFA0AEC0)
    } else {
        scheme.primary
    }
    val deepPool = ambientCounter(scheme, dark = dark, monochrome = monochrome)
    return if (dark) {
        DaeGlassPalette(
            isDark = true,
            baseTop = Color(0xFF000000),
            baseBottom = Color(0xFF06080B),
            ambientCool = coolPool,
            ambientDeep = deepPool,
            glassTop = Color.White.copy(alpha = 0.11f),
            glassBottom = Color.White.copy(alpha = 0.04f),
            nestedFill = Color.White.copy(alpha = 0.055f),
            borderTop = Color.White.copy(alpha = 0.42f),
            borderMid = Color.White.copy(alpha = 0.07f),
            borderBottom = Color.White.copy(alpha = 0.18f),
            innerHighlight = Color.White.copy(alpha = 0.28f),
            shadow = Color.Black.copy(alpha = 0.55f),
            glow = coolPool.copy(alpha = 0.38f),
            dockTint = Color(0xFF0A0C10).copy(alpha = 0.24f),
            fallbackTint = Color(0xFF14161A).copy(alpha = 0.90f),
            success = SuccessDark,
            warning = WarningDark,
        )
    } else {
        DaeGlassPalette(
            isDark = false,
            baseTop = Color(0xFFF4F6FA),
            baseBottom = Color(0xFFE8ECF4),
            ambientCool = coolPool,
            ambientDeep = deepPool,
            glassTop = Color.White.copy(alpha = 0.62f),
            glassBottom = Color.White.copy(alpha = 0.42f),
            nestedFill = Color.Black.copy(alpha = 0.035f),
            borderTop = Color.White.copy(alpha = 0.95f),
            borderMid = Color.White.copy(alpha = 0.28f),
            borderBottom = Color.White.copy(alpha = 0.58f),
            innerHighlight = Color.White.copy(alpha = 0.78f),
            shadow = Color.Black.copy(alpha = 0.08f),
            glow = coolPool.copy(alpha = 0.16f),
            dockTint = Color.White.copy(alpha = 0.36f),
            fallbackTint = Color.White.copy(alpha = 0.90f),
            success = SuccessLight,
            warning = WarningLight,
        )
    }
}
