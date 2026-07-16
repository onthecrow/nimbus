package com.onthecrow.nimbus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.onthecrow.nimbus.shadercore.AgslShader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val TWO_PI = 6.2831855f
private const val MAX_SLOTS = 20

/**
 * Анимированный «нимб» — кольцо светящихся спайков вокруг формы [shape], растущее ЗА границами
 * ноды (её размер не меняется). Применяется к любому composable как обычный [Modifier].
 *
 * ИНДИКАЦИЯ АКТИВНОСТИ: [active] плавно включает/выключает эффект через [activationSpec]
 * (спайки вырастают из формы, свечение появляется; при выключении — тают). В простое нода не
 * перерисовывается.
 *
 * Рендер (API один и тот же, вид идентичный):
 *   - iOS / Desktop / Web — Skia SkSL;
 *   - Android 33+ — AGSL;
 *   - Android 29–32 — offscreen GLSL ES + HardwareBuffer (zero-copy);
 *   - Android 26–28 — offscreen GLSL ES + glReadPixels (медленнее, вид тот же);
 *   - если GL недоступен — Canvas-фолбэк (силуэт тот же, свечение проще).
 *
 * Передавайте тот же [shape], что и у самого composable. Предки не должны обрезать содержимое (clip).
 *
 * @param shape форма, вокруг которой строится нимб
 * @param active вкл/выкл (для индикатора активности); анимируется через [activationSpec]
 * @param layers слои спайков ([NimbusLayer])
 * @param sharpness острота спайков 0..1
 * @param collar ширина связующего «воротника» у основания спайков (0 — без воротника)
 * @param effect визуальный стиль ([NimbusEffect])
 * @param effectIntensity интенсивность эффекта 0..1
 * @param countEasing интерполятор появления/исчезновения спайков
 * @param rotationEasing интерполятор вращения
 * @param activationSpec спецификация анимации вкл/выкл (в т.ч. duration)
 */
fun Modifier.nimbus(
    shape: Shape = RectangleShape,
    active: Boolean = true,
    layers: List<NimbusLayer> = NimbusDefaultLayers,
    sharpness: Float = 0.5f,
    collar: Dp = 4.dp,
    effect: NimbusEffect = NimbusEffect.GLOW,
    effectIntensity: Float = 1f,
    countEasing: Easing = FastOutSlowInEasing,
    rotationEasing: Easing = LinearEasing,
    activationSpec: AnimationSpec<Float> = tween(600),
): Modifier = this then NimbusElement(
    shape, active, layers, sharpness, collar, effect, effectIntensity, countEasing, rotationEasing, activationSpec,
)

private data class NimbusElement(
    val shape: Shape,
    val active: Boolean,
    val layers: List<NimbusLayer>,
    val sharpness: Float,
    val collar: Dp,
    val effect: NimbusEffect,
    val effectIntensity: Float,
    val countEasing: Easing,
    val rotationEasing: Easing,
    val activationSpec: AnimationSpec<Float>,
) : ModifierNodeElement<NimbusNode>() {
    override fun create() = NimbusNode(
        shape, active, layers, sharpness, collar, effect, effectIntensity, countEasing, rotationEasing, activationSpec,
    )

    override fun update(node: NimbusNode) = node.update(
        shape, active, layers, sharpness, collar, effect, effectIntensity, countEasing, rotationEasing, activationSpec,
    )
}

