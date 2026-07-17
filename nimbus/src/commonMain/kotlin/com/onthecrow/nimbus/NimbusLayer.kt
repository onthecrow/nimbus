package com.onthecrow.nimbus

import androidx.compose.ui.graphics.Color

/**
 * One layer of the nimbus: a ring of spikes around the shape. Several layers are drawn on top of
 * each other, so give them different colours, sizes and speeds to build up depth.
 *
 * Every spike is a separate bump with its own width, and the ring boundary is the maximum over all
 * bumps. A spike that is appearing therefore already has its full width and only grows in height,
 * which is why spikes never look like thin needles. Spikes are positioned by accumulated presence,
 * so a new spike emerges *between* the existing ones and its neighbours slide apart smoothly.
 *
 * ### Reference size
 * Sizes below are expressed as a fraction of the shape's *reference size*, which is
 * `min(width, height) / 2` — the radius of the largest circle that fits inside the composable.
 * For a `120.dp` circle the reference size is `60.dp`.
 *
 * @param color colour of this layer's spikes.
 * @param minSpikesCount lower bound of the spike count. The layer continuously sweeps its count
 *   between this and [maxSpikesCount]; set both to the same value to keep the count fixed.
 * @param maxSpikesCount upper bound of the spike count. Capped at 20 (the shader's loop limit).
 * @param maxPeakHeight how far a spike reaches beyond the shape's edge, as a fraction of the
 *   reference size. `0.4f` on a `120.dp` circle (reference size `60.dp`) means spikes up to
 *   `24.dp` long; `1f` would make them as long as the reference size itself. There is no hard
 *   cap — the effect simply reserves a larger area to draw in. A spike only reaches this full
 *   height at the peak of its pulsation, see [sizeChangeSpeed].
 * @param alpha opacity of the layer, `0f`..`1f`.
 * @param spawnSpeed how fast spikes appear and disappear, in sweeps per second. One full sweep
 *   ([minSpikesCount] → [maxSpikesCount] → [minSpikesCount]) takes `1 / spawnSpeed` seconds, so
 *   the default `0.1f` is a slow ~10-second cycle and `0.5f` is a brisk 2-second one. `0f` freezes
 *   the count. Spikes always fade in and out at zero height, never by popping in.
 * @param sizeChangeSpeed angular speed, in radians per second, of each spike's own height
 *   pulsation. A spike's height swings between 65% and 100% of [maxPeakHeight]; one full pulse
 *   takes `2π / sizeChangeSpeed` seconds, so the default `1.2f` is a ~5-second breath. Spikes are
 *   given different phases, so some grow while others shrink. `0f` disables the pulsation.
 * @param motionMode whether the ring turns as a whole or every spike drifts on its own, see
 *   [NimbusMotion].
 * @param rotationSpeed angular velocity of the ring in radians per second; the sign sets the
 *   direction. A full turn takes `2π / rotationSpeed` seconds, so the default `0.2f` is a slow
 *   ~31-second revolution. Only used by [NimbusMotion.RIGID].
 * @param wobbleAmount how far a spike drifts from its place in the ring in
 *   [NimbusMotion.INDEPENDENT] mode, as a fraction of the gap between neighbouring spikes. Each
 *   spike sways back and forth by up to ±`wobbleAmount` × gap, which makes the ring look alive
 *   while keeping it evenly filled. `0.3f` means a spike strays by up to about a third of the way
 *   towards its neighbour. Ignored by [NimbusMotion.RIGID].
 * @param wobbleSpeed angular speed, in radians per second, of that drift. Each spike gets a
 *   slightly different rate (between 0.5× and 1.5× this value, derived from its index) so the
 *   spikes never sway in lockstep. Ignored by [NimbusMotion.RIGID].
 * @param jitter how much the ring deviates from a perfectly even layout, as a fraction of the gap
 *   between neighbouring spikes. Each spike is nudged off its evenly spaced slot by a fixed amount
 *   of up to ±`jitter` × gap. The nudge is derived from the spike's index, so it is the same on
 *   every frame and does not animate — it just stops the ring from looking machine-perfect while
 *   keeping the spikes spread out (no bald patches). `0f` gives a perfectly regular ring. Applies
 *   to both motion modes.
 * @param widthFactor width of a spike relative to the gap between neighbours. `1f` makes
 *   neighbouring spikes just touch, above `1f` they overlap and merge into a continuous ridge,
 *   below `1f` leaves visible gaps between them.
 */
data class NimbusLayer(
    val color: Color,
    val minSpikesCount: Int = 4,
    val maxSpikesCount: Int = 10,
    val maxPeakHeight: Float = 0.4f,
    val alpha: Float = 0.85f,
    val spawnSpeed: Float = 0.10f,
    val sizeChangeSpeed: Float = 1.2f,
    val motionMode: NimbusMotion = NimbusMotion.RIGID,
    val rotationSpeed: Float = 0.2f,
    val wobbleAmount: Float = 0.30f,
    val wobbleSpeed: Float = 0.5f,
    val jitter: Float = 0.12f,
    val widthFactor: Float = 1.15f,
) {
    internal companion object {
        /**
         * What `Modifier.nimbus` falls back to when no layers are given: a rotating layer
         * underneath and a freely drifting one on top.
         */
        internal val DefaultLayers: List<NimbusLayer> = listOf(
            NimbusLayer(
                Color(0xFF4DD0E1),
                minSpikesCount = 5,
                maxSpikesCount = 9,
                maxPeakHeight = 0.42f,
                motionMode = NimbusMotion.RIGID,
                rotationSpeed = 0.18f,
                alpha = 0.80f,
            ),
            NimbusLayer(
                Color(0xFF7C4DFF),
                minSpikesCount = 4,
                maxSpikesCount = 8,
                maxPeakHeight = 0.48f,
                motionMode = NimbusMotion.INDEPENDENT,
                wobbleAmount = 0.35f,
                wobbleSpeed = 0.6f,
                alpha = 0.75f,
            ),
        )
    }
}
