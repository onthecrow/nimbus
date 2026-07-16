package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.onthecrow.cmp_animation_playground.shadercore.AgslShader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

private const val TWO_PI = 6.2831855f
private const val PI_F = 3.1415926f
private const val MAX_SLOTS = 20

/**
 * Применяет эффект [SpikyMorphButton] к любой composable-функции: слои «пиков» рисуются ВОКРУГ
 * ноды и ВЫХОДЯТ ЗА ЕЁ ГРАНИЦЫ, при этом размер самой ноды не меняется (эффект — только отрисовка).
 *
 * Реализовано кастомной [DrawModifierNode]: draw-модификаторы в Compose по умолчанию не клипаются
 * своими границами, поэтому спайки рисуются в расширенном прямоугольнике и попадают за пределы ноды.
 * Важно: чтобы эффект был виден, предки не должны обрезать содержимое (`clip`, `verticalScroll` у
 * самого края вьюпорта, `graphicsLayer(clip=true)`), и вокруг ноды должно быть свободное место.
 *
 * Форма сейчас радиальная (рассчитана на круглую ноду). Произвольный [androidx.compose.ui.graphics.Shape]
 * — вторая итерация.
 *
 * Параметры совпадают с [SpikyMorphButton]. Порядок в цепочке: сначала задайте размер
 * (например `Modifier.size(120.dp)`), затем `.spikyMorphEffect(...)`.
 */
fun Modifier.spikyMorphEffect(
    active: Boolean = true,
    layers: List<SpikeMorphLayer> = DefaultMorphLayers,
    sharpness: Float = 0.35f,
    collar: Dp = 4.dp,
    effect: SpikeEffect = SpikeEffect.GLOW,
    effectIntensity: Float = 1f,
    sizeEasing: Easing = FastOutSlowInEasing,
    countEasing: Easing = FastOutSlowInEasing,
    rotationEasing: Easing = LinearEasing,
    activationSpec: AnimationSpec<Float> = tween(600),
): Modifier = this then SpikyMorphEffectElement(
    active, layers, sharpness, collar, effect, effectIntensity, sizeEasing, countEasing, rotationEasing, activationSpec,
)

private data class SpikyMorphEffectElement(
    val active: Boolean,
    val layers: List<SpikeMorphLayer>,
    val sharpness: Float,
    val collar: Dp,
    val effect: SpikeEffect,
    val effectIntensity: Float,
    val sizeEasing: Easing,
    val countEasing: Easing,
    val rotationEasing: Easing,
    val activationSpec: AnimationSpec<Float>,
) : ModifierNodeElement<SpikyMorphEffectNode>() {
    override fun create() = SpikyMorphEffectNode(
        active, layers, sharpness, collar, effect, effectIntensity, sizeEasing, countEasing, rotationEasing, activationSpec,
    )

    override fun update(node: SpikyMorphEffectNode) = node.update(
        active, layers, sharpness, collar, effect, effectIntensity, sizeEasing, countEasing, rotationEasing, activationSpec,
    )
}

