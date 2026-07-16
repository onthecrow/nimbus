package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.ui.graphics.Color

/** Motion mode for a layer's spikes (Variant A). */
enum class SpikeMotionMode {
    /** All spikes rotate rigidly in the same direction at the same speed (as before). */
    RIGID,

    /** Each spike moves on its own (bounded wandering around its slot),
     *  the normalization along the perimeter is preserved approximately. */
    INDEPENDENT,
}

/**
 * A layer for Variant A (separated spike bumps). Unlike [SpikeMorphLayer], the spike width does NOT
 * depend on a "pocket": each spike has its own normal width (from the spike count), positions are
 * normalized along the perimeter with a [jitter] tolerance, new spikes appear BETWEEN existing ones.
 *
 * @param minSpikes/maxSpikes count range (maxSpikes ≤ 20 — the shader loop limit)
 * @param maxPeakHeight max spike height (fraction of the shape's reference size)
 * @param countSpeed speed of appearance/disappearance (and of redistribution)
 * @param sizeSpeed speed of the individual height pulsation
 * @param mode [SpikeMotionMode]
 * @param rotationSpeed speed of the global rotation (only for [SpikeMotionMode.RIGID]), rad/s
 * @param wobbleAmount amplitude of independent wandering (fraction of the inter-spike step), for INDEPENDENT
 * @param wobbleSpeed speed of the independent wandering, for INDEPENDENT
 * @param jitter normalization "tolerance" — static spread of positions (fraction of the step), both modes
 * @param widthFactor spike width relative to the step (1 — flush, >1 — overlapping)
 */
data class SpikeSeparatedLayer(
    val color: Color,
    val minSpikes: Int = 4,
    val maxSpikes: Int = 10,
    val maxPeakHeight: Float = 0.4f,
    val alpha: Float = 0.85f,
    val countSpeed: Float = 0.10f,
    val sizeSpeed: Float = 1.2f,
    val mode: SpikeMotionMode = SpikeMotionMode.RIGID,
    val rotationSpeed: Float = 0.2f,
    val wobbleAmount: Float = 0.30f,
    val wobbleSpeed: Float = 0.5f,
    val jitter: Float = 0.12f,
    val widthFactor: Float = 1.15f,
)

/** Default: the bottom layer rotates rigidly, the top one wanders independently. */
val DefaultSeparatedLayers: List<SpikeSeparatedLayer> = listOf(
    SpikeSeparatedLayer(Color(0xFF4DD0E1), minSpikes = 5, maxSpikes = 9, maxPeakHeight = 0.42f, mode = SpikeMotionMode.RIGID, rotationSpeed = 0.18f, alpha = 0.80f),
    SpikeSeparatedLayer(Color(0xFF7C4DFF), minSpikes = 4, maxSpikes = 8, maxPeakHeight = 0.48f, mode = SpikeMotionMode.INDEPENDENT, wobbleAmount = 0.35f, wobbleSpeed = 0.6f, alpha = 0.75f),
)
