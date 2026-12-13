package com.onthecrow.nimbus.gl

import com.onthecrow.nimbus.NimbusMotion

/**
 * Uniforms of a single layer, already resolved from a `NimbusLayer` for one point in time.
 *
 * They are computed once, in common code, and then handed to whichever backend is drawing. That is
 * what keeps every backend — AGSL, Skia SkSL and the Android GL fallback — pixel-identical: none of
 * them re-derives this maths on its own.
 *
 * Values are in the units the shader expects: [maxPeakH] is in pixels, angles in radians.
 */
internal class NimbusLayerUniforms(
    val r: Float,
    val g: Float,
    val b: Float,
    /** Layer opacity, already scaled by the activation progress. */
    val alpha: Float,
    /** Maximum spike height in pixels, already scaled by the activation progress. */
    val maxPeakH: Float,
    /** Drives how many spikes are currently present; swept between the layer's min and max. */
    val bias: Float,
    /** Phase of each spike's height pulsation, in radians: its speed accumulated frame by frame. */
    val sizePhase: Float,
    /** Phase of each slot's presence wave: the spawn speed accumulated frame by frame. */
    val spawnPhase: Float,
    val maxSpikes: Float,
    /** 0 = [NimbusMotion.RIGID], 1 = [NimbusMotion.INDEPENDENT]. */
    val motionMode: Float,
    /** Current rotation of the ring in radians (RIGID only). */
    val rotation: Float,
    val jitter: Float,
    val wobbleAmp: Float,
    /** Phase of the spikes' drift (INDEPENDENT only): the wobble speed accumulated frame by frame. */
    val wobblePhase: Float,
    val widthK: Float,
)
