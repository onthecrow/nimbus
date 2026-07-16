package com.onthecrow.cmp_animation_playground.spiky

/*
 * Вариант A: РАЗДЕЛЁННЫЕ спайки. Каждый спайк — отдельный бугор со СВОЕЙ шириной (не зависит от
 * «кармана»), граница = max по всем буграм. Ширина = нормальный шаг (2π/число·widthFactor),
 * поэтому появляющийся спайк сразу нормальной ширины и растёт только в высоту → острых нет.
 *
 * Центр спайка = позиция по накопленному присутствию (как в cumulative-модели) → новые спайки
 * появляются МЕЖДУ существующими, а соседи плавно разъезжаются. Плюс:
 *   - jitter (статический разброс, доля шага) — нормализация «с допуском», без ровной решётки;
 *   - режим RIGID (iMode=0): общий поворот iRotation;
 *   - режим INDEPENDENT (iMode=1): у каждого своё ограниченное блуждание (нормализация ~сохраняется).
 *
 * Форма — через SDF (sdRoundBox): rect / rounded-rect / circle / pill. Позиция вдоль периметра —
 * по углу от центра. iMaxSpikes ≤ 20 (предел цикла).
 */

private const val SEPARATED_CORE = """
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
uniform float iMode;        // 0 = RIGID, 1 = INDEPENDENT
uniform float iRotation;    // общий поворот (RIGID)
uniform float iJitter;      // разброс позиций (доля шага)
uniform float iWobbleAmp;   // амплитуда блуждания (доля шага, INDEPENDENT)
uniform float iWobbleSpeed; // скорость блуждания (INDEPENDENT)
uniform float iWidthK;      // ширина спайка относительно шага
uniform float iCollar;      // ширина связующего кольца (px), уже домножена на прогресс активации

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

float slotPresence(int i) {
    float fi = float(i);
    float active = step(fi + 0.5, iMaxSpikes);
    float phaseA = 6.2831853 * fract(fi * 0.6180339);
    float raw = clamp(sin(iCountSpeed * iTime + phaseA) + iBias, 0.0, 1.0);
    float sw = raw * raw * raw * (raw * (raw * 6.0 - 15.0) + 10.0);
    return active * sw;
}

// Макс. вклад бугра (0..iMaxPeakH) в угле ang.
float spikeHeightAt(float ang) {
    float total = 0.0;
    for (int i = 0; i < 20; i++) { total += slotPresence(i); }
    if (total < 0.0001) return 0.0;
    float spacing = 6.2831853 / total;          // нормальный шаг между спайками
    float halfWidth = spacing * 0.5 * iWidthK;
    float maxH = 0.0;
    float prefix = 0.0;
    for (int i = 0; i < 20; i++) {
        float a = slotPresence(i);
        float fi = float(i);
        float baseAngle = 6.2831853 * (prefix + a * 0.5) / total;   // позиция по накопл. присутствию
        float jit = (hash11(fi + 1.7) * 2.0 - 1.0) * iJitter * spacing;
        float wob = sin(iWobbleSpeed * iTime * (0.5 + hash11(fi)) + hash11(fi + 4.1) * 6.2831853) * iWobbleAmp * spacing;
        float center = baseAngle + (1.0 - iMode) * iRotation + jit + iMode * wob;
        float dA = ang - center;
        dA = dA - 6.2831853 * floor((dA + 3.1415926) / 6.2831853);  // в [-π, π]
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

private const val GLOW_MAIN = """
half4 main(float2 fragCoord) {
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

private const val BLUR_MAIN = """
half4 main(float2 fragCoord) {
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

private const val HOLO_MAIN = """
half4 main(float2 fragCoord) {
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

/** Полный исходник шейдера Варианта A для эффекта. */
fun spikeSeparatedShaderSource(effect: SpikeEffect): String = SEPARATED_CORE + when (effect) {
    SpikeEffect.GLOW -> GLOW_MAIN
    SpikeEffect.BLUR -> BLUR_MAIN
    SpikeEffect.HOLO -> HOLO_MAIN
    SpikeEffect.CANVAS -> GLOW_MAIN
}
