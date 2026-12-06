package io.github.daepilot.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.daepilot.ui.theme.LocalLiquidBlurEnabled
import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val LIQUID_LENS_AGSL = """
    uniform shader composable;
    uniform float2 resolution;
    uniform float cornerRadius;
    uniform float refractionStrength;
    uniform float rimStrength;

    float sdRoundedBox(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + r;
        return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
    }

    half4 main(float2 fragCoord) {
        if (resolution.x <= 1.0 || resolution.y <= 1.0) {
            return composable.eval(fragCoord);
        }
        float2 halfSize = resolution * 0.5;
        float2 p = fragCoord - halfSize;
        float r = min(cornerRadius, min(halfSize.x, halfSize.y));
        float dist = sdRoundedBox(p, halfSize, r);

        if (dist > 0.0) {
            return composable.eval(fragCoord);
        }

        // Edge band: 0 at outer edge, 1 inside the flat center.
        float edgeDepth = clamp(-dist / max(r * 0.65, 12.0), 0.0, 1.0);
        float lensFactor = (1.0 - edgeDepth) * (1.0 - edgeDepth);

        // Outward normal approximation near the rounded rim for convex bending.
        float2 dir = normalize(p + float2(0.0001, 0.0001));
        float2 offset = dir * lensFactor * refractionStrength;
        float2 samplePos = clamp(fragCoord - offset, float2(0.0), resolution - float2(1.0));

        // Subtle chromatic dispersion along the outer rim.
        float2 chromaShift = dir * lensFactor * (refractionStrength * 0.22);
        half rCh = composable.eval(clamp(samplePos + chromaShift, float2(0.0), resolution - float2(1.0))).r;
        half4 base = composable.eval(samplePos);
        half bCh = composable.eval(clamp(samplePos - chromaShift, float2(0.0), resolution - float2(1.0))).b;

        // 45-degree directional specular sheen strictly along the outer 20% rim.
        float2 n = normalize(p / max(halfSize, float2(1.0)));
        float spec = pow(max(0.0, dot(n, normalize(float2(-0.707, -0.707)))), 3.0)
                   + pow(max(0.0, dot(n, normalize(float2(0.707, 0.707)))), 3.5) * 0.40;
        float rimBand = smoothstep(0.76, 0.98, 1.0 - edgeDepth) * rimStrength * spec * base.a;

        half3 rgb = half3(rCh, base.g, bCh) + half3(rimBand);
        return half4(rgb, base.a);
    }
"""

/**
 * Applies an AGSL convex lens refraction and specular rim effect on Android 13+
 * (API 33+, including HyperOS 4). On older APIs or when liquid blur is disabled,
 * this is a zero-cost no-op.
 */
fun Modifier.liquidGlassLens(
    cornerRadius: Dp = 28.dp,
    refraction: Dp = 6.dp,
    rimStrength: Float = 0.22f,
): Modifier = composed {
    val enabled = LocalLiquidBlurEnabled.current
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this
    }
    val density = LocalDensity.current
    val radiusPx = with(density) { cornerRadius.toPx() }
    val refractionPx = with(density) { refraction.toPx() }
    val holder = remember { LiquidShaderHolder() }

    this
        .onSizeChanged { holder.size = it }
        .graphicsLayer {
            val s = holder.size
            if (s.width > 0 && s.height > 0) {
                renderEffect = holder.effectFor(
                    width = s.width.toFloat(),
                    height = s.height.toFloat(),
                    cornerRadius = radiusPx,
                    refraction = refractionPx,
                    rimStrength = rimStrength,
                )
            }
        }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LiquidShaderHolder {
    private val shader = RuntimeShader(LIQUID_LENS_AGSL)
    var size: IntSize = IntSize.Zero

    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedRadius = -1f
    private var cachedRefraction = -1f
    private var cachedRim = -1f
    private var cachedEffect: androidx.compose.ui.graphics.RenderEffect? = null

    fun effectFor(
        width: Float,
        height: Float,
        cornerRadius: Float,
        refraction: Float,
        rimStrength: Float,
    ): androidx.compose.ui.graphics.RenderEffect {
        val current = cachedEffect
        if (current != null &&
            cachedWidth == width &&
            cachedHeight == height &&
            cachedRadius == cornerRadius &&
            cachedRefraction == refraction &&
            cachedRim == rimStrength
        ) {
            return current
        }
        shader.setFloatUniform("resolution", width, height)
        shader.setFloatUniform("cornerRadius", cornerRadius)
        shader.setFloatUniform("refractionStrength", refraction)
        shader.setFloatUniform("rimStrength", rimStrength)
        val created = RenderEffect.createRuntimeShaderEffect(shader, "composable").asComposeRenderEffect()
        cachedWidth = width
        cachedHeight = height
        cachedRadius = cornerRadius
        cachedRefraction = refraction
        cachedRim = rimStrength
        cachedEffect = created
        return created
    }
}
