package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusLayer
import com.onthecrow.nimbus.NimbusMotion
import com.onthecrow.nimbus.nimbus
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * SANDBOX SCREEN: two buttons. Tweak the values below and rebuild.
 * ==================================================================================
 * Button 1 — the regular one (AGSL Glow). Shared parameters:
 */
private val PlaygroundButtonColor = Color(0xFF15151F)   // button color
private const val PlaygroundPeakCount = 6               // peak density (shared)
private const val PlaygroundSharpness = 0.18f            // sharpness 0..1 (0 — rounded, 1 — sharp)
private const val PlaygroundEffectIntensity = 1.0f       // effect (glow) intensity 0..1

/*
 * Layers (the number of layers = the size of the list). Each layer has:
 *   color, minPeakHeight/maxPeakHeight (fractions of the button radius — the pulsation limits),
 *   rotationSpeed (rad/sec, the sign = the direction), alpha, pulseSpeed, pulsePhase.
 */
private val PlaygroundLayers = listOf(
    SpikeLayer(color = Color(0xFF4DD0E1), minPeakHeight = 0.00f, maxPeakHeight = 0.08f, rotationSpeed = 0.20f, alpha = 0.80f, pulseSpeed = 0.7f, pulsePhase = 0.0f),
//    SpikeLayer(color = Color(0xFFE040FB), minPeakHeight = 0.10f, maxPeakHeight = 0.22f, rotationSpeed = -0.30f, alpha = 0.70f, pulseSpeed = 0.9f, pulsePhase = 2.1f),
    SpikeLayer(color = Color(0xFF7C4DFF), minPeakHeight = 0.05f, maxPeakHeight = 0.12f, rotationSpeed = 0.14f, alpha = 0.70f, pulseSpeed = 1.1f, pulsePhase = 4.2f),
)

/*
 * ----------------------------------------------------------------------------------
 * Button 2 — morph (the spike count smoothly morphs min↔max, spikes appear/disappear
 * at zero height). Interpolators (Easing, the one inside tween):
 *   MorphCountEasing / MorphRotationEasing apply both in the shader and in Canvas;
 *   MorphSizeEasing — fully in Canvas; in the shader the size is smoothed via smoothstep.
 */
private val MorphButtonColor = Color(0xFF15151F)
private const val MorphSharpness = 0.40f
private val MorphSizeEasing: Easing = FastOutSlowInEasing
private val MorphCountEasing: Easing = FastOutSlowInEasing
private val MorphRotationEasing: Easing = LinearEasing
private const val MorphEffectIntensity = 0.4f            // effect (glow) intensity 0..1 (1 = as before)

/*
 * Morph layers. Each has: color, minSpikes/maxSpikes (the count range), maxPeakHeight,
 * rotationSpeed, sizeSpeed (height pulsation), countSpeed (the count morph speed), alpha.
 */
private val MorphLayers = listOf(
    SpikeMorphLayer(color = Color(0xFF4DD0E1), minSpikes = 6, maxSpikes = 9, maxPeakHeight = 0.2f, rotationSpeed = 0.20f, sizeSpeed = 1.3f, countSpeed = 0.10f, alpha = 0.80f),
//    SpikeMorphLayer(color = Color(0xFFE040FB), minSpikes = 2, maxSpikes = 10, maxPeakHeight = 0.45f, rotationSpeed = -0.25f, sizeSpeed = 1.0f, countSpeed = 0.50f, alpha = 0.70f),
    SpikeMorphLayer(color = Color(0xFF7C4DFF), minSpikes = 5, maxSpikes = 6, maxPeakHeight = 0.15f, rotationSpeed = 0.15f, sizeSpeed = 1.5f, countSpeed = 0.08f, alpha = 0.70f),
)

/*
 * ----------------------------------------------------------------------------------
 * Variant A (a separate implementation): SEPARATED spikes, the width does not depend on the "pocket".
 * A layer has a mode: RIGID (shared rotation) or INDEPENDENT (each one on its own).
 */
