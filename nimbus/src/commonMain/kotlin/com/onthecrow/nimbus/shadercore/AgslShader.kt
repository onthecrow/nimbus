package com.onthecrow.nimbus.shadercore

import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Переиспользуемая обёртка над платформенным runtime-шейдером:
 *   - Android 33+ → AGSL (`android.graphics.RuntimeShader`);
 *   - iOS / Desktop / Web → Skia `RuntimeEffect` (один общий actual в `skikoMain`).
 *
 * Инстанс держит один скомпилированный шейдер — создавайте по одному на каждый рисуемый
 * слой, чтобы uniform'ы разных слоёв не затирали друг друга в пределах кадра.
 *
 * ВНИМАНИЕ: на Android конструктор создаёт `android.graphics.RuntimeShader` (API 33+),
 * поэтому вызывайте его только когда [Companion.isSupported] вернул true.
 */
internal expect class AgslShader(source: String) {
    fun setFloat(name: String, v: Float)
    fun setFloat2(name: String, a: Float, b: Float)
    fun setFloat3(name: String, a: Float, b: Float, c: Float)

    /** Заливает шейдером прямоугольник [width]×[height] от начала координат [scope]. */
    fun draw(scope: DrawScope, width: Float, height: Float)

    companion object {
        fun isSupported(): Boolean
    }
}