private class NimbusNode(
    private var shape: Shape,
    private var active: Boolean,
    private var layers: List<NimbusLayer>,
    private var sharpness: Float,
    private var collar: Dp,
    private var effect: NimbusEffect,
    private var effectIntensity: Float,
    private var countEasing: Easing,
    private var rotationEasing: Easing,
    private var activationSpec: AnimationSpec<Float>,
) : Modifier.Node(), DrawModifierNode {

    private var shaders: List<AgslShader>? = null
    private var glRenderer: NimbusGlRenderer? = null
    private var glChecked = false
    private var timeSec: Float = 0f
    private val progress = Animatable(if (active) 1f else 0f)
    private var progressJob: Job? = null
    private var loopJob: Job? = null

    // Кэш createOutline: пересчёт только при смене размера/формы/направления.
    private var cachedRadius = 0f
    private var cacheW = -1f
    private var cacheH = -1f
    private var cacheDir: LayoutDirection? = null
    private var shapeDirty = true

    override fun onAttach() {
        rebuildShaders()
        ensureAnimating()
    }

    override fun onDetach() {
        glRenderer?.dispose()
        glRenderer = null
        glChecked = false
    }

    /**
     * Держит кадровый цикл, пока эффект «жив» (включён / анимируется / ещё не растаял); в простое
     * цикл сам завершается → нет лишних перерисовок. Время копится по дельтам → пауза замораживает
     * фазу, возобновление продолжает без скачка.
     */
    private fun ensureAnimating() {
        if (loopJob?.isActive == true) return
        loopJob = coroutineScope.launch {
            var last = 0L
            while (active || progress.value > 0.001f || progress.isRunning) {
                withInfiniteAnimationFrameNanos { now ->
                    if (last != 0L) timeSec += (now - last) / 1_000_000_000f
                    last = now
                }
                invalidateDraw()
            }
        }
    }

    fun update(
        newShape: Shape,
        newActive: Boolean,
        newLayers: List<NimbusLayer>,
        newSharpness: Float,
        newCollar: Dp,
        newEffect: NimbusEffect,
        newIntensity: Float,
        newCountEasing: Easing,
        newRotationEasing: Easing,
        newActivationSpec: AnimationSpec<Float>,
    ) {
        val needRebuild = newEffect != effect || newLayers.size != layers.size
        val activeChanged = newActive != active
        if (newShape != shape) shapeDirty = true
        shape = newShape
        active = newActive
        layers = newLayers
        sharpness = newSharpness
        collar = newCollar
        effect = newEffect
        effectIntensity = newIntensity
        countEasing = newCountEasing
        rotationEasing = newRotationEasing
        activationSpec = newActivationSpec
        if (needRebuild) rebuildShaders()
        if (activeChanged) {
            progressJob?.cancel()
            progressJob = coroutineScope.launch { progress.animateTo(if (newActive) 1f else 0f, activationSpec) }
        }
        ensureAnimating()
        invalidateDraw()
    }

    private fun rebuildShaders() {
        shaders = if (AgslShader.isSupported()) {
            List(layers.size) { AgslShader(nimbusShaderSource(effect)) }
        } else {
            null // Android < 33 → GL-фолбэк, иначе Canvas
        }
    }

    override fun ContentDrawScope.draw() {
        val p = progress.value
        if (p > 0.001f && size.minDimension > 0f) {
            val shaderList = shaders
            when {
                shaderList != null -> drawShader(shaderList, timeSec, p)
                drawGl(timeSec, p) -> Unit
                else -> drawCanvas(timeSec, p)
            }
        }
        drawContent()
    }

    private fun ContentDrawScope.cornerRadius(scale: Float): Float {
        if (shapeDirty || size.width != cacheW || size.height != cacheH || cacheDir != layoutDirection) {
            cachedRadius = when (val outline = shape.createOutline(size, layoutDirection, this)) {
                is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x.coerceIn(0f, scale)
                else -> 0f
            }
            cacheW = size.width
            cacheH = size.height
            cacheDir = layoutDirection
            shapeDirty = false
        }
        return cachedRadius
    }

    /**
     * Разрешает uniform'ы слоя. ОБЩЕЕ для всех бэкендов — так AGSL, SkSL и GL считают одно и то же,
     * и вид гарантированно совпадает.
     */
    private fun resolveLayer(layer: NimbusLayer, index: Int, t: Float, activation: Float, scale: Float): NimbusLayerUniforms {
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

        return NimbusLayerUniforms(
            r = layer.color.red,
            g = layer.color.green,
            b = layer.color.blue,
            alpha = layer.alpha * activation,
            maxPeakH = layer.maxPeakHeight * scale * activation,
            bias = bias,
            sizeSpeed = layer.sizeSpeed,
            countSpeed = layer.countSpeed,
            maxSpikes = maxSpikes.toFloat(),
            mode = if (layer.mode == NimbusMotion.INDEPENDENT) 1f else 0f,
            rotation = rotation,
            jitter = layer.jitter,
            wobbleAmp = layer.wobbleAmount,
            wobbleSpeed = layer.wobbleSpeed,
            widthK = layer.widthFactor,
        )
    }

    private fun marginFor(scale: Float): Float {
        val maxPeak = layers.maxOfOrNull { it.maxPeakHeight } ?: 0.5f
        return scale * (maxPeak + 1.4f)
    }

    // -------- GPU: AGSL (Android 33+) / Skia SkSL (iOS, Desktop, Web) --------

    private fun ContentDrawScope.drawShader(shaderList: List<AgslShader>, t: Float, activation: Float) {
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val scale = min(halfW, halfH)
        if (scale <= 0f) return
        val collarPx = collar.toPx().coerceAtLeast(0f)
        val radius = cornerRadius(scale)
        val expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f))
        val margin = marginFor(scale)
        val expW = size.width + margin * 2f
        val expH = size.height + margin * 2f

        translate(-margin, -margin) {
            layers.forEachIndexed { index, layer ->
                val lu = resolveLayer(layer, index, t, activation, scale)
                val shader = shaderList[index]
                shader.setFloat2("iResolution", expW, expH)
                shader.setFloat("iTime", t)
                shader.setFloat3("iColor", lu.r, lu.g, lu.b)
                shader.setFloat("iAlpha", lu.alpha)
                shader.setFloat2("iHalfSize", halfW, halfH)
                shader.setFloat("iRadius", radius)
                shader.setFloat("iScale", scale)
                shader.setFloat("iMaxPeakH", lu.maxPeakH)
                shader.setFloat("iExpo", expo)
                shader.setFloat("iBias", lu.bias)
                shader.setFloat("iSizeSpeed", lu.sizeSpeed)
                shader.setFloat("iCountSpeed", lu.countSpeed)
                shader.setFloat("iMaxSpikes", lu.maxSpikes)
                shader.setFloat("iIntensity", effectIntensity.coerceIn(0f, 1f))
                shader.setFloat("iMode", lu.mode)
                shader.setFloat("iRotation", lu.rotation)
                shader.setFloat("iJitter", lu.jitter)
                shader.setFloat("iWobbleAmp", lu.wobbleAmp)
                shader.setFloat("iWobbleSpeed", lu.wobbleSpeed)
                shader.setFloat("iWidthK", lu.widthK)
                shader.setFloat("iCollar", collarPx * activation)
                shader.draw(this, expW, expH)
            }
        }
    }

    // -------- GPU: offscreen GLSL (Android < 33) --------

    /** true — если GL нарисовал; false — падаем на Canvas-фолбэк. */
    private fun ContentDrawScope.drawGl(t: Float, activation: Float): Boolean {
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val scale = min(halfW, halfH)
        if (scale <= 0f) return false
        if (!glChecked) {
            glRenderer = createNimbusGlRenderer()
            glChecked = true
        }
        val renderer = glRenderer ?: return false

        val collarPx = collar.toPx().coerceAtLeast(0f)
        val margin = marginFor(scale)
        val expW = size.width + margin * 2f
        val expH = size.height + margin * 2f

        val frame = NimbusFrame(
            widthPx = ceil(expW).toInt(),
            heightPx = ceil(expH).toInt(),
            halfW = halfW,
            halfH = halfH,
            radius = cornerRadius(scale),
            scale = scale,
            expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f)),
            intensity = effectIntensity.coerceIn(0f, 1f),
            collarPx = collarPx * activation,
            time = t,
            effect = effect,
            layers = layers.mapIndexed { i, l -> resolveLayer(l, i, t, activation, scale) },
        )
        val image = renderer.render(frame) ?: return false
        translate(-margin, -margin) { drawImage(image) }
        return true
    }

    // -------- Canvas + math фолбэк (если GL недоступен) --------

    private fun ContentDrawScope.drawCanvas(t: Float, activation: Float) {
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val scale = min(halfW, halfH)
        if (scale <= 0f) return
        val center = Offset(halfW, halfH)
        val collarPx = collar.toPx().coerceAtLeast(0f)
        val baseR = scale + collarPx * activation
        val expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f))
        val intensity = effectIntensity.coerceIn(0f, 1f)

        layers.forEachIndexed { index, layer ->
            val maxSpikes = layer.maxSpikes.coerceIn(1, MAX_SLOTS)
            val lu = resolveLayer(layer, index, t, activation, scale)

            val pres = FloatArray(maxSpikes)
            var total = 0f
            for (i in 0 until maxSpikes) {
                val phaseA = TWO_PI * frac(i * 0.6180339f)
                val raw = (sin(layer.countSpeed * t + phaseA) + lu.bias).coerceIn(0f, 1f)
                val sw = raw * raw * raw * (raw * (raw * 6f - 15f) + 10f)
                pres[i] = sw
                total += sw
            }
            if (total < 0.0001f) return@forEachIndexed
            val spacing = TWO_PI / total
            val halfWidth = (spacing * 0.5f * layer.widthFactor).coerceAtLeast(0.0001f)

            val centers = FloatArray(maxSpikes)
            val heights = FloatArray(maxSpikes)
            var prefix = 0f
            for (i in 0 until maxSpikes) {
                val a = pres[i]
                val baseAngle = TWO_PI * (prefix + a * 0.5f) / total
                val jit = (hash11(i + 1.7f) * 2f - 1f) * layer.jitter * spacing
                val wob = sin(layer.wobbleSpeed * t * (0.5f + hash11(i.toFloat())) + hash11(i + 4.1f) * TWO_PI) *
                    layer.wobbleAmount * spacing
                centers[i] = baseAngle + (1f - lu.mode) * lu.rotation + jit + lu.mode * wob
                val phaseB = TWO_PI * frac(i * 0.7548777f)
                val sizeOsc = 0.65f + 0.35f * sin(layer.sizeSpeed * t + phaseB)
                heights[i] = lu.maxPeakH * sizeOsc * (a * a * (3f - 2f * a))
                prefix += a
            }

            val k = intensity * lu.alpha
            if (k > 0.01f) {
                val maxR = (baseR + lu.maxPeakH * 1.5f).coerceAtLeast(1f)
                val halo = Brush.radialGradient(
                    0.0f to layer.color.copy(alpha = 0.16f * k),
                    0.72f to layer.color.copy(alpha = 0.34f * k),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = maxR,
                )
                drawCircle(halo, radius = maxR, center = center)
            }

            val samples = (maxSpikes * 18).coerceIn(96, 288)
            val path = Path()
            for (s in 0 until samples) {
                val ang = TWO_PI * s / samples
                var sh = 0f
                for (i in 0 until maxSpikes) {
                    var dA = ang - centers[i]
                    dA -= TWO_PI * floor((dA + PI.toFloat()) / TWO_PI)
                    val x = dA / halfWidth
                    if (x > -1f && x < 1f) {
                        val c = cos(1.5707963f * x)
                        if (c > 0f) {
                            val hb = heights[i] * c.pow(expo)
                            if (hb > sh) sh = hb
                        }
                    }
                }
                val r = baseR + sh
                val px = center.x + r * cos(ang)
                val py = center.y + r * sin(ang)
                if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, color = layer.color, alpha = lu.alpha.coerceIn(0f, 1f))
        }
    }
}

private fun triangleWave(phase: Float): Float {
    val f = phase - floor(phase)
    return 1f - abs(1f - 2f * f)
}

private fun frac(x: Float): Float = x - floor(x)

private fun hash11(p0: Float): Float {
    var p = frac(p0 * 0.1031f)
    p *= p + 33.33f
    p *= p + p
    return frac(p)
}
