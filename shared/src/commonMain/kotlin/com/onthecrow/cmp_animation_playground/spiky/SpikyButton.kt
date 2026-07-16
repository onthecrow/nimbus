package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.util.lerp
import com.onthecrow.cmp_animation_playground.playground.rememberOrbTime
import com.onthecrow.cmp_animation_playground.shadercore.AgslShader
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private const val TWO_PI = 6.2831855f

/**
 * A round button with layers of "peaks" (Bezier curves) around it.
 *
 * Every layer is a "flower" whose radius oscillates between a valley (iBaseR) and a peak.
 * By default the layers are phase-shifted so that the peaks of one land in the valleys of another;
 * each rotates at its own speed and "breathes" its peak height between [SpikeLayer.minPeakHeight]
 * and [SpikeLayer.maxPeakHeight].
 *
 * @param buttonColor color of the central button
 * @param layers the peak layers (layer count = list size)
 * @param peakCount peak density — shared by all layers (otherwise peaks/valleys won't line up)
 * @param sharpness peak sharpness 0..1 (0 — rounded petals, 1 — sharp spikes)
 * @param effect how the layers are drawn ([SpikeEffect])
 */
@Composable
fun SpikyButton(
    buttonColor: Color,
    modifier: Modifier = Modifier,
    layers: List<SpikeLayer> = DefaultSpikeLayers,
    peakCount: Int = 10,
    sharpness: Float = 0.35f,
    effect: SpikeEffect = SpikeEffect.GLOW,
    effectIntensity: Float = 1f,
    onClick: () -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    val time by rememberOrbTime()
    val supported = remember { AgslShader.isSupported() }
    val useShader = effect != SpikeEffect.CANVAS && supported
    val shaders = remember(effect, layers.size, useShader) {
        if (useShader) List(layers.size) { AgslShader(spikeShaderSource(effect)) } else null
    }
    val expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f))

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val buttonDiameter = minOf(maxWidth, maxHeight) * 0.52f

        // The peak layers are drawn behind the button, across the whole area of the cell.
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val buttonR = buttonDiameter.toPx() / 2f
            // The valley of the peaks sits slightly BEYOND the button's edge, so the peak bases form
            // a visible connecting "collar" — the peaks are joined to one another at their base.
            val baseR = buttonR * 1.06f
            layers.forEachIndexed { index, layer ->
                val rotation = time * layer.rotationSpeed
                val phase = if (layers.size <= 1) 0f
                    else index.toFloat() / layers.size * (TWO_PI / peakCount)
                val angleOffset = rotation + phase
                val pulse = 0.5f + 0.5f * sin(time * layer.pulseSpeed + layer.pulsePhase)
                val peakPx = lerp(layer.minPeakHeight, layer.maxPeakHeight, pulse) * buttonR

                if (shaders == null) {
                    drawSpikeLayer(center, baseR, peakPx, peakCount, expo, angleOffset, layer.color, layer.alpha)
                } else {
                    shaders[index].apply {
                        setFloat2("iResolution", size.width, size.height)
                        setFloat("iTime", time)
                        setFloat3("iColor", layer.color.red, layer.color.green, layer.color.blue)
                        setFloat("iAlpha", layer.alpha)
                        setFloat("iButtonR", buttonR)
                        setFloat("iBaseR", baseR)
                        setFloat("iPeakH", peakPx)
                        setFloat("iPeakCount", peakCount.toFloat())
                        setFloat("iExpo", expo)
                        setFloat("iAngle", angleOffset)
                        setFloat("iIntensity", effectIntensity.coerceIn(0f, 1f))
                        draw(this@Canvas, size.width, size.height)
                    }
                }
            }
        }

        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = buttonColor,
            modifier = Modifier.size(buttonDiameter),
        ) {
            Box(contentAlignment = Alignment.Center) { content() }
        }
    }
}

/** A smooth closed "flower" built from quadratic Bezier curves (through the sample midpoints). */
private fun DrawScope.drawSpikeLayer(
    center: Offset,
    baseR: Float,
    peakPx: Float,
    peakCount: Int,
    expo: Float,
    angleOffset: Float,
    color: Color,
    alpha: Float,
) {
    val n = maxOf(peakCount * 8, 64)
    val points = ArrayList<Offset>(n)
    for (i in 0 until n) {
        val a = i.toFloat() / n * TWO_PI
        val c = 0.5f + 0.5f * cos(peakCount.toFloat() * (a - angleOffset))
        val profile = c.coerceAtLeast(0f).pow(expo)
        val r = baseR + peakPx * profile
        points.add(Offset(center.x + cos(a) * r, center.y + sin(a) * r))
    }

    val path = Path()
    val start = midpoint(points[n - 1], points[0])
    path.moveTo(start.x, start.y)
    for (i in 0 until n) {
        val next = points[(i + 1) % n]
        val mid = midpoint(points[i], next)
        path.quadraticTo(points[i].x, points[i].y, mid.x, mid.y)
    }
    path.close()
    drawPath(path, color = color, alpha = alpha.coerceIn(0f, 1f))
}

private fun midpoint(a: Offset, b: Offset): Offset = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