private class SpikyMorphEffectNode(
    private var active: Boolean,
    private var layers: List<SpikeMorphLayer>,
    private var sharpness: Float,
    private var collar: Dp,
    private var effect: SpikeEffect,
    private var effectIntensity: Float,
    private var sizeEasing: Easing,
    private var countEasing: Easing,
    private var rotationEasing: Easing,
    private var activationSpec: AnimationSpec<Float>,
) : Modifier.Node(), DrawModifierNode {

    private var shaders: List<AgslShader>? = null
    private var timeSec: Float = 0f
    private val progress = Animatable(if (active) 1f else 0f)
    private var progressJob: Job? = null

    override fun onAttach() {
        rebuildShaders()
        // Собственный кадровый цикл ноды (coroutineScope живёт, пока нода прикреплена).
        coroutineScope.launch {
            var startNanos = 0L
            while (true) {
                withInfiniteAnimationFrameNanos { now ->
                    if (startNanos == 0L) startNanos = now
                    timeSec = (now - startNanos) / 1_000_000_000f
                }
                invalidateDraw()
            }
        }
    }

    fun update(
        newActive: Boolean,
        newLayers: List<SpikeMorphLayer>,
        newSharpness: Float,
        newCollar: Dp,
        newEffect: SpikeEffect,
        newIntensity: Float,
        newSizeEasing: Easing,
        newCountEasing: Easing,
        newRotationEasing: Easing,
        newActivationSpec: AnimationSpec<Float>,
    ) {
        val needRebuild = newEffect != effect || newLayers.size != layers.size
        val activeChanged = newActive != active
        active = newActive
        layers = newLayers
        sharpness = newSharpness
        collar = newCollar
        effect = newEffect
        effectIntensity = newIntensity
        sizeEasing = newSizeEasing
        countEasing = newCountEasing
        rotationEasing = newRotationEasing
        activationSpec = newActivationSpec
        if (needRebuild) rebuildShaders()
        if (activeChanged) {
            progressJob?.cancel()
            progressJob = coroutineScope.launch { progress.animateTo(if (newActive) 1f else 0f, activationSpec) }
        }
        invalidateDraw()
    }

    private fun rebuildShaders() {
        shaders = if (effect != SpikeEffect.CANVAS && AgslShader.isSupported()) {
            List(layers.size) { AgslShader(spikeMorphShaderSource(effect)) }
        } else {
            null
        }
    }

    override fun ContentDrawScope.draw() {
        val p = progress.value
        if (p > 0.001f && size.minDimension > 0f) drawSpikes(timeSec, p)
        drawContent()
    }

    private fun DrawScope.drawSpikes(t: Float, activation: Float) {
        val buttonR = size.minDimension / 2f
        // «Воротник» = ширина связующего кольца у края кнопки (в dp, ≥0 → база не уходит внутрь).
        // Растёт из края кнопки вместе с активацией, иначе кромка резко «проявляется» кольцом.
        val collarPx = collar.toPx().coerceAtLeast(0f)
        val baseR = buttonR + collarPx * activation
        val expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f))
        val maxPeak = layers.maxOfOrNull { it.maxPeakHeight } ?: 0.5f
        // Запас вокруг ноды под пики + свечение (эффект рисуется в расширенном прямоугольнике).
        val margin = buttonR * (maxPeak + 1.4f)
        val expW = size.width + margin * 2f
        val expH = size.height + margin * 2f
        val shaderList = shaders

        translate(-margin, -margin) {
            val center = Offset(expW / 2f, expH / 2f)
            layers.forEachIndexed { index, layer ->
                val maxSpikes = layer.maxSpikes.coerceIn(1, MAX_SLOTS)

                val revAbs = abs(t * layer.rotationSpeed) / TWO_PI
                val easedRev = floor(revAbs) + rotationEasing.transform(revAbs - floor(revAbs))
                val dir = if (layer.rotationSpeed >= 0f) 1f else -1f
                var rotation = dir * TWO_PI * easedRev + index * 0.6f
                rotation -= TWO_PI * floor(rotation / TWO_PI)

                val fMin = layer.minSpikes.coerceIn(0, maxSpikes).toFloat() / maxSpikes
                val biasLow = -cos(PI.toFloat() * fMin)
                val tri = triangleWave(t * layer.countSpeed + index * 0.33f)
                val bias = lerp(biasLow, 1f, countEasing.transform(tri))

                // Активация: высота спайков и альфа масштабируются прогрессом (плавное появление).
                val maxPeakPx = layer.maxPeakHeight * buttonR * activation

                if (shaderList == null) {
                    drawMorphLayerCanvas(center, baseR, maxPeakPx, maxSpikes, expo, rotation, bias, layer.sizeSpeed, layer.countSpeed, t, sizeEasing, layer.color, layer.alpha * activation)
                } else {
                    val shader = shaderList[index]
                    shader.setFloat2("iResolution", expW, expH)
                    shader.setFloat("iTime", t)
                    shader.setFloat3("iColor", layer.color.red, layer.color.green, layer.color.blue)
                    shader.setFloat("iAlpha", layer.alpha * activation)
                    shader.setFloat("iButtonR", buttonR)
                    shader.setFloat("iBaseR", baseR)
                    shader.setFloat("iMaxSpikes", maxSpikes.toFloat())
                    shader.setFloat("iExpo", expo)
                    shader.setFloat("iMaxPeakH", maxPeakPx)
                    shader.setFloat("iRotation", rotation)
                    shader.setFloat("iBias", bias)
                    shader.setFloat("iSizeSpeed", layer.sizeSpeed)
                    shader.setFloat("iCountSpeed", layer.countSpeed)
                    shader.setFloat("iIntensity", effectIntensity.coerceIn(0f, 1f))
                    shader.draw(this, expW, expH)
                }
            }
        }
    }
}

private fun triangleWave(phase: Float): Float {
    val f = phase - floor(phase)
    return 1f - abs(1f - 2f * f)
}

private fun frac(x: Float): Float = x - floor(x)

private fun midpoint(a: Offset, b: Offset): Offset = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)

/** Дубликат cumulative-раскладки из [SpikyMorphButton] (чтобы не менять саму кнопку). */
private fun DrawScope.drawMorphLayerCanvas(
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
    val weights = FloatArray(maxSpikes)
    val sizes = FloatArray(maxSpikes)
    var total = 0f
    for (i in 0 until maxSpikes) {
        val phaseA = TWO_PI * frac(i * 0.6180339f)
        val phaseB = TWO_PI * frac(i * 0.7548777f)
        val raw = (sin(countSpeed * time + phaseA) + bias).coerceIn(0f, 1f)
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
