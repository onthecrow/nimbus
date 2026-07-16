package com.onthecrow.cmp_animation_playground.spiky

/*
 * AGSL/SkSL sources for the "peaks" layer. One layer per pass; layers are composited on top of each
 * other with Compose's standard SrcOver, so the layer alpha works here as well.
 *
 * Radial peak profile (falls to 0 in the "valleys", to 1 at the "peaks"); iExpo controls the sharpness:
 *   r(θ) = iBaseR + iPeakH · pow(0.5 + 0.5·cos(iPeakCount·(θ − iAngle)), iExpo)
 * iAngle = rotation + the layer's phase offset (so the peaks of one land in the valleys of another).
 *
 * Identical for AGSL and SkSL — AGSL is a dialect of SkSL.
 */

private const val CORE = """
uniform float2 iResolution;
uniform float iTime;
uniform float3 iColor;
uniform float iAlpha;
uniform float iButtonR;
uniform float iBaseR;
uniform float iPeakH;
uniform float iPeakCount;
uniform float iExpo;
uniform float iAngle;
uniform float iIntensity;

float spikeEdge(float ang) {
    float c = 0.5 + 0.5 * cos(iPeakCount * (ang - iAngle));
    return iBaseR + iPeakH * pow(c, iExpo);
}
"""

// Glow: the layer body + a soft outer additive halo with a slight pulsation.
private const val GLOW_MAIN = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord - 0.5 * iResolution;
    float rad = length(uv);
    float ang = atan(uv.y, uv.x);
    float rEdge = spikeEdge(ang);
    float cov = 1.0 - smoothstep(rEdge - 2.0, rEdge + 2.0, rad);
    float outside = max(0.0, rad - rEdge);
    float glow = exp(-outside / max(iButtonR * 0.33, 1.0));
    float pulse = 0.82 + 0.18 * sin(iTime * 2.0);
    float g = glow * pulse * iIntensity;
    float a = clamp(cov + g * 0.55, 0.0, 1.0) * iAlpha;
    half3 rgb = half3(iColor) * (0.85 + 0.75 * g + 0.35 * cov);
    return half4(rgb * a, a);
}
"""

// Blur: a very wide soft edge (an analytic "fog").
private const val BLUR_MAIN = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord - 0.5 * iResolution;
    float rad = length(uv);
    float ang = atan(uv.y, uv.x);
    float rEdge = spikeEdge(ang);
    float bw = max(iButtonR * 0.30 * iIntensity, 2.0);
    float cov = 1.0 - smoothstep(rEdge - bw, rEdge + bw, rad);
    float a = cov * cov * iAlpha * 0.95;
    half3 rgb = half3(iColor);
    return half4(rgb * a, a);
}
"""

// Iridescence: a shimmering hue (oil film) + a bright fresnel rim.
private const val HOLO_MAIN = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord - 0.5 * iResolution;
    float rad = length(uv);
    float ang = atan(uv.y, uv.x);
    float rEdge = spikeEdge(ang);
    float cov = 1.0 - smoothstep(rEdge - 2.0, rEdge + 2.0, rad);
    float hue = fract(ang / 6.2831853 + rad / max(iButtonR * 2.0, 1.0) - iTime * 0.08);
    half3 irid = 0.5 + 0.5 * cos(6.2831853 * (hue + half3(0.0, 0.33, 0.67)));
    half3 rgb = mix(half3(iColor), irid, 0.6 * iIntensity);
    float rim = smoothstep(rEdge - iButtonR * 0.14, rEdge, rad) * cov;
    rgb += half3(rim * 0.5 * iIntensity);
    float a = cov * iAlpha;
    return half4(rgb * a, a);
}
"""

/** The full shader source for the effect (for [SpikeEffect.CANVAS] no shader is used). */
fun spikeShaderSource(effect: SpikeEffect): String = CORE + when (effect) {
    SpikeEffect.GLOW -> GLOW_MAIN
    SpikeEffect.BLUR -> BLUR_MAIN
    SpikeEffect.HOLO -> HOLO_MAIN
    SpikeEffect.CANVAS -> GLOW_MAIN // not used, but let it be a valid source
}
