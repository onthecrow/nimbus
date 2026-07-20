package com.onthecrow.nimbus.shader

import com.onthecrow.nimbus.NimbusEffect

/*
 * The nimbus shader. The body is SHARED across every dialect — only the prologue and main differ:
 *   - AGSL (Android 33+) and SkSL (Skia: iOS, Desktop, Web) use float2/half4 natively;
 *   - GLSL ES 3.0 (the Android fallback below 33) gets them via a #define prologue, plus a Y flip.
 * Keeping one body is what guarantees every backend renders identically: there is no second copy of
 * the maths to drift out of sync.
 *
 * How the ring is built: every spike is a separate bump with its own width, and the boundary is the
 * maximum over all bumps. Spike centres come from accumulated presence, so a new spike appears
 * between the existing ones and its neighbours slide apart. On top of that sit the static jitter and
 * the two motion modes (rigid rotation vs. per-spike drift).
 *
 * Two optimisations, both visually lossless: the loops break early once i >= iMaxSpikes (the
 * remaining slots contribute nothing anyway), and each slot's presence is computed once into a local
 * array instead of twice.
 */

private const val UNIFORMS = """
uniform float2 iResolution;
uniform float iTime;
uniform float3 iColor;
uniform float iAlpha;
uniform float2 iHalfSize;
uniform float iRadius;
uniform float iScale;
uniform float iMaxPeakH;
uniform float iExpo;
uniform float iBias;
uniform float iSizeChangeSpeed;
uniform float iSpawnSpeed;
uniform float iMaxSpikes;
uniform float iIntensity;
uniform float iMotionMode;
uniform float iRotation;
uniform float iJitter;
uniform float iWobbleAmp;
uniform float iWobbleSpeed;
uniform float iWidthK;
uniform float iCollar;
"""

private const val BODY = """
float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

// Height of the tallest spike covering the angle `ang`, in pixels (0..iMaxPeakH).
float spikeHeightAt(float ang) {
    int count = int(iMaxSpikes + 0.5);
    float pres[20];
    float total = 0.0;
    // Pass 1: how present is each slot right now (0 = gone, 1 = fully grown).
    for (int i = 0; i < 20; i++) {
        if (i >= count) break;
        float fi = float(i);
        float phaseA = 6.2831853 * fract(fi * 0.6180339);
        float raw = clamp(sin(iSpawnSpeed * iTime + phaseA) + iBias, 0.0, 1.0);
        float sw = raw * raw * raw * (raw * (raw * 6.0 - 15.0) + 10.0);
        pres[i] = sw;
        total += sw;
    }
    if (total < 0.0001) return 0.0;
    // Spikes share the circle in proportion to their presence, so a fading spike gives its share
    // back to its neighbours and no gap is ever left behind.
    float spacing = 6.2831853 / total;
    float halfWidth = spacing * 0.5 * iWidthK;
    float maxH = 0.0;
    float prefix = 0.0;
    // Pass 2: place every spike and keep the tallest contribution at this angle.
    for (int i = 0; i < 20; i++) {
        if (i >= count) break;
        float a = pres[i];
        float fi = float(i);
        float baseAngle = 6.2831853 * (prefix + a * 0.5) / total;
        float jit = (hash11(fi + 1.7) * 2.0 - 1.0) * iJitter * spacing;
        float wob = sin(iWobbleSpeed * iTime * (0.5 + hash11(fi)) + hash11(fi + 4.1) * 6.2831853) * iWobbleAmp * spacing;
        float center = baseAngle + (1.0 - iMotionMode) * iRotation + jit + iMotionMode * wob;
        float dA = ang - center;
        dA = dA - 6.2831853 * floor((dA + 3.1415926) / 6.2831853);
        float x = dA / max(halfWidth, 0.0001);
        float bump = (abs(x) < 1.0) ? pow(max(cos(1.5707963 * x), 0.0), iExpo) : 0.0;
        float phaseB = 6.2831853 * fract(fi * 0.7548777);
        float sizeOsc = 0.65 + 0.35 * sin(iSizeChangeSpeed * iTime + phaseB);
        // Height also fades with presence, so a spike grows in only and never appears as a needle.
        float h = iMaxPeakH * sizeOsc * smoothstep(0.0, 1.0, a);
        maxH = max(maxH, h * bump);
        prefix += a;
    }
    return maxH;
}
"""

private const val GLOW_PIXEL = """
half4 nimbusPixel(float2 fragCoord) {
    float2 p = fragCoord - 0.5 * iResolution;
    float d = sdRoundBox(p, iHalfSize, iRadius);
    float collar = iCollar;
    float sh = 0.0;
    if (d > -2.0 && d < iMaxPeakH + collar + iScale) {
        sh = spikeHeightAt(atan(p.y, p.x));
    }
    float edge = collar + sh;
    float cov = 1.0 - smoothstep(edge - 2.0, edge + 2.0, d);
    float outside = max(0.0, d - edge);
    // exp() never reaches zero, so on its own the glow keeps tinting the backdrop long after it has
    // stopped being visible as light: at 90px out it is still 10% opaque and clearly a glow, but it
    // is also still ~1% opaque at 200px, where it only shows up as a wash over anything lighter than
    // black. That faint remainder is what reads as a halo, and it spans two to three times the width
    // of the glow proper.
    //
    // So the falloff is cut to exactly zero over 1.5k..3k, k being its own length constant. Below
    // 1.5k — the whole visible part — the exponential is untouched, and past 3k there is nothing
    // left to tint with.
    float k = max(iScale * 0.33, 1.0);
    float glow = exp(-outside / k) * (1.0 - smoothstep(1.5 * k, 3.0 * k, outside));
    float pulse = 0.82 + 0.18 * sin(iTime * 2.0);
    float g = glow * pulse * iIntensity;
    float a = clamp(cov + g * 0.55, 0.0, 1.0) * iAlpha;
    half3 rgb = half3(iColor) * (0.85 + 0.75 * g + 0.35 * cov);
    return half4(rgb * a, a);
}
"""

