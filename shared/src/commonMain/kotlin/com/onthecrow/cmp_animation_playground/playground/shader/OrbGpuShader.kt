package com.onthecrow.cmp_animation_playground.playground.shader

import androidx.compose.ui.graphics.drawscope.DrawScope
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/**
 * A thin wrapper over the platform GPU shader.
 *
 * Drawing is encapsulated in [draw] because the path to the canvas differs per platform:
 * on Android it is `ShaderBrush(RuntimeShader)` + `drawRect`, on iOS it is drawing directly into
 * the native Skia canvas with a shader from `RuntimeShaderBuilder` (the platforms' `Shader`
 * wrappers are incompatible).
 */
expect class OrbGpuShader {
    /** Updates the uniforms (size, time) and fills the entire [scope] area with the shader. */
    fun draw(scope: DrawScope, widthPx: Float, heightPx: Float, timeSec: Float)
}

/**
 * Creates a GPU shader for the shape, or returns `null` if the technology is unavailable
 * (Android below 33 — in that case the common code falls back to the Canvas renderer).
 */
expect fun createOrbGpuShader(shape: OrbShape): OrbGpuShader?
