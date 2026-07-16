package com.onthecrow.nimbus.shader

import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Thin wrapper over the platform's runtime shader:
 *  - Android 33+ uses AGSL (`android.graphics.RuntimeShader`);
 *  - iOS, Desktop and Web all use Skia's `RuntimeEffect` through one shared actual in `skikoMain`.
 *
 * An instance holds one compiled shader, so create one PER LAYER being drawn: sharing a single
 * instance would let one layer overwrite another's uniforms within the same frame.
 *
 * On Android the constructor already needs API 33, so only call it once [Companion.isSupported]
 * has returned true.
 */
internal expect class AgslShader(source: String) {
    fun setFloat(name: String, v: Float)
    fun setFloat2(name: String, a: Float, b: Float)
    fun setFloat3(name: String, a: Float, b: Float, c: Float)

    /** Fills a [width] x [height] rectangle, anchored at the origin of [scope], with the shader. */
    fun draw(scope: DrawScope, width: Float, height: Float)

    companion object {
        /** Whether this platform can run runtime shaders at all. */
        fun isSupported(): Boolean
    }
}
