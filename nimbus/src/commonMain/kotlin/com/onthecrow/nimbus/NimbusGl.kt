package com.onthecrow.nimbus

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Разрешённые (уже посчитанные) uniform'ы одного слоя. Считаются ОДИН раз в общем коде и
 * скармливаются любому бэкенду — так AGSL-путь и GL-фолбэк гарантированно рисуют одно и то же.
 */
internal class NimbusLayerUniforms(
    val r: Float,
    val g: Float,
    val b: Float,
    val alpha: Float,
    val maxPeakH: Float,
    val bias: Float,
    val sizeSpeed: Float,
    val countSpeed: Float,
    val maxSpikes: Float,
    val mode: Float,
    val rotation: Float,
    val jitter: Float,
    val wobbleAmp: Float,
    val wobbleSpeed: Float,
    val widthK: Float,
)

/** Всё, что нужно бэкенду для одного кадра (размеры — расширенного прямоугольника). */
internal class NimbusFrame(
    val widthPx: Int,
    val heightPx: Int,
    val halfW: Float,
    val halfH: Float,
    val radius: Float,
    val scale: Float,
    val expo: Float,
    val intensity: Float,
    val collarPx: Float,
    val time: Float,
    val effect: NimbusEffect,
    val layers: List<NimbusLayerUniforms>,
)

/**
 * Платформенный GL-рендерер для случаев, когда runtime-шейдера нет (Android < 33).
 * Рендерит эффект офскрин и отдаёт готовое изображение, которое модификатор рисует в ТОМ ЖЕ
 * draw-проходе — поэтому публичный API не меняется и эффект по-прежнему выходит за границы ноды.
 */
internal interface NimbusGlRenderer {
    /** Рендерит кадр; null — если не смог (→ Canvas-фолбэк). */
    fun render(frame: NimbusFrame): ImageBitmap?

    fun dispose()
}

/** Создаёт GL-рендерер, если платформа его поддерживает (иначе null → Canvas-фолбэк). */
internal expect fun createNimbusGlRenderer(): NimbusGlRenderer?
