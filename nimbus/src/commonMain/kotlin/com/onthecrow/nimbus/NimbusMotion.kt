package com.onthecrow.nimbus

/** How the spikes of a layer move around the shape. */
enum class NimbusMotion {
    /**
     * The ring turns as a whole: every spike keeps its place in the ring and the entire ring
     * rotates at [NimbusLayer.rotationSpeed]. Individual spikes never move relative to each other.
     */
    RIGID,

    /**
     * The ring does not turn. Instead every spike drifts on its own, swaying back and forth around
     * its place in the ring (see [NimbusLayer.wobbleAmount] and [NimbusLayer.wobbleSpeed]).
     * Because the drift is bounded, spikes stay roughly evenly distributed and never leave a gap.
     * [NimbusLayer.rotationSpeed] is ignored in this mode.
     */
    INDEPENDENT,
}