private val SeparatedRigidLayers = listOf(
    SpikeSeparatedLayer(Color(0xFF4DD0E1), minSpikes = 5, maxSpikes = 9, maxPeakHeight = 0.12f, mode = SpikeMotionMode.RIGID, rotationSpeed = 0.20f, alpha = 0.80f),
    SpikeSeparatedLayer(Color(0xFF7C4DFF), minSpikes = 4, maxSpikes = 7, maxPeakHeight = 0.2f, mode = SpikeMotionMode.RIGID, rotationSpeed = -0.15f, alpha = 0.75f),
)
private val SeparatedIndependentLayers = listOf(
    SpikeSeparatedLayer(Color(0xFF4DD0E1), minSpikes = 5, maxSpikes = 9, maxPeakHeight = 0.12f, mode = SpikeMotionMode.INDEPENDENT, wobbleAmount = 0.35f, wobbleSpeed = 0.6f, alpha = 0.80f),
    SpikeSeparatedLayer(Color(0xFF7C4DFF), minSpikes = 4, maxSpikes = 7, maxPeakHeight = 0.2f, mode = SpikeMotionMode.INDEPENDENT, wobbleAmount = 0.45f, wobbleSpeed = 0.8f, alpha = 0.75f),
)

// The same settings expressed with the Nimbus library's types, for the button that consumes the
// published artifact.
private val NimbusRigidLayers = listOf(
    NimbusLayer(Color(0xFF4DD0E1), minSpikesCount = 5, maxSpikesCount = 9, maxPeakHeight = 0.12f, motionMode = NimbusMotion.RIGID, rotationSpeed = 0.20f, alpha = 0.80f),
    NimbusLayer(Color(0xFF7C4DFF), minSpikesCount = 4, maxSpikesCount = 7, maxPeakHeight = 0.2f, motionMode = NimbusMotion.RIGID, rotationSpeed = -0.15f, alpha = 0.75f),
)

