package io.github.daepilot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import io.github.daepilot.ui.theme.AmbientMode
import io.github.daepilot.ui.theme.LocalDaeGlassPalette
import io.github.daepilot.ui.theme.LocalHazeState
import io.github.daepilot.ui.theme.LocalLiquidBlurEnabled

/** One squircle scale for every glass panel, so cards, sheets and the dock read
 *  as the same material. Small controls keep their own tighter radius. */
val DaeGlassRadius: Dp = 28.dp
val DaeGlassCardShape: Shape = RoundedCornerShape(DaeGlassRadius)

/** The feature panel at the top of a screen gets one step more curvature. */
val DaeGlassHeroShape: Shape = RoundedCornerShape(34.dp)

/** List rows and floating bars share a tighter step of the same scale. */
val DaeGlassRowShape: Shape = RoundedCornerShape(20.dp)

enum class GlassTier {
    /** Top-level feature surface with strongest backdrop blur and deeper shadow. */
    Hero,

    /** Standard floating glass panel with real-time backdrop blur and diagonal rim. */
    Card,

    /** Inner sub-panel inside a glass card; uses a light fill without competing blur or thick rim. */
    Nested,
}

/** Large, luminous light pools behind the translucent layers so real-time blur
 *  and refraction show rich tonal depth in both OLED dark and light modes. */
@Composable
fun AmbientBackground(
    mode: AmbientMode,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDaeGlassPalette.current
    val cool by animateColorAsState(palette.ambientCool, tween(900), label = "ambientCool")
    val deep by animateColorAsState(palette.ambientDeep, tween(900), label = "ambientDeep")
    val intensity = when (mode) {
        AmbientMode.Running -> 1f
        AmbientMode.Setup -> 0.85f
        AmbientMode.Idle -> 0.55f
    }
    val coolAlpha = (if (palette.isDark) 0.48f else 0.22f) * intensity
    val deepAlpha = (if (palette.isDark) 0.36f else 0.16f) * intensity

    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(palette.baseTop, palette.baseBottom)))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cool.copy(alpha = coolAlpha), Color.Transparent),
                center = Offset(size.width * 0.86f, size.height * 0.06f),
                radius = size.width * 0.92f,
            ),
            radius = size.width * 0.92f,
            center = Offset(size.width * 0.86f, size.height * 0.06f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(deep.copy(alpha = deepAlpha), Color.Transparent),
                center = Offset(size.width * 0.08f, size.height * 0.46f),
                radius = size.width * 0.82f,
            ),
            radius = size.width * 0.82f,
            center = Offset(size.width * 0.08f, size.height * 0.46f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cool.copy(alpha = coolAlpha * 0.72f), Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.88f),
                radius = size.width * 0.78f,
            ),
            radius = size.width * 0.78f,
            center = Offset(size.width * 0.92f, size.height * 0.88f),
        )
        drawRect(
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (palette.isDark) 0.04f else 0.14f),
                    Color.Transparent,
                ),
                endY = size.height * 0.28f,
            ),
        )
    }
}

