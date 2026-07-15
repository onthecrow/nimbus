package com.onthecrow.cmp_animation_playground.shadercore

import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Переиспользуемая обёртка над платформенным runtime-шейдером (AGSL на Android 33+,
 * Skia RuntimeEffect на iOS). Ставим скалярные uniform'ы и заливаем прямоугольник.
 *
 * Инстанс держит один скомпилированный шейдер — создавайте по одному на каждый рисуемый
 * слой, чтобы uniform'ы разных слоёв не затирали друг друга в пределах кадра.
 *
 * ВНИМАНИЕ: на Android конструктор создаёт `android.graphics.RuntimeShader` (API 33+),
 * поэтому вызывайте его только когда [Companion.isSupported] вернул true.
 */
expect class AgslShader(source: String) {
    fun setFloat(name: String, v: Float)
    fun setFloat2(name: String, a: Float, b: Float)
    fun setFloat3(name: String, a: Float, b: Float, c: Float)

    /** Заливает шейдером прямоугольник [width]×[height] от начала координат [scope]. */
    fun draw(scope: DrawScope, width: Float, height: Float)

    companion object {
        fun isSupported(): Boolean
    }
}