/** Third screen: two centered buttons for experimenting with the parameters. */
@Composable
fun SpikePlaygroundScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07070C))
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        Label("SpikyButton")
        SpikyButton(
            buttonColor = PlaygroundButtonColor,
            layers = PlaygroundLayers,
            peakCount = PlaygroundPeakCount,
            sharpness = PlaygroundSharpness,
            effect = SpikeEffect.GLOW,
            effectIntensity = PlaygroundEffectIntensity,
            onClick = {},
            modifier = Modifier.fillMaxWidth(0.72f).aspectRatio(1f),
        )
        Spacer(Modifier.height(24.dp))
        Label("SpikyMorphButton")
        SpikyMorphButton(
            buttonColor = MorphButtonColor,
            layers = MorphLayers,
            sharpness = MorphSharpness,
            effect = SpikeEffect.GLOW,
            effectIntensity = MorphEffectIntensity,
            sizeEasing = MorphSizeEasing,
            countEasing = MorphCountEasing,
            rotationEasing = MorphRotationEasing,
            onClick = {},
            modifier = Modifier.fillMaxWidth(0.72f).aspectRatio(1f),
        )
        Spacer(Modifier.height(32.dp))
        Label("Modifier.spikyMorphEffect (эффект за границами круга 120dp)")
        Spacer(Modifier.height(56.dp))
        Surface(
            onClick = {},
            shape = CircleShape,
            color = MorphButtonColor,
            modifier = Modifier
                .size(120.dp)
                .spikyMorphEffect(
                    layers = MorphLayers,
                    sharpness = MorphSharpness,
                    effect = SpikeEffect.GLOW,
                    effectIntensity = MorphEffectIntensity,
                    sizeEasing = MorphSizeEasing,
                    countEasing = MorphCountEasing,
                    rotationEasing = MorphRotationEasing,
                ),
        ) {}
        Spacer(Modifier.height(48.dp))
        Label("Modifier.spikyMorphShapeEffect (произвольная форма — rounded rect)")
        Spacer(Modifier.height(48.dp))
        val rectShape = RoundedCornerShape(28.dp)
        Surface(
            onClick = {},
            shape = rectShape,
            color = MorphButtonColor,
            modifier = Modifier
                .size(width = 200.dp, height = 120.dp)
                .spikyMorphShapeEffect(
                    shape = rectShape,
                    layers = MorphLayers,
                    sharpness = MorphSharpness,
                    effect = SpikeEffect.GLOW,
                    effectIntensity = MorphEffectIntensity,
                    sizeEasing = MorphSizeEasing,
                    countEasing = MorphCountEasing,
                    rotationEasing = MorphRotationEasing,
                ),
        ) {}
        Spacer(Modifier.height(48.dp))
        Label("Вариант A · spikySeparatedEffect · RIGID (общее вращение)")
        Spacer(Modifier.height(52.dp))
        Surface(
            onClick = {},
            shape = CircleShape,
            color = MorphButtonColor,
            modifier = Modifier
                .size(140.dp)
                .spikySeparatedEffect(
                    shape = CircleShape,
                    layers = SeparatedRigidLayers,
                    effect = SpikeEffect.GLOW,
                    effectIntensity = 1f,
                ),
        ) {}
        Spacer(Modifier.height(52.dp))
        Label("Вариант A · spikySeparatedEffect · INDEPENDENT (каждый сам по себе)")
        Spacer(Modifier.height(52.dp))
        Surface(
            onClick = {},
            shape = CircleShape,
            color = MorphButtonColor,
            modifier = Modifier
                .size(140.dp)
                .spikySeparatedEffect(
                    shape = CircleShape,
                    layers = SeparatedIndependentLayers,
                    effect = SpikeEffect.GLOW,
                    effectIntensity = 1f,
                ),
        ) {}
        Spacer(Modifier.height(48.dp))
        Label("Индикатор активности (тап по кнопке — плавно вкл/выкл)")
        Spacer(Modifier.height(52.dp))
        var indicatorActive by remember { mutableStateOf(false) }
        val indicatorColor by animateColorAsState(
            targetValue = if (indicatorActive) Color(0xFF4DD0E1) else Color(0xFF20202C),
            animationSpec = tween(700),
        )
        Surface(
            onClick = { indicatorActive = !indicatorActive },
            shape = CircleShape,
            color = indicatorColor,
            modifier = Modifier
                .size(120.dp)
                .spikySeparatedEffect(
                    shape = CircleShape,
                    active = indicatorActive,
                    layers = SeparatedRigidLayers,
                    effect = SpikeEffect.GLOW,
                    effectIntensity = 1f,
                    activationSpec = tween(700),
                ),
        ) {}
        Spacer(Modifier.height(64.dp))
        Label("Side-by-side: старый SkSL vs новый Fast (тап — вкл/выкл, должны быть 1:1)")
        Spacer(Modifier.height(52.dp))
        var oldActive by remember { mutableStateOf(false) }
        var fastActive by remember { mutableStateOf(false) }
        val oldColor by animateColorAsState(
            targetValue = if (oldActive) Color(0xFF4DD0E1) else Color(0xFF20202C),
            animationSpec = tween(700),
        )
        val fastColor by animateColorAsState(
            targetValue = if (fastActive) Color(0xFF4DD0E1) else Color(0xFF20202C),
            animationSpec = tween(700),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(72.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    onClick = { oldActive = !oldActive },
                    shape = CircleShape,
                    color = oldColor,
                    modifier = Modifier
                        .size(120.dp)
                        .spikySeparatedEffect(
                            shape = CircleShape,
                            active = oldActive,
                            layers = SeparatedRigidLayers,
                            effect = SpikeEffect.GLOW,
                            effectIntensity = 1f,
                            activationSpec = tween(700),
                        ),
                ) {}
                Spacer(Modifier.height(48.dp))
                Label("SkSL (старый)")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    onClick = { fastActive = !fastActive },
                    shape = CircleShape,
                    color = fastColor,
                    modifier = Modifier
                        .size(120.dp)
                        .nimbus(
                            shape = CircleShape,
                            active = fastActive,
                            layers = NimbusRigidLayers,
                            effect = NimbusEffect.GLOW,
                            effectIntensity = 1f,
                            activationSpec = tween(700),
                        ),
                ) {}
                Spacer(Modifier.height(48.dp))
                Label("Fast → библиотека Nimbus")
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text = text,
        color = Color(0xFF8A8AA0),
        fontSize = 12.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}
