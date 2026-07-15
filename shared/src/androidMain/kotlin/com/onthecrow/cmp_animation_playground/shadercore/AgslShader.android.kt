package com.onthecrow.cmp_animation_playground.shadercore

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

actual class AgslShader actual constructor(source: String) {
    private val shader = RuntimeShader(source)
    private val brush = ShaderBrush(shader)

    actual fun setFloat(name: String, v: Float) = shader.setFloatUniform(name, v)
    actual fun setFloat2(name: String, a: Float, b: Float) = shader.setFloatUniform(name, a, b)
    actual fun setFloat3(name: String, a: Float, b: Float, c: Float) = shader.setFloatUniform(name, a, b, c)

    actual fun draw(scope: DrawScope, width: Float, height: Float) {
        scope.drawRect(brush, size = Size(width, height))
    }

    actual companion object {
        actual fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
}
