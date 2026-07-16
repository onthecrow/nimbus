package com.onthecrow.nimbus.shader

import android.annotation.SuppressLint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * AGSL implementation, available from API 33.
 *
 * `NewApi` is suppressed rather than fixed with `@RequiresApi`: the whole class is unusable below
 * 33, and every caller is already gated behind [isSupported] — which is the one member that must
 * stay callable on any API level, so the requirement cannot be expressed on the class itself.
 */
@SuppressLint("NewApi")
internal actual class AgslShader actual constructor(source: String) {
    private val shader = RuntimeShader(source)
    private val brush = ShaderBrush(shader)

    actual fun setFloat(name: String, v: Float) = shader.setFloatUniform(name, v)
    actual fun setFloat2(name: String, a: Float, b: Float) = shader.setFloatUniform(name, a, b)
    actual fun setFloat3(name: String, a: Float, b: Float, c: Float) = shader.setFloatUniform(name, a, b, c)

    actual fun draw(scope: DrawScope, width: Float, height: Float) {
        scope.drawRect(brush, size = Size(width, height))
    }

    actual companion object {
        /** AGSL landed in Tiramisu; below it the effect falls back to GL, then to Canvas. */
        actual fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
}
