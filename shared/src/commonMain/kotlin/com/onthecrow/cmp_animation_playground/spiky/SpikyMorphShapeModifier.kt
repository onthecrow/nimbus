package com.onthecrow.cmp_animation_playground.spiky

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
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
import kotlin.math.min

private const val TWO_PI_S = 6.2831855f
private const val MAX_SLOTS_S = 20

/**
 * Как [spikyMorphEffect], но эффект строится вокруг ПРОИЗВОЛЬНОЙ формы [shape] (прямоугольник,
 * скруглённый прямоугольник, круг, «таблетка») — спайки растут перпендикулярно её границе и
 * выходят за пределы ноды, не меняя её размера.
 *
 * Реализовано через SDF (см. [spikeShapeShaderSource]): аналитически поддержаны формы, чей
 * `createOutline` даёт `Outline.Rectangle`/`Outline.Rounded` (rect, rounded-rect, circle, pill).
 * Для `Outline.Generic` (произвольный Path) берётся ограничивающий прямоугольник.
 *
 * ВНИМАНИЕ: передавайте тот же [shape], что и у самой кнопки, иначе спайки не совпадут с углами.
 * Эффект только на GPU (AGSL 33+/Skia); на Android < 33 не рисуется. Предки не должны клипать.
 */
fun Modifier.spikyMorphShapeEffect(
    shape: Shape = RectangleShape,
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
): Modifier = this then SpikyMorphShapeElement(
    shape, active, layers, sharpness, collar, effect, effectIntensity, sizeEasing, countEasing, rotationEasing, activationSpec,
)

private data class SpikyMorphShapeElement(
    val shape: Shape,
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
) : ModifierNodeElement<SpikyMorphShapeNode>() {
    override fun create() = SpikyMorphShapeNode(
        shape, active, layers, sharpness, collar, effect, effectIntensity, sizeEasing, countEasing, rotationEasing, activationSpec,
    )

    override fun update(node: SpikyMorphShapeNode) = node.update(
        shape, active, layers, sharpness, collar, effect, effectIntensity, sizeEasing, countEasing, rotationEasing, activationSpec,
    )
}

private class SpikyMorphShapeNode(
    private var shape: Shape,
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
        newShape: Shape,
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
        shape = newShape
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
        // Только GPU: у формы-эффекта нет Canvas-фолбэка.
        shaders = if (effect != SpikeEffect.CANVAS && AgslShader.isSupported()) {
            List(layers.size) { AgslShader(spikeShapeShaderSource(effect)) }
        } else {
            null
        }
    }

    override fun ContentDrawScope.draw() {
        val p = progress.value
        val shaderList = shaders
        if (shaderList != null && p > 0.001f && size.minDimension > 0f) {
            drawSpikes(shaderList, timeSec, p)
        }
        drawContent()
    }

    private fun ContentDrawScope.drawSpikes(shaderList: List<AgslShader>, t: Float, activation: Float) {
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val scale = min(halfW, halfH)
        if (scale <= 0f) return
        // Воротник в px (≥0), домноженный на активацию — растёт из края формы.
        val collarPx = collar.toPx().coerceAtLeast(0f)

        val radius = when (val outline = shape.createOutline(size, layoutDirection, this)) {
            is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x.coerceIn(0f, scale)
            else -> 0f // Rectangle или Generic (ограничивающий прямоугольник)
        }

        val expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f))
        val maxPeak = layers.maxOfOrNull { it.maxPeakHeight } ?: 0.5f
        val margin = scale * (maxPeak + 1.4f)
        val expW = size.width + margin * 2f
        val expH = size.height + margin * 2f

        translate(-margin, -margin) {
            layers.forEachIndexed { index, layer ->
                val maxSpikes = layer.maxSpikes.coerceIn(1, MAX_SLOTS_S)

                val revAbs = abs(t * layer.rotationSpeed) / TWO_PI_S
                val easedRev = floor(revAbs) + rotationEasing.transform(revAbs - floor(revAbs))
                val dir = if (layer.rotationSpeed >= 0f) 1f else -1f
                var rotation = dir * TWO_PI_S * easedRev + index * 0.6f
                rotation -= TWO_PI_S * floor(rotation / TWO_PI_S)

                val fMin = layer.minSpikes.coerceIn(0, maxSpikes).toFloat() / maxSpikes
                val biasLow = -cos(PI.toFloat() * fMin)
                val tri = triangleWaveS(t * layer.countSpeed + index * 0.33f)
                val bias = lerp(biasLow, 1f, countEasing.transform(tri))

                val shader = shaderList[index]
                shader.setFloat2("iResolution", expW, expH)
                shader.setFloat("iTime", t)
                shader.setFloat3("iColor", layer.color.red, layer.color.green, layer.color.blue)
                // Активация: альфа и высота спайков масштабируются прогрессом.
                shader.setFloat("iAlpha", layer.alpha * activation)
                shader.setFloat2("iHalfSize", halfW, halfH)
                shader.setFloat("iRadius", radius)
                shader.setFloat("iScale", scale)
                shader.setFloat("iMaxPeakH", layer.maxPeakHeight * scale * activation)
                shader.setFloat("iExpo", expo)
                shader.setFloat("iRotation", rotation)
                shader.setFloat("iBias", bias)
                shader.setFloat("iSizeSpeed", layer.sizeSpeed)
                shader.setFloat("iCountSpeed", layer.countSpeed)
                shader.setFloat("iMaxSpikes", maxSpikes.toFloat())
                shader.setFloat("iIntensity", effectIntensity.coerceIn(0f, 1f))
                shader.setFloat("iCollar", collarPx * activation)
                shader.draw(this, expW, expH)
            }
        }
    }
}

private fun triangleWaveS(phase: Float): Float {
    val f = phase - floor(phase)
    return 1f - abs(1f - 2f * f)
}
