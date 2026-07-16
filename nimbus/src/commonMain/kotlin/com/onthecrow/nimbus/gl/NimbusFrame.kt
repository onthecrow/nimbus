package com.onthecrow.nimbus.gl

import com.onthecrow.nimbus.NimbusEffect

/**
 * Everything the GL backend needs to render one frame.
 *
 * [widthPx] and [heightPx] describe the *expanded* area the effect is drawn into — the composable
 * plus the margin the spikes reach into — not the composable itself. The shape stays centred in it,
 * which is why [halfW]/[halfH] are given separately.
 */
internal class NimbusFrame(
    val widthPx: Int,
    val heightPx: Int,
    /** Half the composable's width, in pixels. */
    val halfW: Float,
    /** Half the composable's height, in pixels. */
    val halfH: Float,
    /** Corner radius of the shape, in pixels (0 for a plain rectangle). */
    val radius: Float,
    /** Reference size: `min(width, height) / 2`, in pixels. */
    val scale: Float,
    /** Spike sharpness as a shader exponent, see the `sharpness` parameter of `Modifier.nimbus`. */
    val expo: Float,
    val intensity: Float,
    /** Collar width in pixels, already scaled by the activation progress. */
    val collarPx: Float,
    /** Seconds since the effect started animating; pauses while the effect is idle. */
    val time: Float,
    val effect: NimbusEffect,
    val layers: List<NimbusLayerUniforms>,
)
