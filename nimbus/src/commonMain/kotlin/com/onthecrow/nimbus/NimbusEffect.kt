package com.onthecrow.nimbus

/** Visual style used to shade the spikes. */
enum class NimbusEffect {
    /** Soft additive light around the spikes, with a gentle overall pulse. */
    GLOW,

    /** Softly blurred edges, without the additive light. */
    BLUR,

    /** Iridescent sheen that shifts hue along the ring and drifts over time. */
    HOLO,
}