/** Liquid glass surface: real-time backdrop blur (via [LocalHazeState]), a
 *  translucent gradient tint, and a 45-degree diagonal specular rim. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = DaeGlassCardShape,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    spacing: Dp = 12.dp,
    elevation: Dp = 10.dp,
    tone: Color? = null,
    tier: GlassTier = GlassTier.Card,
    blur: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalDaeGlassPalette.current
    val hazeState = LocalHazeState.current
    val blurEnabled = LocalLiquidBlurEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
        label = "glassPressScale",
    )

    val useBlur = blur && tier != GlassTier.Nested && blurEnabled && hazeState != null
    val effectiveElevation = if (tier == GlassTier.Nested) 0.dp else elevation

    val base = modifier
        .graphicsLayer {
            if (onClick != null) {
                scaleX = pressScale
                scaleY = pressScale
            }
        }
        .then(
            if (effectiveElevation > 0.dp) {
                Modifier.shadow(
                    elevation = effectiveElevation,
                    shape = shape,
                    clip = false,
                    ambientColor = palette.shadow,
                    spotColor = palette.shadow,
                )
            } else {
                Modifier
            },
        )
        .clip(shape)
        .then(
            if (useBlur && hazeState != null) {
                val style = HazeStyle(
                    backgroundColor = MaterialTheme.colorScheme.surface,
                    tints = listOf(
                        HazeTint(
                            if (palette.isDark) {
                                Color.White.copy(alpha = 0.055f)
                            } else {
                                Color.White.copy(alpha = 0.44f)
                            },
                        ),
                    ),
                    blurRadius = if (tier == GlassTier.Hero) 30.dp else 24.dp,
                    noiseFactor = 0.03f,
                    fallbackTint = HazeTint(palette.fallbackTint),
                )
                Modifier.hazeChild(hazeState, style)
            } else if (tier == GlassTier.Nested) {
                Modifier.background(palette.nestedFill)
            } else {
                Modifier.background(Brush.verticalGradient(listOf(palette.glassTop, palette.glassBottom)))
            },
        )
        .then(
            if (tone != null) {
                Modifier.background(tone.copy(alpha = 0.10f))
            } else {
                Modifier
            },
        )
        .then(
            if (pressed && onClick != null) {
                Modifier.background(Color.White.copy(alpha = if (palette.isDark) 0.06f else 0.18f))
            } else {
                Modifier
            },
        )

    val borderBrush = if (tier == GlassTier.Nested) {
        Brush.linearGradient(
            listOf(
                palette.borderTop.copy(alpha = palette.borderTop.alpha * 0.35f),
                palette.borderMid.copy(alpha = 0.02f),
                palette.borderBottom.copy(alpha = palette.borderBottom.alpha * 0.35f),
            ),
        )
    } else {
        Brush.linearGradient(listOf(palette.borderTop, palette.borderMid, palette.borderBottom))
    }

    Column(
        modifier = base
            .border(if (tier == GlassTier.Nested) 0.75.dp else 1.dp, borderBrush, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

@Composable
fun GlassGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
        spacing = 0.dp,
        content = content,
    )
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDaeGlassPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 560f),
        label = "iconButtonScale",
    )
    Box(
        modifier = modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(palette.glassTop, palette.glassBottom)))
            .border(
                1.dp,
                Brush.linearGradient(listOf(palette.borderTop, palette.borderMid, palette.borderBottom)),
                CircleShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
fun GlassAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalDaeGlassPalette.current
    val shape = CircleShape
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 540f),
        label = "glassActionScale",
    )
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.55f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.glassTop, palette.glassBottom)))
            .then(
                if (pressed && enabled) {
                    Modifier.background(Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.22f))
                } else {
                    Modifier
                },
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(palette.borderTop, palette.borderMid, palette.borderBottom)),
                shape,
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GlassSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        spacing = 0.dp,
        elevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { innerTextField ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
    }
}

@Composable
fun DaeChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDaeGlassPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 540f),
        label = "chipScale",
    )
    val topAlpha by animateFloatAsState(
        targetValue = if (selected) {
            if (palette.isDark) 0.22f else 0.88f
        } else {
            if (palette.isDark) 0.06f else 0.42f
        },
        animationSpec = tween(180),
        label = "chipTopAlpha",
    )
    val bottomAlpha by animateFloatAsState(
        targetValue = if (selected) {
            if (palette.isDark) 0.11f else 0.62f
        } else {
            if (palette.isDark) 0.025f else 0.24f
        },
        animationSpec = tween(180),
        label = "chipBottomAlpha",
    )
    val accentTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = if (palette.isDark) 0.16f else 0.10f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(180),
        label = "chipAccentTint",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            if (palette.isDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "chipTextColor",
    )
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(palette.borderTop, palette.borderMid, palette.borderBottom))
    } else {
        Brush.linearGradient(
            listOf(
                palette.borderTop.copy(alpha = palette.borderTop.alpha * 0.35f),
                palette.borderMid.copy(alpha = 0.03f),
                palette.borderBottom.copy(alpha = palette.borderBottom.alpha * 0.35f),
            ),
        )
    }

    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = topAlpha),
                        Color.White.copy(alpha = bottomAlpha),
                    ),
                ),
            )
            .background(accentTint)
            .border(if (selected) 1.dp else 0.75.dp, borderBrush, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
