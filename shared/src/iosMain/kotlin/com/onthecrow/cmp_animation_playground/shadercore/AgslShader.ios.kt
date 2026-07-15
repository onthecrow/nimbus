package com.onthecrow.cmp_animation_playground.shadercore

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

actual class AgslShader actual constructor(source: String) {
    private val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source))
    private val paint = Paint()

    actual fun setFloat(name: String, v: Float) {
        builder.uniform(name, v)
    }

    actual fun setFloat2(name: String, a: Float, b: Float) {
        builder.uniform(name, a, b)
    }

    actual fun setFloat3(name: String, a: Float, b: Float, c: Float) {
        builder.uniform(name, a, b, c)
    }

    actual fun draw(scope: DrawScope, width: Float, height: Float) {
        paint.shader = builder.makeShader(null)
        scope.drawIntoCanvas { canvas ->
            canvas.skiaCanvas.drawRect(Rect.makeWH(width, height), paint)
        }
    }

    actual companion object {
        actual fun isSupported(): Boolean = true
    }
}
