package com.onthecrow.cmp_animation_playground.playground

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

/**
 * A single source of time (in seconds) for all Compose renderers. Uses the animator's frame
 * callback, so it is synchronized with the frame rate and correctly freezes when animations
 * are disabled system-wide.
 */
@Composable
fun rememberOrbTime(): State<Float> {
    val time = remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        var startNanos = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                if (startNanos == 0L) startNanos = now
                time.value = (now - startNanos) / 1_000_000_000f
            }
        }
    }
    return time
}
