package com.onthecrow.nimbus.internal

import com.onthecrow.nimbus.NimbusLayer

/**
 * Where one layer's motions are: each speed of its [NimbusLayer] accumulated over the frames played.
 *
 * A phase is advanced by `speed × frame time` rather than computed as `speed × total time`. With the
 * latter a change of speed rescales all the time already played: after ten minutes, a ring going from
 * 0.3 to 0.6 rad/s would jump by 180 rad at once, or, the speed animated, spin through those turns in
 * the length of the animation. Accumulated, a change of speed changes only how fast it goes from where
 * it is.
 */
internal class LayerPhases {
    /** Radians the ring has turned (RIGID). */
    var rotation = 0f
        private set

    /** The spike-count sweep and each slot's presence wave. */
    var spawn = 0f
        private set

    /** Each spike's height pulsation. */
    var size = 0f
        private set

    /** The spikes' drift around their slots (INDEPENDENT). */
    var wobble = 0f
        private set

    fun advance(layer: NimbusLayer, seconds: Float) {
        rotation = wrap(rotation + layer.rotationSpeed * seconds)
        size = wrap(size + layer.sizeChangeSpeed * seconds)
        // Not wrapped: the spawn phase drives both a sine (2π) and the count sweep (1), which share no
        // period, and the wobble is scaled per spike. A float keeps them precise enough for hours.
        spawn += layer.spawnSpeed * seconds
        wobble += layer.wobbleSpeed * seconds
    }

    private companion object {
        /** A whole number of turns: the ring and each spike's pulsation look the same a period on. */
        const val PERIOD = 6.2831855f * 64f

        /** Kept small, so a float doesn't lose precision over hours of play. */
        fun wrap(phase: Float): Float = if (phase > PERIOD || phase < -PERIOD) phase % PERIOD else phase
    }
}
