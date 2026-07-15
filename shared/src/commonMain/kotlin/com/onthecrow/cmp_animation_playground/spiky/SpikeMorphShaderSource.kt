package com.onthecrow.cmp_animation_playground.spiky

/*
 * AGSL/SkSL для морф-кнопки. Спайки НЕ на фиксированных слотах: угловая ширина «кармана»
 * каждого слота пропорциональна его весу w, поэтому исчезающий спайк (w→0) схлопывается в ноль
 * и соседи затягивают дыру — без пустот.
 *
 *   w_i    = clamp(sin(iCountSpeed·t + phaseAᵢ) + iBias, 0, 1)  — присутствие/вес слота (морф количества);
 *   total  = Σ w_i;  положение по кругу p∈[0,1) → target = p·total;
 *   карман i занимает [acc, acc+w_i); within — координата внутри кармана [0,1);
 *   bump   = pow(sin(π·within), iExpo)  — форма спайка (0 на краях кармана → шов гладкий);
 *   sizeᵢ  = 0.65 + 0.35·sin(iSizeSpeed·t + phaseBᵢ)  — индивидуальная высота активных спайков.
 *
 * Высота = iMaxPeakH · sizeᵢ · smoothstep(w_i) · bump → спайк появляется/исчезает на высоте 0.
 * MAX_SLOTS = 20 (const в цикле); iMaxSpikes ≤ 20. iBias/iRotation считаются на CPU с учётом Easing.
 */

private const val MORPH_CORE = """
uniform float2 iResolution;
uniform float iTime;
uniform float3 iColor;
uniform float iAlpha;
uniform float iButtonR;
uniform float iBaseR;
uniform float iMaxSpikes;
uniform float iExpo;
uniform float iMaxPeakH;
uniform float iRotation;
uniform float iBias;
uniform float iSizeSpeed;
uniform float iCountSpeed;
uniform float iIntensity;

float slotWeight(int i) {
    float fi = float(i);
    float active = step(fi + 0.5, iMaxSpikes);
    float phaseA = 6.2831853 * fract(fi * 0.6180339);
    float raw = clamp(sin(iCountSpeed * iTime + phaseA) + iBias, 0.0, 1.0);
    // smootherstep: нулевые скорость И ускорение на краях 0/1 → карман плавно растёт/схлопывается,
    // соседи разъезжаются/съезжаются без рывка.
    float sw = raw * raw * raw * (raw * (raw * 6.0 - 15.0) + 10.0);
    return active * sw;
}

float spikeEdge(float ang, float rad) {
    // Дешёвый ранний выход вне кольца со спайками (под кнопкой / далеко снаружи).
    if (rad < iBaseR - iMaxPeakH - 1.0 || rad > iBaseR + iMaxPeakH + iButtonR) {
        return iBaseR;
    }
    float total = 0.0;
    for (int i = 0; i < 20; i++) {
        total += slotWeight(i);
    }
    if (total < 0.0001) return iBaseR;

    float target = fract((ang - iRotation) / 6.2831853) * total;
    float acc = 0.0;
    float extra = 0.0;
    for (int i = 0; i < 20; i++) {
        float w = slotWeight(i);
        float phaseB = 6.2831853 * fract(float(i) * 0.7548777);
        float sizeOsc = 0.65 + 0.35 * sin(iSizeSpeed * iTime + phaseB);
        float inCell = step(acc, target) * step(target, acc + w) * step(0.00001, w);
        float within = (target - acc) / max(w, 0.00001);
        // Вариант B: у узких карманов (малый w — появление/исчезновение) снижаем экспоненту →
        // вершина бугра становится круглой/плоской, а не острой. w=1 → полная острота iExpo.
        float expoEff = mix(0.6, iExpo, w * w);
        float bump = pow(max(sin(3.1415926 * within), 0.0), expoEff);
        // Высота через доп. smoothstep(w) — падает быстрее ширины кармана (∝ w).
        float h = iMaxPeakH * sizeOsc * smoothstep(0.0, 1.0, w) * bump;
        extra = mix(extra, h, inCell);
        acc += w;
    }
    return iBaseR + extra;
}
"""

private const val GLOW_MAIN = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord - 0.5 * iResolution;
    float rad = length(uv);
    float ang = atan(uv.y, uv.x);
    float rEdge = spikeEdge(ang, rad);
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

private const val BLUR_MAIN = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord - 0.5 * iResolution;
    float rad = length(uv);
    float ang = atan(uv.y, uv.x);
    float rEdge = spikeEdge(ang, rad);
    float bw = max(iButtonR * 0.30 * iIntensity, 2.0);
    float cov = 1.0 - smoothstep(rEdge - bw, rEdge + bw, rad);
    float a = cov * cov * iAlpha * 0.95;
    half3 rgb = half3(iColor);
    return half4(rgb * a, a);
}
"""

private const val HOLO_MAIN = """
half4 main(float2 fragCoord) {
    float2 uv = fragCoord - 0.5 * iResolution;
    float rad = length(uv);
    float ang = atan(uv.y, uv.x);
    float rEdge = spikeEdge(ang, rad);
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

/** Полный исходник шейдера морфа для эффекта (для [SpikeEffect.CANVAS] шейдер не используется). */
fun spikeMorphShaderSource(effect: SpikeEffect): String = MORPH_CORE + when (effect) {
    SpikeEffect.GLOW -> GLOW_MAIN
    SpikeEffect.BLUR -> BLUR_MAIN
    SpikeEffect.HOLO -> HOLO_MAIN
    SpikeEffect.CANVAS -> GLOW_MAIN
}
