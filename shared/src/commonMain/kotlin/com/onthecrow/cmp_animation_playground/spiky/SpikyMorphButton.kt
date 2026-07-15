package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

private const val TWO_PI = 6.2831855f
private const val PI_F = 3.1415926f

/** Максимум слотов — совпадает с длиной цикла в [spikeMorphShaderSource]. */
private const val MAX_SLOTS = 20

/**
 * Круглая кнопка со слоями «пиков», у которых КОЛИЧЕСТВО спайков плавно морфится между
 * [SpikeMorphLayer.minSpikes] и [SpikeMorphLayer.maxSpikes].
 *
 * Позиция каждого спайка задаётся накопленным весом (а не фиксированным слотом): угловая
 * ширина «кармана» ∝ вес слота, поэтому исчезающий спайк схлопывается в ноль и соседи
 * затягивают дыру — без пустот. Присутствие/количество и индивидуальная высота разведены
 * (countSpeed и sizeSpeed), спайки появляются/исчезают строго на высоте 0.
 *
 * Все три анимации принимают интерполятор ([Easing], тот что внутри `tween`):
 * - [countEasing] — тайминг морфа количества (в Canvas и в шейдере);
 * - [rotationEasing] — нелинейность вращения (по оборотам; Linear = равномерно; везде);
 * - [sizeEasing] — форма «прорастания» спайка (полноценно в Canvas; в шейдере — smoothstep).
 */
@Composable
fun SpikyMorphButton(
    buttonColor: Color,
    modifier: Modifier = Modifier,
    layers: List<SpikeMorphLayer> = DefaultMorphLayers,
    sharpness: Float = 0.35f,
    effect: SpikeEffect = SpikeEffect.GLOW,
    effectIntensity: Float = 1f,
    sizeEasing: Easing = FastOutSlowInEasing,
    countEasing: Easing = FastOutSlowInEasing,
    rotationEasing: Easing = LinearEasing,
    onClick: () -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    val time by rememberOrbTime()
    val supported = remember { AgslShader.isSupported() }
    val useShader = effect != SpikeEffect.CANVAS && supported
    val shaders = remember(effect, layers.size, useShader) {
        if (useShader) List(layers.size) { AgslShader(spikeMorphShaderSource(effect)) } else null
    }
    val expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f))

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val buttonDiameter = minOf(maxWidth, maxHeight) * 0.52f

        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val buttonR = buttonDiameter.toPx() / 2f
            val baseR = buttonR * 1.06f
            layers.forEachIndexed { index, layer ->
                val maxSpikes = layer.maxSpikes.coerceIn(1, MAX_SLOTS)

                // Вращение с Easing (по оборотам) + свёртка в [0, 2π).
                val revAbs = abs(time * layer.rotationSpeed) / TWO_PI
                val easedRev = floor(revAbs) + rotationEasing.transform(revAbs - floor(revAbs))
                val dir = if (layer.rotationSpeed >= 0f) 1f else -1f
                var rotation = dir * TWO_PI * easedRev + index * 0.6f
                rotation -= TWO_PI * floor(rotation / TWO_PI)

                // Морф количества: bias едет между biasLow (≈minSpikes) и 1 (=maxSpikes) через Easing.
                val fMin = layer.minSpikes.coerceIn(0, maxSpikes).toFloat() / maxSpikes
                val biasLow = -cos(PI.toFloat() * fMin)
                val tri = triangleWave(time * layer.countSpeed + index * 0.33f)
                val bias = lerp(biasLow, 1f, countEasing.transform(tri))

                val maxPeakPx = layer.maxPeakHeight * buttonR

                if (shaders == null) {
                    drawMorphLayer(center, baseR, maxPeakPx, maxSpikes, expo, rotation, bias, layer.sizeSpeed, layer.countSpeed, time, sizeEasing, layer.color, layer.alpha)
                } else {
                    shaders[index].apply {
                        setFloat2("iResolution", size.width, size.height)
                        setFloat("iTime", time)
                        setFloat3("iColor", layer.color.red, layer.color.green, layer.color.blue)
                        setFloat("iAlpha", layer.alpha)
                        setFloat("iButtonR", buttonR)
                        setFloat("iBaseR", baseR)
                        setFloat("iMaxSpikes", maxSpikes.toFloat())
                        setFloat("iExpo", expo)
                        setFloat("iMaxPeakH", maxPeakPx)
                        setFloat("iRotation", rotation)
                        setFloat("iBias", bias)
                        setFloat("iSizeSpeed", layer.sizeSpeed)
                        setFloat("iCountSpeed", layer.countSpeed)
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

/** Треугольная волна 0→1→0 с периодом 1 по [phase]. */
private fun triangleWave(phase: Float): Float {
    val f = phase - floor(phase)
    return 1f - abs(1f - 2f * f)
}

private fun frac(x: Float): Float = x - floor(x)

private fun midpoint(a: Offset, b: Offset): Offset = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)

/**
 * Canvas-версия морф-слоя. Та же cumulative-раскладка, что в шейдере: вес слота задаёт ширину
 * его углового кармана, поэтому исчезающие спайки не оставляют дыр. [sizeEasing] применяется
 * к «прорастанию» спайка (в шейдере на этом месте smoothstep).
 */
private fun DrawScope.drawMorphLayer(
    center: Offset,
    baseR: Float,
    maxPeakPx: Float,
    maxSpikes: Int,
    expo: Float,
    rotation: Float,
    bias: Float,
    sizeSpeed: Float,
    countSpeed: Float,
    time: Float,
    sizeEasing: Easing,
    color: Color,
    alpha: Float,
) {
    // Веса и индивидуальные размеры слотов — один раз на кадр.
    val weights = FloatArray(maxSpikes)
    val sizes = FloatArray(maxSpikes)
    var total = 0f
    for (i in 0 until maxSpikes) {
        val phaseA = TWO_PI * frac(i * 0.6180339f)
        val phaseB = TWO_PI * frac(i * 0.7548777f)
        val raw = (sin(countSpeed * time + phaseA) + bias).coerceIn(0f, 1f)
        // smootherstep — тот же сглаженный вес, что в шейдере (плавное появление/схлопывание).
        val sw = raw * raw * raw * (raw * (raw * 6f - 15f) + 10f)
        weights[i] = sw
        sizes[i] = 0.65f + 0.35f * sin(sizeSpeed * time + phaseB)
        total += sw
    }

    val n = maxOf(maxSpikes * 14, 120)
    val points = ArrayList<Offset>(n)
    for (j in 0 until n) {
        val ang = j.toFloat() / n * TWO_PI
        var r = baseR
        if (total > 0.0001f) {
            val target = frac((ang - rotation) / TWO_PI) * total
            var acc = 0f
            for (i in 0 until maxSpikes) {
                val w = weights[i]
                if (w > 0.00001f && target >= acc && target < acc + w) {
                    val within = (target - acc) / w
                    val bump = sin(PI_F * within).coerceAtLeast(0f).pow(expo)
                    r = baseR + maxPeakPx * sizes[i] * sizeEasing.transform(w.coerceIn(0f, 1f)) * bump
                    break
                }
                acc += w
            }
        }
        points.add(Offset(center.x + cos(ang) * r, center.y + sin(ang) * r))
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
