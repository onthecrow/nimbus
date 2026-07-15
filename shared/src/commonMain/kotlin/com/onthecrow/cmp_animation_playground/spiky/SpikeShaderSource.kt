package com.onthecrow.cmp_animation_playground.spiky

/*
 * AGSL/SkSL исходники слоя «пиков». Один слой на проход; слои композитятся друг на друга
 * штатным SrcOver Compose'а, поэтому альфа слоя работает и здесь.
 *
 * Радиальный профиль пиков (валится к 0 в «ямках», к 1 в «пиках»); iExpo управляет остротой:
 *   r(θ) = iBaseR + iPeakH · pow(0.5 + 0.5·cos(iPeakCount·(θ − iAngle)), iExpo)
 * iAngle = вращение + фазовый сдвиг слоя (чтобы пики одного попадали в ямки другого).
 *
 * Идентичен для AGSL и SkSL — AGSL это диалект SkSL.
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

// Свечение: тело слоя + мягкий внешний additive-ореол с лёгкой пульсацией.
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

// Размытие: очень широкий мягкий край (аналитический «туман»).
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

// Иридесцентность: переливающийся hue (нефтяная плёнка) + яркий fresnel-ободок.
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

/** Полный исходник шейдера для эффекта (для [SpikeEffect.CANVAS] шейдер не используется). */
fun spikeShaderSource(effect: SpikeEffect): String = CORE + when (effect) {
    SpikeEffect.GLOW -> GLOW_MAIN
    SpikeEffect.BLUR -> BLUR_MAIN
    SpikeEffect.HOLO -> HOLO_MAIN
    SpikeEffect.CANVAS -> GLOW_MAIN // не используется, но пусть будет валидный источник
}
