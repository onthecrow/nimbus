package com.onthecrow.cmp_animation_playground.playground.shader

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/**
 * Android implementation via real AGSL: `android.graphics.RuntimeShader` (API 33+).
 * `RuntimeShader` is an `android.graphics.Shader`, which on Android is the same type as
 * `androidx.compose.ui.graphics.Shader`, so it is wrapped in a `ShaderBrush` directly.
 * The uniforms are mutated in place, and the brush is reused between frames.
 */
actual class OrbGpuShader internal constructor(private val runtimeShader: RuntimeShader) {
    private val brush = ShaderBrush(runtimeShader)

    actual fun draw(scope: DrawScope, widthPx: Float, heightPx: Float, timeSec: Float) {
        runtimeShader.setFloatUniform("iResolution", widthPx, heightPx)
        runtimeShader.setFloatUniform("iTime", timeSec)
        scope.drawRect(brush)
    }
}

actual fun createOrbGpuShader(shape: OrbShape): OrbGpuShader? {
    // AGSL/RuntimeShader is only available from Android 13 (API 33). Below that we return null,
    // and ShaderOrb transparently falls back to CanvasOrb.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return OrbGpuShader(RuntimeShader(agslSkslSource(shape)))
}
