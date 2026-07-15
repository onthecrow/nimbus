package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.ui.graphics.Color

/**
 * Вариант рендеринга кнопки. [CANVAS] — чистая геометрия Безье с прозрачностью (commonMain),
 * остальные — GPU-шейдер AGSL/SkSL с соответствующим эффектом. На Android < 33 шейдерные
 * варианты автоматически откатываются на геометрию Canvas.
 */
enum class SpikeEffect(val title: String, val subtitle: String) {
    CANVAS("Canvas + math", "геометрия · alpha"),
    GLOW("AGSL/SkSL · Glow", "свечение"),
    BLUR("AGSL/SkSL · Blur", "размытие"),
    HOLO("AGSL/SkSL · Holo", "иридесцентность"),
}

/**
 * Параметры одного слоя «пиков». Количество слоёв = размер списка, переданного в кнопку.
 *
 * @param color цвет слоя
 * @param minPeakHeight минимальная высота пиков (доля радиуса кнопки), нижний предел пульсации
 * @param maxPeakHeight максимальная высота пиков (доля радиуса кнопки), верхний предел пульсации
 * @param rotationSpeed скорость вращения, рад/сек; знак задаёт направление
 * @param alpha прозрачность слоя (действует и на Canvas, и на шейдер)
 * @param pulseSpeed скорость «дыхания» высоты пиков, рад/сек
 * @param pulsePhase начальный сдвиг фазы пульсации (чтобы слои дышали вразнобой)
 */
data class SpikeLayer(
    val color: Color,
    val minPeakHeight: Float = 0.15f,
    val maxPeakHeight: Float = 0.5f,
    val rotationSpeed: Float = 0.3f,
    val alpha: Float = 0.9f,
    val pulseSpeed: Float = 0.8f,
    val pulsePhase: Float = 0f,
)

/** Дефолтные два слоя (фиолетовый + коралловый, как в наброске), вращаются навстречу и дышат в противофазе. */
val DefaultSpikeLayers: List<SpikeLayer> = listOf(
    SpikeLayer(color = Color(0xFF7C6FF5), rotationSpeed = 0.25f, pulsePhase = 0f),
    SpikeLayer(color = Color(0xFFFF8A8A), rotationSpeed = -0.35f, pulsePhase = 3.14159f),
)