private const val BLUR_PIXEL = """
half4 nimbusPixel(float2 fragCoord) {
    float2 p = fragCoord - 0.5 * iResolution;
    float d = sdRoundBox(p, iHalfSize, iRadius);
    float collar = iCollar;
    float sh = 0.0;
    if (d > -2.0 && d < iMaxPeakH + collar + iScale) {
        sh = spikeHeightAt(atan(p.y, p.x));
    }
    float edge = collar + sh;
    float bw = max(iScale * 0.30 * iIntensity, 2.0);
    float cov = 1.0 - smoothstep(edge - bw, edge + bw, d);
    float a = cov * cov * iAlpha * 0.95;
    return half4(half3(iColor) * a, a);
}
"""

private const val HOLO_PIXEL = """
half4 nimbusPixel(float2 fragCoord) {
    float2 p = fragCoord - 0.5 * iResolution;
    float d = sdRoundBox(p, iHalfSize, iRadius);
    float ang = atan(p.y, p.x);
    float collar = iCollar;
    float sh = 0.0;
    if (d > -2.0 && d < iMaxPeakH + collar + iScale) {
        sh = spikeHeightAt(ang);
    }
    float edge = collar + sh;
    float cov = 1.0 - smoothstep(edge - 2.0, edge + 2.0, d);
    float hue = fract(ang / 6.2831853 + d / max(iScale * 2.0, 1.0) - iTime * 0.08);
    half3 irid = 0.5 + 0.5 * cos(6.2831853 * (hue + half3(0.0, 0.33, 0.67)));
    half3 rgb = mix(half3(iColor), irid, 0.6 * iIntensity);
    float rim = smoothstep(edge - iScale * 0.14, edge, d) * cov;
    rgb += half3(rim * 0.5 * iIntensity);
    float a = cov * iAlpha;
    return half4(rgb * a, a);
}
"""

private fun pixelFn(effect: NimbusEffect): String = when (effect) {
    NimbusEffect.GLOW -> GLOW_PIXEL
    NimbusEffect.BLUR -> BLUR_PIXEL
    NimbusEffect.HOLO -> HOLO_PIXEL
}

/** AGSL (Android 33+) and SkSL (iOS, Desktop, Web). Their fragCoord origin is the top-left corner. */
internal fun nimbusShaderSource(effect: NimbusEffect): String =
    UNIFORMS + BODY + pixelFn(effect) + """
half4 main(float2 fragCoord) {
    return nimbusPixel(fragCoord);
}
"""

/*
 * GLSL ES 3.0 for the Android fallback below API 33. Differences from AGSL/SkSL:
 *   - it needs #version and precision, and the vector types come from #define (float2 -> vec2,
 *     half4 -> vec4 and so on);
 *   - the Y axis. GL's gl_FragCoord starts at the BOTTOM-left, AGSL's fragCoord at the top-left.
 *     Whether a flip is needed depends on how the result leaves the GPU, so it is a uniform:
 *       * ImageReader/Surface (zero-copy, API 29+): the buffer is stored top-down, so flip (1);
 *       * glReadPixels (API 26-28): it reads bottom-up, which cancels out, so do not flip (0).
 *     Getting this wrong mirrors the effect vertically.
 */
private const val GLSL_PROLOGUE = """#version 300 es
precision highp float;
precision highp int;
#define float2 vec2
#define float3 vec3
#define float4 vec4
#define half2 vec2
#define half3 vec3
#define half4 vec4
#define half float
"""

/** The same effect as GLSL ES 3.0, for off-screen rendering on Android below API 33. */
internal fun nimbusGlslSource(effect: NimbusEffect): String =
    GLSL_PROLOGUE + UNIFORMS + BODY + pixelFn(effect) + """
uniform float iFlipY;
out vec4 fragColorOut;
void main() {
    float y = mix(gl_FragCoord.y, iResolution.y - gl_FragCoord.y, iFlipY);
    fragColorOut = nimbusPixel(vec2(gl_FragCoord.x, y));
}
"""

/** Vertex shader of the GL fallback: one full-screen triangle, generated without any attributes. */
internal const val NIMBUS_GLSL_VERTEX = """#version 300 es
void main() {
    vec2 v = vec2(float((gl_VertexID & 1) << 2) - 1.0, float((gl_VertexID & 2) << 1) - 1.0);
    gl_Position = vec4(v, 0.0, 1.0);
}
"""
