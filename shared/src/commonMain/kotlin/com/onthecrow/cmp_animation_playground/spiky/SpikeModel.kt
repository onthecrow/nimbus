package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.ui.graphics.Color

/**
 * Button rendering variant. [CANVAS] is pure Bezier geometry with transparency (commonMain),
 * the rest are GPU AGSL/SkSL shaders with the corresponding effect. On Android < 33 the shader
 * variants automatically fall back to Canvas geometry.
 */
enum class SpikeEffect(val title: String, val subtitle: String) {
    CANVAS("Canvas + math", "геометрия · alpha"),
    GLOW("AGSL/SkSL · Glow", "свечение"),
    BLUR("AGSL/SkSL · Blur", "размытие"),
    HOLO("AGSL/SkSL · Holo", "иридесцентность"),
}

/**
 * Parameters of a single "peaks" layer. The number of layers = the size of the list passed to the button.
 *
 * @param color layer color
 * @param minPeakHeight minimum peak height (fraction of the button radius), lower bound of the pulsation
 * @param maxPeakHeight maximum peak height (fraction of the button radius), upper bound of the pulsation
 * @param rotationSpeed rotation speed, rad/s; the sign sets the direction
 * @param alpha layer opacity (applies to both the Canvas and the shader)
 * @param pulseSpeed speed of the peak height "breathing", rad/s
 * @param pulsePhase initial pulsation phase offset (so that the layers breathe out of sync)
 */
data class SpikeLayer(
    val color: Color,
    val minPeakHeight: Float = 0.15f,
    val maxPeakHeight: Float = 0.5f,
    val rotationSpeed: Float = 0.3f,
    val alpha: Float = 0.9f,
    val pulseSpeed: Float = 0.8f,
    val pulsePhase: Float = 0f,
)

/** Default two layers (violet + coral, as in the sketch), counter-rotating and breathing in antiphase. */
val DefaultSpikeLayers: List<SpikeLayer> = listOf(
    SpikeLayer(color = Color(0xFF7C6FF5), rotationSpeed = 0.25f, pulsePhase = 0f),
    SpikeLayer(color = Color(0xFFFF8A8A), rotationSpeed = -0.35f, pulsePhase = 3.14159f),
)
