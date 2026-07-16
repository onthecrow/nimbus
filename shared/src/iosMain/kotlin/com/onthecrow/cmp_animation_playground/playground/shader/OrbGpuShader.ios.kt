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
 * iOS implementation of the same GPU shader via Skia (Skiko sits under the hood of Compose
 * Multiplatform). AGSL is a dialect of SkSL, so the [agslSkslSource] source compiles with
 * `RuntimeEffect` without any edits.
 *
 * We draw straight into the native Skia canvas (`canvas.nativeCanvas`) with a Paint that has the
 * Skia shader set on it — this works around the incompatibility of the
 * `androidx.compose.ui.graphics.Shader` wrappers.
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
