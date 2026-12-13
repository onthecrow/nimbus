package com.onthecrow.nimbus.internal

import androidx.compose.animation.core.Easing
import androidx.compose.ui.util.lerp
import com.onthecrow.nimbus.NimbusLayer
import com.onthecrow.nimbus.NimbusMotion
import com.onthecrow.nimbus.gl.NimbusLayerUniforms
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor

internal const val TWO_PI = 6.2831855f

/** Upper bound on spikes per layer; mirrors the shader's fixed loop length. */
internal const val MAX_SLOTS = 20

/** Ramps 0 -> 1 -> 0 over one unit of [phase]; drives the min <-> max spike-count sweep. */
internal fun triangleWave(phase: Float): Float {
    val f = phase - floor(phase)
    return 1f - abs(1f - 2f * f)
}

internal fun frac(x: Float): Float = x - floor(x)

/** CPU twin of the shader's `hash11`: same deterministic per-spike noise, same results. */
internal fun hash11(p0: Float): Float {
    var p = frac(p0 * 0.1031f)
    p *= p + 33.33f
    p *= p + p
    return frac(p)
}

/**
 * Turns a [NimbusLayer] into the uniforms for one frame. Every backend consumes the result of this
 * single function, which is what keeps them pixel-identical.
 *
 * Two values are worth explaining:
 *  - `rotation` counts whole revolutions and eases only the fraction within the current one, so a
 *    non-linear [rotationEasing] shapes each turn without the ring ever jumping backwards.
 *  - `bias` shifts every slot's presence wave up or down, which is how the spike count sweeps
 *    between the layer's min and max: at `biasLow` only `minSpikesCount` slots stay above zero, at
 *    1 all of them do.
 *
 * @param phases where the layer's motions are, accumulated by the node.
 * @param index position of the layer in the stack; it offsets the rotation and the count sweep so
 *   stacked layers do not move in lockstep.
 * @param activation show/hide progress, scaling both opacity and spike height.
 * @param scale the reference size in pixels, which turns fractional heights into pixels.
 */
internal fun resolveLayer(
    layer: NimbusLayer,
    index: Int,
    phases: LayerPhases,
    activation: Float,
    scale: Float,
    countEasing: Easing,
    rotationEasing: Easing,
): NimbusLayerUniforms {
    val maxSpikes = layer.maxSpikesCount.coerceIn(1, MAX_SLOTS)

    // The phase turned so far, not speed × time: see LayerPhases. Eased per revolution either way round.
    val revAbs = abs(phases.rotation) / TWO_PI
    val easedRev = floor(revAbs) + rotationEasing.transform(revAbs - floor(revAbs))
    val dir = if (phases.rotation >= 0f) 1f else -1f
    var rotation = dir * TWO_PI * easedRev + index * 0.6f
    rotation -= TWO_PI * floor(rotation / TWO_PI)

    val fMin = layer.minSpikesCount.coerceIn(0, maxSpikes).toFloat() / maxSpikes
    val biasLow = -cos(PI.toFloat() * fMin)
    val tri = triangleWave(phases.spawn + index * 0.33f)
    val bias = lerp(biasLow, 1f, countEasing.transform(tri))

    return NimbusLayerUniforms(
        r = layer.color.red,
        g = layer.color.green,
        b = layer.color.blue,
        alpha = layer.alpha * activation,
        maxPeakH = layer.maxPeakHeight * scale * activation,
        bias = bias,
        sizePhase = phases.size,
        spawnPhase = phases.spawn,
        maxSpikes = maxSpikes.toFloat(),
        motionMode = if (layer.motionMode == NimbusMotion.INDEPENDENT) 1f else 0f,
        rotation = rotation,
        jitter = layer.jitter,
        wobbleAmp = layer.wobbleAmount,
        wobblePhase = phases.wobble,
        widthK = layer.widthFactor,
    )
}
