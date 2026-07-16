package com.onthecrow.nimbus.internal

import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusLayer
import com.onthecrow.nimbus.gl.NimbusLayerUniforms

/**
 * One frame's worth of already-resolved drawing parameters. [NimbusNode] builds it once per frame
 * and every backend consumes the same instance, which is what keeps them pixel-identical.
 *
 * [layers] and [uniforms] are index-aligned: the uniforms hold everything that had to be animated
 * or converted to pixels, while the layers keep the raw settings the Canvas fallback still needs.
 */
internal class NimbusDrawSpec(
    val layers: List<NimbusLayer>,
    val uniforms: List<NimbusLayerUniforms>,
    val effect: NimbusEffect,
    /** Spike sharpness expressed as the bump exponent. */
    val expo: Float,
    val intensity: Float,
    /** Collar width in pixels, already scaled by the activation progress. */
    val collarPx: Float,
    /** Corner radius of the shape, in pixels (0 for a plain rectangle). */
    val radius: Float,
    /** Reference size: `min(width, height) / 2`, in pixels. */
    val scale: Float,
    /** Half the composable's width, in pixels. */
    val halfW: Float,
    /** Half the composable's height, in pixels. */
    val halfH: Float,
    /** How far outside the node the effect may reach, in pixels. */
    val margin: Float,
    /** Seconds since the effect started animating; pauses while the effect is idle. */
    val time: Float,
)
