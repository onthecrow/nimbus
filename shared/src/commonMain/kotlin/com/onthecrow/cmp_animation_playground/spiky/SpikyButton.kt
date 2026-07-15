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
 * Круглая кнопка со слоями «пиков» (кривые Безье) вокруг неё.
 *
 * Каждый слой — «цветок», у которого радиус колеблется между ямкой (iBaseR) и пиком.
 * Слои по умолчанию сдвинуты по фазе так, что пики одного попадают в ямки другого; каждый
 * вращается со своей скоростью и «дышит» высотой пиков между [SpikeLayer.minPeakHeight] и
 * [SpikeLayer.maxPeakHeight].
 *
 * @param buttonColor цвет центральной кнопки
 * @param layers слои пиков (количество слоёв = размер списка)
 * @param peakCount плотность пиков — общая для всех слоёв (иначе пики/ямки не совпадут)
 * @param sharpness острота пиков 0..1 (0 — округлые лепестки, 1 — острые шипы)
 * @param effect способ отрисовки слоёв ([SpikeEffect])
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

        // Слои пиков рисуются позади кнопки, на всю площадь ячейки.
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val buttonR = buttonDiameter.toPx() / 2f
            // Долина пиков лежит чуть ЗА краем кнопки, поэтому основания пиков образуют
            // видимый связующий «воротник» — пики соединены друг с другом у основания.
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

/** Гладкий замкнутый «цветок» через квадратичные кривые Безье (по средним точкам семплов). */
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
