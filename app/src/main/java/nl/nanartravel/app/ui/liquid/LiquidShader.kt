package nl.nanartravel.app.ui.liquid

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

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
        uniform float4 lensRect;
        uniform float2 lensSpec;
        uniform float2 lumaRange;
        uniform float4 barTint;
        uniform float lightMode;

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

        half3 gradeBackdrop(half3 c, float alphaVal) {
            half3 luma = half3(0.2126, 0.7152, 0.0722);
            half y = dot(c, luma);
            half3 satCol = clamp(mix(half3(y), c, half(saturation)), half3(0.0), half3(alphaVal));
            float ySat = float(dot(satCol, luma));
            float yClamped = clamp(ySat, lumaRange.x * alphaVal, lumaRange.y * alphaVal);
            if (yClamped < ySat - 0.0001) {
                return satCol * half(yClamped / max(ySat, 0.0001));
            } else if (yClamped > ySat + 0.0001) {
                return mix(satCol, half3(alphaVal), half((yClamped - ySat) / max(alphaVal - ySat, 0.0001)));
            }
            return satCol;
        }

        half4 main(float2 p) {
            float2 c = (rect.xy + rect.zw) * 0.5;
            float2 b = max((rect.zw - rect.xy) * 0.5, float2(1.0));
            float2 rel = p - c;
            float d = sdRoundedBox(rel, b, radii);
            if (d > 0.0) return content.eval(p);

            if (refraction <= 0.0001 && curve <= 0.0001 && edge <= 0.0001 &&
                dispersion <= 0.0001 && pressAmt <= 0.001 && lensSpec.x <= 0.001 && debugRim <= 0.5) {
                half4 base = content.eval(p);
                half3 col = gradeBackdrop(base.rgb, float(base.a));
                half outA = base.a;
                if (barTint.a > 0.001) {
                    half tintA = half(barTint.a);
                    col = mix(col, half3(barTint.rgb), tintA);
                    outA = mix(outA, half(1.0), tintA);
                }
                return half4(col, outA);
            }

            float minHalf = min(b.x, b.y);
            float rimPx = max(curve * minHalf, 1.0);
            float t = clamp(1.0 + d / rimPx, 0.0, 1.0);
            float2 n = float2(0.0);
            float bendPx = rimPx * (lightMode >= 0.5 ? 0.65 : 0.5);
            float2 off = rel * refraction * (1.0 - t * t);
            if (t > 0.0) {
                n = sdNormal(rel, b, radii);
                off += n * (t * t * bendPx);
            }

            if (pressAmt > 0.001) {
                float2 dp = p - pressPos;
                if (abs(dp.x) < pressRadius && abs(dp.y) < pressRadius) {
                    float dist = length(dp);
                    if (dist < pressRadius && dist > 0.001) {
                        float w = 1.0 - dist / pressRadius;
                        float bulge = w * w * (3.0 - 2.0 * w) * pressAmt;
                        off += dp * (0.28 * bulge);
                    }
                }
            }

            half4 base = content.eval(p - off);
            float disp = dispersion * (lightMode >= 0.5 ? 1.35 : 1.0);
            half rCh = content.eval(p - off * (1.0 + disp)).r;
            half bCh = content.eval(p - off * (1.0 - disp)).b;
            half3 col = gradeBackdrop(half3(rCh, base.g, bCh), float(base.a));

            if (lightMode < 0.5) {
                if (t > 0.55) {
                    float facing = 0.25 + 0.75 * max(0.0, dot(n, -lightDir));
                    float rimGlow = edge * smoothstep(0.55, 1.0, t) * facing;
                    col += half3(rimGlow) * base.a;
                }
            } else if (t > 0.15) {
                float shadowSide = 0.30 + 0.70 * max(0.0, dot(n, lightDir));
                float bevelBand = smoothstep(0.15, 0.80, t) * (1.0 - 0.55 * smoothstep(0.80, 1.0, t));
                float absorb = clamp(edge * 2.4, 0.14, 0.34) * bevelBand * shadowSide;
                col = mix(col, col * half3(0.52, 0.57, 0.68), half(absorb));

                float lightSide = 0.25 + 0.75 * max(0.0, dot(n, -lightDir));
                float spec = clamp(edge * 2.4, 0.16, 0.45) * smoothstep(0.70, 1.0, t) * lightSide;
                col = mix(col, half3(base.a), half(spec));
            }

            half outA = base.a;
            if (barTint.a > 0.001) {
                half tintA = half(barTint.a);
                col = mix(col, half3(barTint.rgb), tintA);
                outA = mix(outA, half(1.0), tintA);
            }

            if (lensSpec.x > 0.001) {
                float2 cLens = (lensRect.xy + lensRect.zw) * 0.5;
                float2 bLens = max((lensRect.zw - lensRect.xy) * 0.5, float2(1.0));
                float rLens = min(bLens.x, bLens.y);
                float2 relLens = p - cLens;
                float dLens = sdRoundedBox(relLens, bLens, float4(rLens));
                float inLens = smoothstep(0.75, -0.75, dLens) * lensSpec.x;
                if (inLens > 0.001) {
                    float2 minB = rect.xy + float2(1.0);
                    float2 maxB = max(minB, rect.zw - float2(1.0));
                    float2 lensPos = clamp(p - relLens * 0.06 - off, minB, maxB);
                    half4 lensSample = content.eval(lensPos);
                    half3 lensCol = gradeBackdrop(lensSample.rgb, float(lensSample.a));
                    if (lightMode < 0.5) {
                        lensCol = mix(lensCol, half3(lensSample.a), half(lensSpec.y));

                        float lensRimPx = max(rLens * 0.35, 1.0);
                        float tLens = clamp(1.0 + dLens / lensRimPx, 0.0, 1.0);
                        float2 nLens = sdNormal(relLens, bLens, float4(rLens));
                        float lensFacing = 0.25 + 0.75 * max(0.0, dot(nLens, -lightDir));
                        float lensRim = 0.22 * smoothstep(0.5, 1.0, tLens) * lensFacing;
                        lensCol = clamp(lensCol + half3(lensRim) * lensSample.a, half3(0.0), half3(lensSample.a));

                        col = mix(col, lensCol, half(inLens));
                        outA = mix(outA, lensSample.a, half(inLens));
                    } else {
                        if (barTint.a > 0.001) {
                            lensCol = mix(lensCol, half3(barTint.rgb), half(barTint.a * 0.55));
                        }
                        float shadeAmt = clamp(lensSpec.y * 1.15, 0.0, 0.80);
                        lensCol = mix(lensCol, lensCol * half3(0.84, 0.86, 0.90), half(shadeAmt));
                        float lensRimPx = max(rLens * 0.35, 1.0);
                        float tLens = clamp(1.0 + dLens / lensRimPx, 0.0, 1.0);
                        float2 nLens = sdNormal(relLens, bLens, float4(rLens));
                        float lensFacing = 0.25 + 0.75 * max(0.0, dot(nLens, -lightDir));
                        float lensRim = 0.48 * smoothstep(0.55, 1.0, tLens) * lensFacing;
                        lensCol = mix(lensCol, half3(lensSample.a), half(lensRim));
                        float pillEdge = 0.10 * smoothstep(0.82, 1.0, tLens);
                        lensCol = mix(lensCol, lensCol * half3(0.55, 0.60, 0.70), half(pillEdge));
                        col = mix(col, lensCol, half(inLens));
                        outA = mix(outA, max(lensSample.a, half(barTint.a)), half(inLens));
                    }
                }
            }

            if (debugRim > 0.5) {
                col = mix(col, half3(1.0, 0.08, 0.08), half(smoothstep(0.05, 0.7, t) * 0.85));
            }
            return half4(col, outA);
        }
    """

    private var compiled: RuntimeShader? = null
    private val ZeroFour = floatArrayOf(0f, 0f, 0f, 0f)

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
        lensRect: FloatArray = ZeroFour,
        lensAmt: Float = 0f,
        lensLift: Float = 0f,
        lumaRange: ClosedFloatingPointRange<Float> = 0f..1f,
        barTint: Color = Color.Transparent,
        isDark: Boolean = true,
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
        shader.setFloatUniform("lensRect", lensRect[0], lensRect[1], lensRect[2], lensRect[3])
        shader.setFloatUniform("lensSpec", lensAmt, lensLift)
        shader.setFloatUniform("lumaRange", lumaRange.start, lumaRange.endInclusive)
        shader.setFloatUniform("barTint", barTint.red, barTint.green, barTint.blue, barTint.alpha)
        shader.setFloatUniform("lightMode", if (isDark) 0f else 1f)
        val optics = RenderEffect.createRuntimeShaderEffect(shader, "content")
        return if (blur == null) optics else RenderEffect.createChainEffect(optics, blur)
    }
}
