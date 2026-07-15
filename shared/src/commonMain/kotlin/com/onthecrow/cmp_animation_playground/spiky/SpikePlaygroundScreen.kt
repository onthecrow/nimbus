package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/*
 * ЭКРАН-ПЕСОЧНИЦА: одна кнопка (AGSL Glow, 3 слоя). Крути значения ниже и пересобирай.
 * ----------------------------------------------------------------------------------
 * Общие параметры кнопки:
 */
private val PlaygroundButtonColor = Color(0xFF15151F)   // цвет кнопки
private const val PlaygroundPeakCount = 6               // плотность пиков (общая)
private const val PlaygroundSharpness = 0.18f            // острота 0..1 (0 — округло, 1 — остро)

/*
 * Слои (количество слоёв = размер списка). У каждого слоя:
 *   color, minPeakHeight/maxPeakHeight (доли радиуса кнопки — пределы пульсации),
 *   rotationSpeed (рад/сек, знак = направление), alpha, pulseSpeed, pulsePhase.
 */
private val PlaygroundLayers = listOf(
    SpikeLayer(color = Color(0xFF4DD0E1), minPeakHeight = 0.00f, maxPeakHeight = 0.08f, rotationSpeed = 0.20f, alpha = 0.80f, pulseSpeed = 0.7f, pulsePhase = 0.0f),
//    SpikeLayer(color = Color(0xFFE040FB), minPeakHeight = 0.10f, maxPeakHeight = 0.22f, rotationSpeed = -0.30f, alpha = 0.70f, pulseSpeed = 0.9f, pulsePhase = 2.1f),
    SpikeLayer(color = Color(0xFF7C4DFF), minPeakHeight = 0.05f, maxPeakHeight = 0.12f, rotationSpeed = 0.14f, alpha = 0.70f, pulseSpeed = 1.1f, pulsePhase = 4.2f),
)

/** Третий экран: одна большая кнопка по центру для экспериментов с параметрами. */
@Composable
fun SpikePlaygroundScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize().background(Color(0xFF07070C)),
        contentAlignment = Alignment.Center,
    ) {
        SpikyButton(
            buttonColor = PlaygroundButtonColor,
            layers = PlaygroundLayers,
            peakCount = PlaygroundPeakCount,
            sharpness = PlaygroundSharpness,
            effect = SpikeEffect.GLOW,
            onClick = {},
            modifier = Modifier.fillMaxWidth(0.8f).aspectRatio(1f),
        )
    }
}
