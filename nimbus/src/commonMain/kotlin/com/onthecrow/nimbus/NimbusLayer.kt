package com.onthecrow.nimbus

import androidx.compose.ui.graphics.Color

/** Режим движения спайков слоя. */
enum class NimbusMotion {
    /** Все спайки жёстко вращаются в одну сторону с одной скоростью. */
    RIGID,

    /** Каждый спайк движется сам по себе (ограниченное блуждание вокруг своего слота),
     *  нормализация по периметру сохраняется приблизительно. */
    INDEPENDENT,
}

/**
 * Один слой «нимба»: кольцо разделённых спайков-бугров вокруг формы. У каждого спайка своя
 * нормальная ширина (по числу спайков), позиции нормализованы по периметру с допуском [jitter],
 * новые спайки появляются МЕЖДУ существующими и растут только в высоту (без острых кончиков).
 *
 * @param color цвет слоя
 * @param minSpikes/maxSpikes диапазон количества (maxSpikes ≤ 20 — предел цикла шейдера)
 * @param maxPeakHeight макс. высота спайка (доля опорного размера формы)
 * @param alpha прозрачность слоя
 * @param countSpeed скорость появления/исчезновения (и перераспределения)
 * @param sizeSpeed скорость индивидуальной пульсации высоты
 * @param mode [NimbusMotion]
 * @param rotationSpeed скорость общего вращения (для [NimbusMotion.RIGID]), рад/сек, знак = направление
 * @param wobbleAmount амплитуда независимого блуждания (доля межспайкового шага), для INDEPENDENT
 * @param wobbleSpeed скорость независимого блуждания, для INDEPENDENT
 * @param jitter «допуск» нормализации — статический разброс позиций (доля шага), оба режима
 * @param widthFactor ширина спайка относительно шага (1 — впритык, >1 — с перекрытием)
 */
data class NimbusLayer(
    val color: Color,
    val minSpikes: Int = 4,
    val maxSpikes: Int = 10,
    val maxPeakHeight: Float = 0.4f,
    val alpha: Float = 0.85f,
    val countSpeed: Float = 0.10f,
    val sizeSpeed: Float = 1.2f,
    val mode: NimbusMotion = NimbusMotion.RIGID,
    val rotationSpeed: Float = 0.2f,
    val wobbleAmount: Float = 0.30f,
    val wobbleSpeed: Float = 0.5f,
    val jitter: Float = 0.12f,
    val widthFactor: Float = 1.15f,
)

/** Дефолтные слои: нижний жёстко вращается, верхний — блуждает независимо. */
val NimbusDefaultLayers: List<NimbusLayer> = listOf(
    NimbusLayer(Color(0xFF4DD0E1), minSpikes = 5, maxSpikes = 9, maxPeakHeight = 0.42f, mode = NimbusMotion.RIGID, rotationSpeed = 0.18f, alpha = 0.80f),
    NimbusLayer(Color(0xFF7C4DFF), minSpikes = 4, maxSpikes = 8, maxPeakHeight = 0.48f, mode = NimbusMotion.INDEPENDENT, wobbleAmount = 0.35f, wobbleSpeed = 0.6f, alpha = 0.75f),
)
