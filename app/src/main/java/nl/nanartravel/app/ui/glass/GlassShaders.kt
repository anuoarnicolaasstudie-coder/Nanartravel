package nl.nanartravel.app.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader

/**
 * Liquid glass optics (AGSL), run on the backdrop the glass shows, in that layer's own pixels:
 * - the face is a weak lens: what lies behind is magnified a little toward the middle ([GlassDepth.refraction]);
 * - near the edge the glass curves away, pulling the backdrop inward ([GlassDepth.rim] wide, [GlassDepth.bend] deep);
 * - the bent light splits into its colours a hair ([GlassDepth.dispersion]);
 * - the rim facing the light (top left) is lit from within ([GlassDepth.edge]).
 * Outside the glass shape the backdrop passes unchanged, so the blur margin around it stays clean.
 */
internal object GlassShaders {
    private const val LIQUID = """
        uniform shader content;
        uniform float4 rect;       // the glass in this layer: left, top, right, bottom
        uniform float radius;      // its corner radius
        uniform float rim;         // how wide the curved edge is
        uniform float bend;        // how far the very edge pulls the backdrop in
        uniform float refraction;  // lens power of the face: 0.08 magnifies the middle by 8%
        uniform float dispersion;  // how far red and blue part from green, as a share of the bend
        uniform float edge;        // brightness of the lit rim

        half4 main(float2 p) {
            float2 c = (rect.xy + rect.zw) * 0.5;
            float2 ext = (rect.zw - rect.xy) * 0.5;
            float2 q = abs(p - c) - (ext - radius);
            float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;  // below 0 inside the glass
            if (d > 0.0) return content.eval(p);
            float t = clamp(1.0 + d / max(rim, 1.0), 0.0, 1.0);               // 0 inside, 1 on the rim
            float2 s = sign(p - c);
            float2 n = max(q.x, q.y) > 0.0
                ? normalize(max(q, 0.0) + 0.0001) * s
                : (q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y));          // outward normal of the edge
            float2 off = (p - c) * refraction * (1.0 - t * t) + n * (t * t * bend);
            half4 base = content.eval(p - off);
            half r = content.eval(p - off * (1.0 + dispersion)).r;
            half b = content.eval(p - off * (1.0 - dispersion)).b;
            float facing = 0.55 + 0.45 * dot(n, float2(-0.7071, -0.7071));
            half lit = half(edge * smoothstep(0.5, 1.0, t) * facing) * base.a;
            return half4(half3(r, base.g, b) + lit, base.a);
        }
    """

    private var compiled: RuntimeShader? = null

    /**
     * The optics of [depth] on a backdrop already blurred ([blur] before them, or none). The shader is compiled once
     * and shared: an effect copies its uniforms when made, so the next glass setting its own does not disturb this one.
     * [scale] converts the depth's dp to the layer's pixels (a downsampled layer has fewer); [strength] is the
     * traveller's glass intensity, which bends the clearer glass harder.
     */
    fun liquid(
        depth: GlassDepth,
        rect: FloatArray,
        radius: Float,
        density: Float,
        scale: Float,
        strength: Float,
        blur: RenderEffect? = null,
    ): RenderEffect {
        val shader = compiled ?: RuntimeShader(LIQUID).also { compiled = it }
        shader.setFloatUniform("rect", rect[0], rect[1], rect[2], rect[3])
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("rim", depth.rim.value * density * scale)
        shader.setFloatUniform("bend", depth.bend.value * density * scale * strength)
        shader.setFloatUniform("refraction", depth.refraction * strength)
        shader.setFloatUniform("dispersion", depth.dispersion)
        shader.setFloatUniform("edge", depth.edge)
        val optics = RenderEffect.createRuntimeShaderEffect(shader, "content")
        return if (blur == null) optics else RenderEffect.createChainEffect(optics, blur)
    }
}
