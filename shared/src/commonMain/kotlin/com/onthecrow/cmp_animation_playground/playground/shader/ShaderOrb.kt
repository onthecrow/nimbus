package com.onthecrow.cmp_animation_playground.playground.shader

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import com.onthecrow.cmp_animation_playground.playground.OrbShape
import com.onthecrow.cmp_animation_playground.playground.canvas.CanvasOrb
import com.onthecrow.cmp_animation_playground.playground.rememberOrbTime

/**
 * GPU-shader renderer (AGSL on Android 33+, Skia RuntimeEffect on iOS).
 * If shaders are unavailable (Android 26–32) it transparently falls back to [CanvasOrb].
 */
@Composable
fun ShaderOrb(shape: OrbShape, modifier: Modifier = Modifier) {
    val gpu = remember(shape) { createOrbGpuShader(shape) }
    if (gpu == null) {
        // Fallback for Android < 33: the same animation done with Compose Canvas.
        CanvasOrb(shape, modifier)
        return
    }
    val time by rememberOrbTime()
    Box(
        modifier.drawBehind {
            gpu.draw(this, size.width, size.height, time)
        }
    )
}
