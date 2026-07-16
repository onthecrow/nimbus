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
import com.onthecrow.cmp_animation_playground.shadercore.AgslShader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val TWO_PI_FAST = 6.2831855f
private const val MAX_SLOTS_FAST = 20

/**
 * An OPTIMIZED variant of [spikySeparatedEffect] — visually 1:1, but cheaper:
 *
 * 1. The frame loop PAUSES while idle: as long as `!active` and progress ≈ 0, the node is not
 *    redrawn (the regular [spikySeparatedEffect] fires invalidate 60 times/sec even when off). Time
 *    is accumulated from deltas, so on re-activation the animation continues without a jump.
 * 2. Fast shader [spikeSeparatedFastShaderSource]: an early break at i≥maxSpikes, and presence
 *    computed once (see the comments there) — same result, less trigonometry.
 * 3. `createOutline` is cached (recomputed only when size/shape/layoutDirection changes).
 * 4. FALLBACK for Android < 33 (no AGSL): the spikes are drawn on Canvas + math (radial geometry +
 *    a cheap glow via a radial gradient). Similar to the SkSL version, but deliberately simpler so
 *    as not to load the CPU; the fallback is radial (best for a circle), approximate for shapes.
 *
 * The rest of the API is identical to [spikySeparatedEffect].
 */
fun Modifier.spikySeparatedFastEffect(
    shape: Shape = RectangleShape,
    active: Boolean = true,
    layers: List<SpikeSeparatedLayer> = DefaultSeparatedLayers,
    sharpness: Float = 0.5f,
    collar: Dp = 4.dp,
    effect: SpikeEffect = SpikeEffect.GLOW,
    effectIntensity: Float = 1f,
    countEasing: Easing = FastOutSlowInEasing,
    rotationEasing: Easing = LinearEasing,
    activationSpec: AnimationSpec<Float> = tween(600),
): Modifier = this then SpikeSeparatedFastElement(
    shape, active, layers, sharpness, collar, effect, effectIntensity, countEasing, rotationEasing, activationSpec,
)

private data class SpikeSeparatedFastElement(
    val shape: Shape,
    val active: Boolean,
    val layers: List<SpikeSeparatedLayer>,
    val sharpness: Float,
    val collar: Dp,
    val effect: SpikeEffect,
    val effectIntensity: Float,
    val countEasing: Easing,
    val rotationEasing: Easing,
    val activationSpec: AnimationSpec<Float>,
) : ModifierNodeElement<SpikeSeparatedFastNode>() {
    override fun create() = SpikeSeparatedFastNode(
        shape, active, layers, sharpness, collar, effect, effectIntensity, countEasing, rotationEasing, activationSpec,
    )

    override fun update(node: SpikeSeparatedFastNode) = node.update(
        shape, active, layers, sharpness, collar, effect, effectIntensity, countEasing, rotationEasing, activationSpec,
    )
}

