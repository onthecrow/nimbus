package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.ui.graphics.Color

/** Режим движения спайков слоя (Вариант A). */
enum class SpikeMotionMode {
    /** Все спайки жёстко вращаются в одну сторону с одной скоростью (как раньше). */
    RIGID,

    /** Каждый спайк движется сам по себе (ограниченное блуждание вокруг своего слота),
     *  нормализация по периметру сохраняется приблизительно. */
    INDEPENDENT,
}

/**
 * Слой для Варианта A (разделённые спайки-бугры). В отличие от [SpikeMorphLayer], ширина спайка
 * НЕ зависит от «кармана»: у каждого своя нормальная ширина (по числу спайков), позиции
 * нормализованы по периметру с допуском [jitter], новые спайки появляются МЕЖДУ существующими.
 *
 * @param minSpikes/maxSpikes диапазон количества (maxSpikes ≤ 20 — предел цикла шейдера)
 * @param maxPeakHeight макс. высота спайка (доля опорного размера формы)
 * @param countSpeed скорость появления/исчезновения (и перераспределения)
 * @param sizeSpeed скорость индивидуальной пульсации высоты
 * @param mode [SpikeMotionMode]
 * @param rotationSpeed скорость общего вращения (только для [SpikeMotionMode.RIGID]), рад/сек
 * @param wobbleAmount амплитуда независимого блуждания (доля межспайкового шага), для INDEPENDENT
 * @param wobbleSpeed скорость независимого блуждания, для INDEPENDENT
 * @param jitter «допуск» нормализации — статический разброс позиций (доля шага), оба режима
 * @param widthFactor ширина спайка относительно шага (1 — впритык, >1 — с перекрытием)
 */
data class SpikeSeparatedLayer(
    val color: Color,
    val minSpikes: Int = 4,
    val maxSpikes: Int = 10,
    val maxPeakHeight: Float = 0.4f,
    val alpha: Float = 0.85f,
    val countSpeed: Float = 0.10f,
    val sizeSpeed: Float = 1.2f,
    val mode: SpikeMotionMode = SpikeMotionMode.RIGID,
    val rotationSpeed: Float = 0.2f,
    val wobbleAmount: Float = 0.30f,
    val wobbleSpeed: Float = 0.5f,
    val jitter: Float = 0.12f,
    val widthFactor: Float = 1.15f,
)

/** Дефолт: нижний слой жёстко вращается, верхний — блуждает независимо. */
val DefaultSeparatedLayers: List<SpikeSeparatedLayer> = listOf(
    SpikeSeparatedLayer(Color(0xFF4DD0E1), minSpikes = 5, maxSpikes = 9, maxPeakHeight = 0.42f, mode = SpikeMotionMode.RIGID, rotationSpeed = 0.18f, alpha = 0.80f),
    SpikeSeparatedLayer(Color(0xFF7C4DFF), minSpikes = 4, maxSpikes = 8, maxPeakHeight = 0.48f, mode = SpikeMotionMode.INDEPENDENT, wobbleAmount = 0.35f, wobbleSpeed = 0.6f, alpha = 0.75f),
)
