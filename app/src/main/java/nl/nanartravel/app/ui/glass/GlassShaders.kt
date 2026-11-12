package nl.nanartravel.app.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi

/**
 * The rim lens of liquid glass: near its edge the glass bends what lies behind it inward, as a thick pane does, and
 * splits the colours a hair at the very rim. Applied to the already blurred backdrop, in the blur layer's own pixels.
 * Android 13+ (AGSL); below that the glass simply has no lens.
 */
internal object GlassShaders {
    private const val LENS = """
        uniform shader content;
        uniform float4 rect;   // the glass in this layer: left, top, right, bottom
        uniform float radius;  // its corner radius
        uniform float rim;     // how wide the bending edge is
        uniform float bend;    // how far the very edge pulls the backdrop in

        half4 main(float2 p) {
            float2 centre = (rect.xy + rect.zw) * 0.5;
            float2 ext = (rect.zw - rect.xy) * 0.5;
            float2 q = abs(p - centre) - (ext - radius);
            float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;  // below 0 inside the glass
            float t = clamp(1.0 + d / rim, 0.0, 1.0);                          // 0 well inside, 1 on the rim
            float2 dir = (p - centre) / max(length(p - centre), 1.0);
            float2 o = dir * (t * t * bend);
            half4 base = content.eval(p - o);
            half r = content.eval(p - o * 1.3).r;
            half b = content.eval(p - o * 0.7).b;
            return half4(r, base.g, b, base.a);
        }
    """

    private var compiled: RuntimeShader? = null

    /**
     * A blur followed by the lens. The shader is compiled once and shared: an effect copies its uniforms when made,
     * so the next glass setting its own does not disturb this one.
     */
    fun lensAfter(blur: RenderEffect, rect: FloatArray, radius: Float, rim: Float, bend: Float): RenderEffect =
        RenderEffect.createChainEffect(lens(rect, radius, rim, bend), blur)

    /** The lens alone, for a backdrop that is blurred already (a sheet over the blurred app). */
    fun lens(rect: FloatArray, radius: Float, rim: Float, bend: Float): RenderEffect {
        val shader = compiled ?: RuntimeShader(LENS).also { compiled = it }
        shader.setFloatUniform("rect", rect[0], rect[1], rect[2], rect[3])
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("rim", rim)
        shader.setFloatUniform("bend", bend)
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }
}
