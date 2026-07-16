package com.onthecrow.nimbus

/*
 * Шейдер «нимба». Тело ОБЩЕЕ для всех диалектов — меняются только пролог и main:
 *   - AGSL (Android 33+) / SkSL (Skia: iOS, Desktop, Web) — нативные float2/half4;
 *   - GLSL ES 3.0 (Android < 33, GL-фолбэк) — через #define-пролог + флип Y.
 * Так математика одна и та же → вид гарантированно идентичен на всех путях.
 *
 * Разделённые спайки-бугры: у каждого своя ширина, граница = max по буграм. Центры по
 * накопленному присутствию (новые появляются между существующими), jitter, режимы RIGID/INDEPENDENT.
 * Оптимизации (визуально 1:1): ранний break при i >= iMaxSpikes; presence считается один раз.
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
uniform float iSizeSpeed;
uniform float iCountSpeed;
uniform float iMaxSpikes;
uniform float iIntensity;
uniform float iMode;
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

float spikeHeightAt(float ang) {
    int count = int(iMaxSpikes + 0.5);
    float pres[20];
    float total = 0.0;
    for (int i = 0; i < 20; i++) {
        if (i >= count) break;
        float fi = float(i);
        float phaseA = 6.2831853 * fract(fi * 0.6180339);
        float raw = clamp(sin(iCountSpeed * iTime + phaseA) + iBias, 0.0, 1.0);
        float sw = raw * raw * raw * (raw * (raw * 6.0 - 15.0) + 10.0);
        pres[i] = sw;
        total += sw;
    }
    if (total < 0.0001) return 0.0;
    float spacing = 6.2831853 / total;
    float halfWidth = spacing * 0.5 * iWidthK;
    float maxH = 0.0;
    float prefix = 0.0;
    for (int i = 0; i < 20; i++) {
        if (i >= count) break;
        float a = pres[i];
        float fi = float(i);
        float baseAngle = 6.2831853 * (prefix + a * 0.5) / total;
        float jit = (hash11(fi + 1.7) * 2.0 - 1.0) * iJitter * spacing;
        float wob = sin(iWobbleSpeed * iTime * (0.5 + hash11(fi)) + hash11(fi + 4.1) * 6.2831853) * iWobbleAmp * spacing;
        float center = baseAngle + (1.0 - iMode) * iRotation + jit + iMode * wob;
        float dA = ang - center;
        dA = dA - 6.2831853 * floor((dA + 3.1415926) / 6.2831853);
        float x = dA / max(halfWidth, 0.0001);
        float bump = (abs(x) < 1.0) ? pow(max(cos(1.5707963 * x), 0.0), iExpo) : 0.0;
        float phaseB = 6.2831853 * fract(fi * 0.7548777);
        float sizeOsc = 0.65 + 0.35 * sin(iSizeSpeed * iTime + phaseB);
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
    float glow = exp(-outside / max(iScale * 0.33, 1.0));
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

/** AGSL (Android 33+) / SkSL (iOS, Desktop, Web). Начало координат — сверху слева. */
internal fun nimbusShaderSource(effect: NimbusEffect): String =
    UNIFORMS + BODY + pixelFn(effect) + """
half4 main(float2 fragCoord) {
    return nimbusPixel(fragCoord);
}
"""

/*
 * GLSL ES 3.0 для Android-фолбэка (< 33). Отличия от AGSL/SkSL:
 *   - #version/precision и типы через #define (float2 → vec2, half4 → vec4 и т.д.);
 *   - Y-ориентация. У GL gl_FragCoord начинается СНИЗУ слева, у AGSL — сверху слева. Но нужный
 *     флип зависит от способа вывода, поэтому он вынесен в uniform iFlipY:
 *       * ImageReader/Surface (zero-copy, 29+): буфер лежит сверху вниз → флип НУЖЕН (iFlipY=1);
 *       * glReadPixels (26–28): чтение идёт снизу вверх и само компенсирует → флип НЕ нужен (0).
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

/** Тот же эффект на GLSL ES 3.0 (Android < 33, offscreen GL). */
internal fun nimbusGlslSource(effect: NimbusEffect): String =
    GLSL_PROLOGUE + UNIFORMS + BODY + pixelFn(effect) + """
uniform float iFlipY;
out vec4 fragColorOut;
void main() {
    float y = mix(gl_FragCoord.y, iResolution.y - gl_FragCoord.y, iFlipY);
    fragColorOut = nimbusPixel(vec2(gl_FragCoord.x, y));
}
"""

/** Вершинный шейдер GL-фолбэка: полноэкранный треугольник, без атрибутов. */
internal const val NIMBUS_GLSL_VERTEX = """#version 300 es
void main() {
    vec2 v = vec2(float((gl_VertexID & 1) << 2) - 1.0, float((gl_VertexID & 2) << 1) - 1.0);
    gl_Position = vec4(v, 0.0, 1.0);
}
"""
