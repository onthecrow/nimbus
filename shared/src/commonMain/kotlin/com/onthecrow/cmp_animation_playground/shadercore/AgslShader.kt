package com.onthecrow.cmp_animation_playground.shadercore

import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * A reusable wrapper over the platform runtime shader (AGSL on Android 33+,
 * Skia RuntimeEffect on iOS). We set scalar uniforms and fill a rectangle.
 *
 * An instance holds a single compiled shader — create one per drawn layer, so that
 * uniforms of different layers do not overwrite each other within a single frame.
 *
 * WARNING: on Android the constructor creates an `android.graphics.RuntimeShader` (API 33+),
 * so only call it once [Companion.isSupported] has returned true.
 */
expect class AgslShader(source: String) {
    fun setFloat(name: String, v: Float)
    fun setFloat2(name: String, a: Float, b: Float)
    fun setFloat3(name: String, a: Float, b: Float, c: Float)

    /** Fills a [width]×[height] rectangle with the shader, starting from the origin of [scope]. */
    fun draw(scope: DrawScope, width: Float, height: Float)

    companion object {
        fun isSupported(): Boolean
    }
}
