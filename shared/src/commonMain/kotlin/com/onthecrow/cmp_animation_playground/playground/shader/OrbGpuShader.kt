package com.onthecrow.cmp_animation_playground.playground.shader

import androidx.compose.ui.graphics.drawscope.DrawScope
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/**
 * Тонкая обёртка над платформенным GPU-шейдером.
 *
 * Рисование инкапсулировано в [draw], потому что путь до холста у платформ разный:
 * на Android — `ShaderBrush(RuntimeShader)` + `drawRect`, на iOS — прямой рисунок в нативный
 * Skia-canvas шейдером из `RuntimeShaderBuilder` (обёртки `Shader` у платформ несовместимы).
 */
expect class OrbGpuShader {
    /** Обновляет uniform'ы (размер, время) и заполняет всю область [scope] шейдером. */
    fun draw(scope: DrawScope, widthPx: Float, heightPx: Float, timeSec: Float)
}

/**
 * Создаёт GPU-шейдер для формы или возвращает `null`, если технология недоступна
 * (Android ниже 33 — тогда common-код откатывается на Canvas-рендерер).
 */
expect fun createOrbGpuShader(shape: OrbShape): OrbGpuShader?
