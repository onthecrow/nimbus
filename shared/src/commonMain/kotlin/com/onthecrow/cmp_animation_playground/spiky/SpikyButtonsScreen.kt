package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ScreenBackground = Color(0xFF07070C)
private val CellBackground = Color(0xFF0B0B14)
private val TitleColor = Color(0xFFEDEDF5)
private val SubtitleColor = Color(0xFF8A8AA0)

/** Preset button configuration for the showcase. */
private data class SpikePreset(
    val title: String,
    val description: String,
    val buttonColor: Color,
    val peakCount: Int,
    val sharpness: Float,
    val layers: List<SpikeLayer>,
)

private val SpikePresets = listOf(
    SpikePreset(
        title = "Базовый · 2 слоя",
        description = "peakCount 10 · sharpness 0.35 · фиолетовый + коралловый навстречу",
        buttonColor = Color(0xFFE6E6EE),
        peakCount = 10,
        sharpness = 0.35f,
        layers = DefaultSpikeLayers,
    ),
    SpikePreset(
        title = "Плотный · 3 слоя",
        description = "peakCount 16 · sharpness 0.28 · разная прозрачность и вращение",
        buttonColor = Color(0xFF15151F),
        peakCount = 16,
        sharpness = 0.28f,
        layers = listOf(
            SpikeLayer(Color(0xFF4DD0E1), minPeakHeight = 0.1f, maxPeakHeight = 0.42f, rotationSpeed = 0.20f, alpha = 0.8f, pulseSpeed = 0.7f, pulsePhase = 0f),
            SpikeLayer(Color(0xFFE040FB), minPeakHeight = 0.1f, maxPeakHeight = 0.42f, rotationSpeed = -0.30f, alpha = 0.7f, pulseSpeed = 0.9f, pulsePhase = 2.1f),
            SpikeLayer(Color(0xFF7C4DFF), minPeakHeight = 0.1f, maxPeakHeight = 0.42f, rotationSpeed = 0.14f, alpha = 0.7f, pulseSpeed = 1.1f, pulsePhase = 4.2f),
        ),
    ),
    SpikePreset(
        title = "Острый · 2 слоя",
        description = "peakCount 7 · sharpness 0.85 · крупная пульсация",
        buttonColor = Color(0xFFFFB74D),
        peakCount = 7,
        sharpness = 0.85f,
        layers = listOf(
            SpikeLayer(Color(0xFFFF7043), minPeakHeight = 0.2f, maxPeakHeight = 0.62f, rotationSpeed = 0.4f, alpha = 0.9f, pulseSpeed = 1.2f, pulsePhase = 0f),
            SpikeLayer(Color(0xFF9575FF), minPeakHeight = 0.2f, maxPeakHeight = 0.62f, rotationSpeed = -0.3f, alpha = 0.85f, pulseSpeed = 1.0f, pulsePhase = 3.14159f),
        ),
    ),
)

/**
 * Second screen: a round button with layers of "spikes" in four rendering variants
 * (Canvas + three shader effects), shown across several preset configurations.
 */
@Composable
fun SpikyButtonsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScreenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Spiky Buttons", color = TitleColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "Круглая кнопка со слоями «пиков» из кривых Безье. Плотность и острота — общие; " +
                "цвет, прозрачность, пределы высоты и скорость вращения — на каждый слой.",
            color = SubtitleColor,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        for (preset in SpikePresets) {
            PresetSection(preset)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PresetSection(preset: SpikePreset) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(preset.title, color = TitleColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(preset.description, color = SubtitleColor, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(8.dp))
        val effects = SpikeEffect.entries
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpikeCell(preset, effects[0], Modifier.weight(1f))
                SpikeCell(preset, effects[1], Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpikeCell(preset, effects[2], Modifier.weight(1f))
                SpikeCell(preset, effects[3], Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SpikeCell(preset: SpikePreset, effect: SpikeEffect, modifier: Modifier = Modifier) {
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(CellBackground),
            contentAlignment = Alignment.Center,
        ) {
            SpikyButton(
                buttonColor = preset.buttonColor,
                layers = preset.layers,
                peakCount = preset.peakCount,
                sharpness = preset.sharpness,
                effect = effect,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(effect.title, color = TitleColor, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        Text(effect.subtitle, color = SubtitleColor, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }
}
