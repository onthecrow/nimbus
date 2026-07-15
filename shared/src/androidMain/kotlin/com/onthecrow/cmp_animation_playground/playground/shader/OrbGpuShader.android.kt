package com.onthecrow.cmp_animation_playground.playground.shader

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/**
 * Android-реализация через настоящий AGSL: `android.graphics.RuntimeShader` (API 33+).
 * `RuntimeShader` — это `android.graphics.Shader`, который на Android совпадает с
 * `androidx.compose.ui.graphics.Shader`, поэтому оборачивается в `ShaderBrush` напрямую.
 * Uniform'ы мутируются на месте, кисть переиспользуется между кадрами.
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
    // AGSL/RuntimeShader доступен только с Android 13 (API 33). Ниже — вернём null,
    // и ShaderOrb прозрачно откатится на CanvasOrb.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return OrbGpuShader(RuntimeShader(agslSkslSource(shape)))
}