private class SpikeSeparatedFastNode(
    private var shape: Shape,
    private var active: Boolean,
    private var layers: List<SpikeSeparatedLayer>,
    private var sharpness: Float,
    private var collar: Dp,
    private var effect: SpikeEffect,
    private var effectIntensity: Float,
    private var countEasing: Easing,
    private var rotationEasing: Easing,
    private var activationSpec: AnimationSpec<Float>,
) : Modifier.Node(), DrawModifierNode {

    private var shaders: List<AgslShader>? = null
    private var timeSec: Float = 0f
    private val progress = Animatable(if (active) 1f else 0f)
    private var progressJob: Job? = null
    private var loopJob: Job? = null

    // createOutline cache (opt. #3): recomputed only when size/shape/direction changes.
    private var cachedRadius = 0f
    private var cacheW = -1f
    private var cacheH = -1f
    private var cacheDir: LayoutDirection? = null
    private var shapeDirty = true

    override fun onAttach() {
        rebuildShaders()
        ensureAnimating()
    }

    /**
     * Starts the frame loop if it isn't running, and keeps it going while the effect is "alive"
     * (on / animating / not yet melted away). While idle the loop finishes on its own → no extra
     * redraws. Time accumulates from deltas into [timeSec] (a node field), so on pause the
     * animation "freezes" and on resume continues from the same spot — with no phase jump.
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
        newLayers: List<SpikeSeparatedLayer>,
        newSharpness: Float,
        newCollar: Dp,
        newEffect: SpikeEffect,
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
        ensureAnimating() // restarts the loop if it was switched on after being idle
        invalidateDraw()
    }

    private fun rebuildShaders() {
        shaders = if (effect != SpikeEffect.CANVAS && AgslShader.isSupported()) {
            List(layers.size) { AgslShader(spikeSeparatedFastShaderSource(effect)) }
        } else {
            null // Android < 33 or CANVAS → fall back to Canvas + math
        }
    }

    override fun ContentDrawScope.draw() {
        val p = progress.value
        if (p > 0.001f && size.minDimension > 0f) {
            val shaderList = shaders
            if (shaderList != null) drawSpikesShader(shaderList, timeSec, p)
            else drawSpikesCanvas(timeSec, p)
        }
        drawContent()
    }

    /** Corner radius with caching (opt. #3). */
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

    // -------- GPU path (fast shader), visually 1:1 with spikySeparatedEffect --------

    private fun ContentDrawScope.drawSpikesShader(shaderList: List<AgslShader>, t: Float, activation: Float) {
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        val scale = min(halfW, halfH)
        if (scale <= 0f) return
        val collarPx = collar.toPx().coerceAtLeast(0f)
        val radius = cornerRadius(scale)

        val expo = lerp(0.7f, 6f, sharpness.coerceIn(0f, 1f))
        val maxPeak = layers.maxOfOrNull { it.maxPeakHeight } ?: 0.5f
        val margin = scale * (maxPeak + 1.4f)
        val expW = size.width + margin * 2f
        val expH = size.height + margin * 2f

        translate(-margin, -margin) {
            layers.forEachIndexed { index, layer ->
                val maxSpikes = layer.maxSpikes.coerceIn(1, MAX_SLOTS_FAST)

                val revAbs = abs(t * layer.rotationSpeed) / TWO_PI_FAST
                val easedRev = floor(revAbs) + rotationEasing.transform(revAbs - floor(revAbs))
                val dir = if (layer.rotationSpeed >= 0f) 1f else -1f
                var rotation = dir * TWO_PI_FAST * easedRev + index * 0.6f
                rotation -= TWO_PI_FAST * floor(rotation / TWO_PI_FAST)

                val fMin = layer.minSpikes.coerceIn(0, maxSpikes).toFloat() / maxSpikes
                val biasLow = -cos(PI.toFloat() * fMin)
                val tri = triangleWaveFast(t * layer.countSpeed + index * 0.33f)
                val bias = lerp(biasLow, 1f, countEasing.transform(tri))

                val shader = shaderList[index]
                shader.setFloat2("iResolution", expW, expH)
                shader.setFloat("iTime", t)
                shader.setFloat3("iColor", layer.color.red, layer.color.green, layer.color.blue)
                shader.setFloat("iAlpha", layer.alpha * activation)
                shader.setFloat2("iHalfSize", halfW, halfH)
                shader.setFloat("iRadius", radius)
                shader.setFloat("iScale", scale)
                shader.setFloat("iMaxPeakH", layer.maxPeakHeight * scale * activation)
                shader.setFloat("iExpo", expo)
                shader.setFloat("iBias", bias)
                shader.setFloat("iSizeSpeed", layer.sizeSpeed)
                shader.setFloat("iCountSpeed", layer.countSpeed)
                shader.setFloat("iMaxSpikes", maxSpikes.toFloat())
                shader.setFloat("iIntensity", effectIntensity.coerceIn(0f, 1f))
                shader.setFloat("iMode", if (layer.mode == SpikeMotionMode.INDEPENDENT) 1f else 0f)
                shader.setFloat("iRotation", rotation)
                shader.setFloat("iJitter", layer.jitter)
                shader.setFloat("iWobbleAmp", layer.wobbleAmount)
                shader.setFloat("iWobbleSpeed", layer.wobbleSpeed)
                shader.setFloat("iWidthK", layer.widthFactor)
                shader.setFloat("iCollar", collarPx * activation)
                shader.draw(this, expW, expH)
            }
        }
    }

    // -------- Canvas + math fallback (Android < 33): cheap, no per-pixel blur --------

    private fun ContentDrawScope.drawSpikesCanvas(t: Float, activation: Float) {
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
            val maxSpikes = layer.maxSpikes.coerceIn(1, MAX_SLOTS_FAST)

            val revAbs = abs(t * layer.rotationSpeed) / TWO_PI_FAST
            val easedRev = floor(revAbs) + rotationEasing.transform(revAbs - floor(revAbs))
            val dir = if (layer.rotationSpeed >= 0f) 1f else -1f
            var rotation = dir * TWO_PI_FAST * easedRev + index * 0.6f
            rotation -= TWO_PI_FAST * floor(rotation / TWO_PI_FAST)

            val fMin = layer.minSpikes.coerceIn(0, maxSpikes).toFloat() / maxSpikes
            val biasLow = -cos(PI.toFloat() * fMin)
            val tri = triangleWaveFast(t * layer.countSpeed + index * 0.33f)
            val bias = lerp(biasLow, 1f, countEasing.transform(tri))
            val mode = if (layer.mode == SpikeMotionMode.INDEPENDENT) 1f else 0f

            // presence per slot
            val pres = FloatArray(maxSpikes)
            var total = 0f
            for (i in 0 until maxSpikes) {
                val phaseA = TWO_PI_FAST * fracF(i * 0.6180339f)
                val raw = (sin(layer.countSpeed * t + phaseA) + bias).coerceIn(0f, 1f)
                val sw = raw * raw * raw * (raw * (raw * 6f - 15f) + 10f)
                pres[i] = sw
                total += sw
            }
            if (total < 0.0001f) return@forEachIndexed
            val spacing = TWO_PI_FAST / total
            val halfWidth = (spacing * 0.5f * layer.widthFactor).coerceAtLeast(0.0001f)
            val maxPeakPx = layer.maxPeakHeight * scale * activation

            // spike centers and heights (the same math as in the shader)
            val centers = FloatArray(maxSpikes)
            val heights = FloatArray(maxSpikes)
            var prefix = 0f
            for (i in 0 until maxSpikes) {
                val a = pres[i]
                val baseAngle = TWO_PI_FAST * (prefix + a * 0.5f) / total
                val jit = (hash11F(i + 1.7f) * 2f - 1f) * layer.jitter * spacing
                val wob = sin(layer.wobbleSpeed * t * (0.5f + hash11F(i.toFloat())) + hash11F(i + 4.1f) * TWO_PI_FAST) *
                    layer.wobbleAmount * spacing
                centers[i] = baseAngle + (1f - mode) * rotation + jit + mode * wob
                val phaseB = TWO_PI_FAST * fracF(i * 0.7548777f)
                val sizeOsc = 0.65f + 0.35f * sin(layer.sizeSpeed * t + phaseB)
                heights[i] = maxPeakPx * sizeOsc * (a * a * (3f - 2f * a)) // smoothstep(a)
                prefix += a
            }

            // Cheap glow: a soft radial gradient (no per-pixel blur).
            val k = intensity * layer.alpha * activation
            if (k > 0.01f && effect != SpikeEffect.CANVAS) {
                val maxR = (baseR + maxPeakPx * 1.5f).coerceAtLeast(1f)
                val halo = Brush.radialGradient(
                    0.0f to layer.color.copy(alpha = 0.16f * k),
                    0.72f to layer.color.copy(alpha = 0.34f * k),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = maxR,
                )
                drawCircle(halo, radius = maxR, center = center)
            }

            // Fill of the spike geometry (boundary = baseR + max over the bumps).
            val samples = (maxSpikes * 18).coerceIn(96, 288)
            val path = Path()
            for (s in 0 until samples) {
                val ang = TWO_PI_FAST * s / samples
                var sh = 0f
                for (i in 0 until maxSpikes) {
                    var dA = ang - centers[i]
                    dA -= TWO_PI_FAST * floor((dA + PI.toFloat()) / TWO_PI_FAST)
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
            drawPath(path, color = layer.color, alpha = (layer.alpha * activation).coerceIn(0f, 1f))
        }
    }
}

private fun triangleWaveFast(phase: Float): Float {
    val f = phase - floor(phase)
    return 1f - abs(1f - 2f * f)
}

private fun fracF(x: Float): Float = x - floor(x)

/** CPU equivalent of hash11 from the shader (for the jitter/wobble fallback). */
private fun hash11F(p0: Float): Float {
    var p = fracF(p0 * 0.1031f)
    p *= p + 33.33f
    p *= p + p
    return fracF(p)
}
