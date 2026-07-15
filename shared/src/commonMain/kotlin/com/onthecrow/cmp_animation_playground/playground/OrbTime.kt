package com.onthecrow.cmp_animation_playground.playground

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

/**
 * Единый источник времени (в секундах) для всех Compose-рендереров. Использует кадровый
 * колбэк аниматора, поэтому синхронизировано с частотой кадров и корректно замирает,
 * когда анимации системно выключены.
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
