package com.onthecrow.cmp_animation_playground.spiky

/*
 * AGSL/SkSL для «спайков вокруг произвольной формы» (rect / rounded-rect / circle / pill).
 *
 * Вместо радиуса используется SDF формы: sdRoundBox(p) даёт расстояние до границы скруглённого
 * прямоугольника (отрицательное внутри). Спайки выдавливают границу наружу ВДОЛЬ НОРМАЛИ (по SDF):
 * спайковая кромка лежит там, где d == collar + spikeHeight(ang). Позиция спайка вдоль периметра
 * берётся по углу от центра — для прямоугольника длинным сторонам достаётся больший угловой
 * диапазон, поэтому распределение получается разумным.
 *
 * Модель количества/появления/размера — та же cumulative-раскладка, что в SpikeMorphShaderSource
 * (веса через smootherstep, MAX_SLOTS = 20). Для круга (iRadius == iScale, квадратный iHalfSize)
 * сводится к прежней радиальной версии.
 */

private const val SHAPE_CORE = """
uniform float2 iResolution;
uniform float iTime;
uniform float3 iColor;
uniform float iAlpha;
uniform float2 iHalfSize;
uniform float iRadius;
uniform float iScale;
uniform float iMaxPeakH;
uniform float iExpo;
uniform float iRotation;
uniform float iBias;
uniform float iSizeSpeed;
uniform float iCountSpeed;
uniform float iMaxSpikes;
uniform float iIntensity;
uniform float iCollar;      // ширина связующего кольца (px), уже домножена на прогресс активации

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float slotWeight(int i) {
    float fi = float(i);
    float active = step(fi + 0.5, iMaxSpikes);
    float phaseA = 6.2831853 * fract(fi * 0.6180339);
    float raw = clamp(sin(iCountSpeed * iTime + phaseA) + iBias, 0.0, 1.0);
    float sw = raw * raw * raw * (raw * (raw * 6.0 - 15.0) + 10.0);
    return active * sw;
}

// Высота спайка (0..iMaxPeakH) в угловой позиции ang — cumulative-раскладка (карман по накопл. весу).
float spikeHeightAt(float ang) {
    float total = 0.0;
    for (int i = 0; i < 20; i++) { total += slotWeight(i); }
    if (total < 0.0001) return 0.0;
    float target = fract((ang - iRotation) / 6.2831853) * total;
    float acc = 0.0;
    float h = 0.0;
    for (int i = 0; i < 20; i++) {
        float w = slotWeight(i);
        float phaseB = 6.2831853 * fract(float(i) * 0.7548777);
        float sizeOsc = 0.65 + 0.35 * sin(iSizeSpeed * iTime + phaseB);
        float inCell = step(acc, target) * step(target, acc + w) * step(0.00001, w);
        float within = (target - acc) / max(w, 0.00001);
        // Вариант B: узкие карманы (малый w) → ниже экспонента → круглая вершина, не острая.
        float expoEff = mix(0.6, iExpo, w * w);
        float bump = pow(max(sin(3.1415926 * within), 0.0), expoEff);
        h = mix(h, iMaxPeakH * sizeOsc * smoothstep(0.0, 1.0, w) * bump, inCell);
        acc += w;
    }
    return h;
}

// Дистанция спайковой кромки для фрагмента: возвращает (d, edge) через out-параметры не умеем,
// поэтому кромку считаем в main. Здесь — только вспомогательное.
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

/** Полный исходник SDF-шейдера спайков для эффекта (CANVAS-путь у формы-модификатора не поддержан). */
fun spikeShapeShaderSource(effect: SpikeEffect): String = SHAPE_CORE + when (effect) {
    SpikeEffect.GLOW -> GLOW_MAIN
    SpikeEffect.BLUR -> BLUR_MAIN
    SpikeEffect.HOLO -> HOLO_MAIN
    SpikeEffect.CANVAS -> GLOW_MAIN
}
