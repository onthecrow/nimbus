package com.onthecrow.cmp_animation_playground.playground.shader

import com.onthecrow.cmp_animation_playground.playground.OrbShape

/*
 * Shared shader source for all GPU backends.
 *
 * Written in the "SkSL/AGSL" type vocabulary (float2, half3, half4 ...). AGSL is a dialect of
 * SkSL, so the exact same text compiles both with android.graphics.RuntimeShader (Android 33+)
 * and with org.jetbrains.skia.RuntimeEffect (iOS/Skia) unchanged — see [agslSkslSource].
 *
 * For OpenGL the same [orbBody] is wrapped in a GLSL header with #define float2 vec2 and so on
 * (see androidMain/OrbGlSurfaceView.glslSource) — the logic is 1:1, only the "header" changes.
 *
 * Contract: the uniforms `float2 iResolution` and `float iTime` are declared; the function
 * `half4 orbMain(float2 fragCoord, float2 iResolution, float iTime)` returns an opaque color
 * (dark background + orb glow), so alpha compositing/premultiply are not involved.
 */

private const val HELPERS = """
float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}
float fbm(float2 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        s += a * vnoise(p);
        p = p * 2.02;
        a = a * 0.5;
    }
    return s;
}
half3 palette(float t) {
    half3 c0 = half3(0.310, 0.765, 0.969);
    half3 c1 = half3(0.486, 0.302, 1.000);
    half3 c2 = half3(0.878, 0.251, 0.984);
    half3 c3 = half3(0.094, 1.000, 1.000);
    t = fract(t);
    float x = t * 4.0;
    half3 col = mix(c0, c1, clamp(x, 0.0, 1.0));
    col = mix(col, c2, clamp(x - 1.0, 0.0, 1.0));
    col = mix(col, c3, clamp(x - 2.0, 0.0, 1.0));
    col = mix(col, c0, clamp(x - 3.0, 0.0, 1.0));
    return col;
}
"""

private const val RING_BODY = """
    float ang = atan(uv.y, uv.x);
    float w = 0.06 * sin(3.0 * ang + t)
            + 0.04 * sin(5.0 * ang - t * 1.3)
            + 0.05 * sin(2.0 * ang + t * 0.7);
    float ringR = 0.30 * (1.0 + w);
    float d = abs(rad - ringR);
    float core = smoothstep(0.020, 0.0, d);
    float glow = 0.010 / (d * d * 50.0 + 0.02);
    float inten = clamp(core + glow * 0.7, 0.0, 1.6);
    half3 outc = bg + palette(ang / 6.2831853 + t * 0.05) * inten;
"""

private const val BLOB_BODY = """
    float ang = atan(uv.y, uv.x);
    float w = 0.07 * sin(3.0 * ang + t)
            + 0.05 * sin(5.0 * ang - t * 1.1)
            + 0.04 * sin(2.0 * ang - t * 0.6);
    float rr = 0.28 * (1.0 + w);
    float fill = smoothstep(0.02, -0.04, rad - rr);
    float edge = smoothstep(0.07, 0.0, abs(rad - rr));
    half3 col = palette(rad * 1.4 - t * 0.1);
    half3 outc = bg + col * (fill * 0.45 + edge * 0.9);
"""

private const val RINGS_BODY = """
    float ang = atan(uv.y, uv.x);
    half3 outc = bg;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float wob = 0.03 * sin((3.0 + fi) * ang + t * (1.0 + 0.2 * fi))
                  + 0.02 * sin(2.0 * ang - t);
        float rk = (0.12 + 0.07 * fi) * (1.0 + wob);
        float d = abs(rad - rk);
        float glow = 0.006 / (d * d * 80.0 + 0.02);
        outc += palette(fi * 0.25 + t * 0.05) * glow;
    }
"""

private const val DISC_BODY = """
    float2 q = uv * 2.4;
    float2 warp = float2(fbm(q + t * 0.20), fbm(q + float2(5.2, 1.3) - t * 0.15));
    float n = fbm(q + warp * 1.4 + t * 0.10);
    float rr = 0.34 * (1.0 + 0.15 * (n - 0.5));
    float disc = smoothstep(0.02, -0.06, rad - rr);
    float edge = smoothstep(0.05, 0.0, abs(rad - rr));
    half3 col = palette(n + t * 0.05);
    half3 outc = bg + col * disc * (0.35 + 0.65 * n) + palette(n) * edge * 0.5;
"""

private fun shapeBody(shape: OrbShape): String = when (shape) {
    OrbShape.RING -> RING_BODY
    OrbShape.BLOB -> BLOB_BODY
    OrbShape.RINGS -> RINGS_BODY
    OrbShape.DISC -> DISC_BODY
}

/**
 * Dialect-neutral body: helpers + `orbMain`, using only the float2/half3/half4 types that are
 * common to SkSL, AGSL and (via #define) GLSL. All numeric literals are floating-point so that
 * they compile identically under strict GLSL ES.
 */
fun orbBody(shape: OrbShape): String = HELPERS + """
half4 orbMain(float2 fragCoord, float2 iResolution, float iTime) {
    float2 uv = (fragCoord - 0.5 * iResolution) / min(iResolution.x, iResolution.y);
    float t = iTime;
    float rad = length(uv);
    half3 bg = half3(0.02, 0.02, 0.05);
${shapeBody(shape)}
    return half4(outc, 1.0);
}
"""

/** Full source for AGSL (Android) and SkSL/Skia (iOS) — they are identical here. */
fun agslSkslSource(shape: OrbShape): String = """
uniform float2 iResolution;
uniform float iTime;
${orbBody(shape)}
half4 main(float2 fragCoord) {
    return orbMain(fragCoord, iResolution, iTime);
}
"""
