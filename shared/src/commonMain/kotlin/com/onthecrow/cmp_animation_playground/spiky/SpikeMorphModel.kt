package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.ui.graphics.Color

/**
 * A morph button layer. Unlike [SpikeLayer], the spike count is not fixed but smoothly morphs
 * between [minSpikes] and [maxSpikes]; the spikes change height individually (some grow, others
 * shrink) and appear/disappear strictly at zero height.
 *
 * @param color layer color
 * @param minSpikes lower "target" for the spike count
 * @param maxSpikes upper "target" and at the same time the number of fixed slots
 * @param maxPeakHeight maximum spike height (fraction of the button radius)
 * @param rotationSpeed layer rotation speed, rad/s; sign = direction
 * @param sizeSpeed speed of the individual spike height pulsation
 * @param countSpeed speed of the count morph AND of spike redistribution on appearance/disappearance
 *   (lower = slower and smoother; ≈ rotationSpeed/2 shifts positions at roughly the rotation speed)
 * @param alpha layer opacity
 */
data class SpikeMorphLayer(
    val color: Color,
    val minSpikes: Int = 3,
    val maxSpikes: Int = 12,
    val maxPeakHeight: Float = 0.5f,
    val rotationSpeed: Float = 0.3f,
    val sizeSpeed: Float = 1.2f,
    val countSpeed: Float = 0.4f,
    val alpha: Float = 0.9f,
)

/** Default three layers (like "glow · 3 layers"), morphing out of sync. */
val DefaultMorphLayers: List<SpikeMorphLayer> = listOf(
    SpikeMorphLayer(Color(0xFF4DD0E1), minSpikes = 3, maxSpikes = 14, maxPeakHeight = 0.50f, rotationSpeed = 0.20f, sizeSpeed = 1.3f, countSpeed = 0.10f, alpha = 0.80f),
    SpikeMorphLayer(Color(0xFFE040FB), minSpikes = 2, maxSpikes = 10, maxPeakHeight = 0.45f, rotationSpeed = -0.25f, sizeSpeed = 1.0f, countSpeed = 0.12f, alpha = 0.70f),
    SpikeMorphLayer(Color(0xFF7C4DFF), minSpikes = 4, maxSpikes = 12, maxPeakHeight = 0.55f, rotationSpeed = 0.15f, sizeSpeed = 1.5f, countSpeed = 0.09f, alpha = 0.70f),
)
