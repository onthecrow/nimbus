package com.onthecrow.cmp_animation_playground.spiky

/*
 * Variant A: SEPARATED spikes. Each spike is a standalone bump with its OWN width (independent of
 * the "pocket"), the boundary = max over all bumps. Width = the normal step (2π/count·widthFactor),
 * so an appearing spike is immediately of normal width and only grows in height → no sharp ones.
 *
 * The spike centre = the position by accumulated presence (as in the cumulative model) → new spikes
 * appear BETWEEN the existing ones, and the neighbours smoothly spread apart. Plus:
 *   - jitter (static spread, fraction of the step) — normalization "with tolerance", no even grid;
 *   - RIGID mode (iMode=0): a global rotation iRotation;
 *   - INDEPENDENT mode (iMode=1): each has its own bounded wandering (normalization is ~preserved).
 *
 * The shape — via an SDF (sdRoundBox): rect / rounded-rect / circle / pill. The position along the
 * perimeter — by the angle from the centre. iMaxSpikes ≤ 20 (loop limit).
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
uniform float iRotation;    // global rotation (RIGID)
uniform float iJitter;      // spread of positions (fraction of the step)
uniform float iWobbleAmp;   // wandering amplitude (fraction of the step, INDEPENDENT)
uniform float iWobbleSpeed; // wandering speed (INDEPENDENT)
uniform float iWidthK;      // spike width relative to the step
uniform float iCollar;      // connecting ring width (px), already multiplied by the activation progress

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

// Max bump contribution (0..iMaxPeakH) at angle ang.
float spikeHeightAt(float ang) {
    float total = 0.0;
    for (int i = 0; i < 20; i++) { total += slotPresence(i); }
    if (total < 0.0001) return 0.0;
    float spacing = 6.2831853 / total;          // the normal step between spikes
    float halfWidth = spacing * 0.5 * iWidthK;
    float maxH = 0.0;
    float prefix = 0.0;
    for (int i = 0; i < 20; i++) {
        float a = slotPresence(i);
        float fi = float(i);
        float baseAngle = 6.2831853 * (prefix + a * 0.5) / total;   // position by accumulated presence
        float jit = (hash11(fi + 1.7) * 2.0 - 1.0) * iJitter * spacing;
        float wob = sin(iWobbleSpeed * iTime * (0.5 + hash11(fi)) + hash11(fi + 4.1) * 6.2831853) * iWobbleAmp * spacing;
        float center = baseAngle + (1.0 - iMode) * iRotation + jit + iMode * wob;
        float dA = ang - center;
        dA = dA - 6.2831853 * floor((dA + 3.1415926) / 6.2831853);  // into [-π, π]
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

/** The full Variant A shader source for the effect. */
fun spikeSeparatedShaderSource(effect: SpikeEffect): String = SEPARATED_CORE + when (effect) {
    SpikeEffect.GLOW -> GLOW_MAIN
    SpikeEffect.BLUR -> BLUR_MAIN
    SpikeEffect.HOLO -> HOLO_MAIN
    SpikeEffect.CANVAS -> GLOW_MAIN
}
