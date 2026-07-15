package com.onthecrow.cmp_animation_playground.playground.shader

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import com.onthecrow.cmp_animation_playground.playground.OrbShape
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * iOS-реализация того же GPU-шейдера через Skia (Skiko лежит под капотом Compose Multiplatform).
 * AGSL — диалект SkSL, поэтому исходник [agslSkslSource] компилируется `RuntimeEffect` без правок.
 *
 * Рисуем прямо в нативный Skia-canvas (`canvas.nativeCanvas`) с Paint'ом, у которого выставлен
 * Skia-шейдер — так обходим несовместимость обёрток `androidx.compose.ui.graphics.Shader`.
 */
actual class OrbGpuShader internal constructor(source: String) {
    private val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source))
    private val paint = Paint()

    actual fun draw(scope: DrawScope, widthPx: Float, heightPx: Float, timeSec: Float) {
        builder.uniform("iResolution", widthPx, heightPx)
        builder.uniform("iTime", timeSec)
        paint.shader = builder.makeShader(null)
        scope.drawIntoCanvas { canvas ->
            canvas.skiaCanvas.drawRect(Rect.makeWH(widthPx, heightPx), paint)
        }
    }
}

actual fun createOrbGpuShader(shape: OrbShape): OrbGpuShader? =
    OrbGpuShader(agslSkslSource(shape))
