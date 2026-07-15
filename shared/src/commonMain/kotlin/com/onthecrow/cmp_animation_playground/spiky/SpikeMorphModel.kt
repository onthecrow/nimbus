package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.ui.graphics.Color

/**
 * Слой морф-кнопки. В отличие от [SpikeLayer], количество спайков не фиксировано, а плавно
 * морфится между [minSpikes] и [maxSpikes]; при этом спайки индивидуально меняют высоту
 * (одни растут, другие уменьшаются) и появляются/исчезают строго на нулевой высоте.
 *
 * @param color цвет слоя
 * @param minSpikes нижняя «цель» количества спайков
 * @param maxSpikes верхняя «цель» и одновременно число фиксированных слотов
 * @param maxPeakHeight максимальная высота спайка (доля радиуса кнопки)
 * @param rotationSpeed скорость вращения слоя, рад/сек; знак = направление
 * @param sizeSpeed скорость индивидуальной пульсации высоты спайков
 * @param countSpeed скорость морфа количества И перераспределения спайков при появлении/исчезновении
 *   (ниже = медленнее и плавнее; ≈ rotationSpeed/2 даёт сдвиг позиций примерно со скоростью вращения)
 * @param alpha прозрачность слоя
 */
data class SpikeMorphLayer(
    val color: Color,
    val minSpikes: Int = 3,
    val maxSpikes: Int = 12,
    val maxPeakHeight: Float = 0.5f,
    val rotationSpeed: Float = 0.3f,
    val sizeSpeed: Float = 1.2f,
    val countSpeed: Float = 0.4f,
    val alpha: Float = 0.9f,
)

/** Дефолтные три слоя (как «glow · 3 слоя»), морфятся вразнобой. */
val DefaultMorphLayers: List<SpikeMorphLayer> = listOf(
    SpikeMorphLayer(Color(0xFF4DD0E1), minSpikes = 3, maxSpikes = 14, maxPeakHeight = 0.50f, rotationSpeed = 0.20f, sizeSpeed = 1.3f, countSpeed = 0.10f, alpha = 0.80f),
    SpikeMorphLayer(Color(0xFFE040FB), minSpikes = 2, maxSpikes = 10, maxPeakHeight = 0.45f, rotationSpeed = -0.25f, sizeSpeed = 1.0f, countSpeed = 0.12f, alpha = 0.70f),
    SpikeMorphLayer(Color(0xFF7C4DFF), minSpikes = 4, maxSpikes = 12, maxPeakHeight = 0.55f, rotationSpeed = 0.15f, sizeSpeed = 1.5f, countSpeed = 0.09f, alpha = 0.70f),
)
