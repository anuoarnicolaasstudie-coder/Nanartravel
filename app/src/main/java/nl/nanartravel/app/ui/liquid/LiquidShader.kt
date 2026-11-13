package nl.nanartravel.app.ui.liquid

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.ui.geometry.Offset

/**
 * AGSL optics for liquid glass:
 * - [sdRoundedBox] drives rounded rect, capsule (radius = minHalf), and circle shapes;
 * - face magnification via `refraction`, curved rim pull via `curve`;
 * - chromatic R/B split via `dispersion`, Rec. 709 `saturation` in-shader;
 * - directional specular rim from [LiquidLight] (`lightDir`) + `edge`;
 * - local droplet bulge around (`pressPos`, `pressAmt`, `pressRadius`);
 * - optional `debugRim` red tint for [LiquidLab].
 */
internal object LiquidShader {
    private const val SOURCE = """
        uniform shader content;
        uniform float4 rect;
        uniform float4 radii;
        uniform float refraction;
        uniform float curve;
        uniform float dispersion;
        uniform float saturation;
        uniform float edge;
        uniform float2 lightDir;
        uniform float2 pressPos;
        uniform float pressAmt;
        uniform float pressRadius;
        uniform float debugRim;

        float sdRoundedBox(float2 p, float2 b, float4 r) {
            r.xy = (p.x > 0.0) ? r.xy : r.zw;
            r.x  = (p.y > 0.0) ? r.x  : r.y;
            float2 q = abs(p) - b + r.x;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
        }

        float2 sdNormal(float2 p, float2 b, float4 r) {
            float eps = 1.0;
            float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
            float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
            float2 g = float2(dx, dy);
            float len = length(g);
            return len > 0.0001 ? g / len : float2(0.0, -1.0);
        }

        half4 main(float2 p) {
            float2 c = (rect.xy + rect.zw) * 0.5;
            float2 b = max((rect.zw - rect.xy) * 0.5, float2(1.0));
            float2 rel = p - c;
            float d = sdRoundedBox(rel, b, radii);
            if (d > 0.0) return content.eval(p);

            float minHalf = min(b.x, b.y);
            float rimPx = max(curve * minHalf, 1.0);
            float t = clamp(1.0 + d / rimPx, 0.0, 1.0);
            float2 n = sdNormal(rel, b, radii);

            float bendPx = rimPx * 0.5;
            float2 off = rel * refraction * (1.0 - t * t) + n * (t * t * bendPx);

            if (pressAmt > 0.001) {
                float2 dp = p - pressPos;
                float dist = length(dp);
                if (dist < pressRadius && dist > 0.001) {
                    float w = 1.0 - dist / pressRadius;
                    float bulge = w * w * (3.0 - 2.0 * w) * pressAmt;
                    off += dp * (0.28 * bulge);
                }
            }

            half4 base = content.eval(p - off);
            half rCh = content.eval(p - off * (1.0 + dispersion)).r;
            half bCh = content.eval(p - off * (1.0 - dispersion)).b;
            half3 col = half3(rCh, base.g, bCh);

            half3 luma = half3(0.2126, 0.7152, 0.0722);
            col = mix(half3(dot(col, luma)), col, half(saturation));

            float facing = 0.25 + 0.75 * max(0.0, dot(n, -lightDir));
            float rimGlow = edge * smoothstep(0.55, 1.0, t) * facing;
            col += half3(rimGlow) * base.a;

            if (debugRim > 0.5) {
                col = mix(col, half3(1.0, 0.08, 0.08), half(smoothstep(0.05, 0.7, t) * 0.85));
            }
            return half4(col, base.a);
        }
    """

    private var compiled: RuntimeShader? = null

    fun createEffect(
        rect: FloatArray,
        radii: FloatArray,
        refraction: Float,
        curve: Float,
        dispersion: Float,
        saturation: Float,
        edge: Float,
        lightDir: Offset,
        pressPos: Offset,
        pressAmt: Float,
        pressRadiusPx: Float,
        debugRim: Boolean,
        blur: RenderEffect?,
    ): RenderEffect {
        val shader = compiled ?: RuntimeShader(SOURCE).also { compiled = it }
        shader.setFloatUniform("rect", rect[0], rect[1], rect[2], rect[3])
        shader.setFloatUniform("radii", radii[0], radii[1], radii[2], radii[3])
        shader.setFloatUniform("refraction", refraction)
        shader.setFloatUniform("curve", curve)
        shader.setFloatUniform("dispersion", dispersion)
        shader.setFloatUniform("saturation", saturation)
        shader.setFloatUniform("edge", edge)
        shader.setFloatUniform("lightDir", lightDir.x, lightDir.y)
        shader.setFloatUniform("pressPos", pressPos.x, pressPos.y)
        shader.setFloatUniform("pressAmt", pressAmt)
        shader.setFloatUniform("pressRadius", pressRadiusPx.coerceAtLeast(1f))
        shader.setFloatUniform("debugRim", if (debugRim) 1f else 0f)
        val optics = RenderEffect.createRuntimeShaderEffect(shader, "content")
        return if (blur == null) optics else RenderEffect.createChainEffect(optics, blur)
    }
}
