package com.onthecrow.nimbus.util

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import com.onthecrow.nimbus.gl.NimbusFrame
import com.onthecrow.nimbus.gl.NimbusGlRenderer
import com.onthecrow.nimbus.internal.MAX_SLOTS
import com.onthecrow.nimbus.internal.NimbusDrawSpec
import com.onthecrow.nimbus.internal.NimbusParams
import com.onthecrow.nimbus.internal.TWO_PI
import com.onthecrow.nimbus.internal.frac
import com.onthecrow.nimbus.internal.hash11
import com.onthecrow.nimbus.internal.LayerPhases
import com.onthecrow.nimbus.internal.resolveLayer
import com.onthecrow.nimbus.shader.AgslShader
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Remembers the last corner radius so `createOutline` — which allocates — only runs when one of its
 * inputs actually changes. Owned by the node and passed into [cornerRadius].
 */
internal class CornerRadiusCache {
    var radius = 0f
    var width = -1f
    var height = -1f
    var direction: LayoutDirection? = null
    var dirty = true
}

/** Corner radius of [shape] in pixels, recomputed only when size, shape or direction change. */
internal fun ContentDrawScope.cornerRadius(shape: Shape, scale: Float, cache: CornerRadiusCache): Float {
    if (cache.dirty || size.width != cache.width || size.height != cache.height ||
        cache.direction != layoutDirection
    ) {
        cache.radius = when (val outline = shape.createOutline(size, layoutDirection, this)) {
            is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x.coerceIn(0f, scale)
            else -> 0f // Rectangle, or Generic where we fall back to its bounding box
        }
        cache.width = size.width
        cache.height = size.height
        cache.direction = layoutDirection
        cache.dirty = false
    }
    return cache.radius
}

/**
 * Gathers everything the backends need for this frame, or returns null if the node is too small to
 * draw anything.
 *
 * @param t seconds of animation played so far: the effect-wide pulse and shimmer.
 * @param phases each layer's motions, index-aligned with the layers.
 * @param activation show/hide progress, 0..1.
 */
internal fun ContentDrawScope.buildSpec(
    params: NimbusParams,
    cache: CornerRadiusCache,
    t: Float,
    phases: List<LayerPhases>,
    activation: Float,
): NimbusDrawSpec? {
    val halfW = size.width / 2f
    val halfH = size.height / 2f
    // Reference size: radius of the largest circle fitting the node. All fractions scale off it.
    val scale = min(halfW, halfH)
    if (scale <= 0f) return null

    // How far outside the node we must be able to draw: the tallest spike, plus the collar it grows
    // out of, plus the reach of the glow behind it. The shader cuts the glow to zero at 3k, where
    // k = 0.33 * scale, so 0.99 * scale covers it exactly; 1.05 leaves a little slack. Keeping this
    // in step with the shader matters — too small clips the effect, too large costs fill rate over
    // an area that renders to nothing.
    val maxPeak = params.layers.maxOfOrNull { it.maxPeakHeight } ?: 0.5f
    return NimbusDrawSpec(
        layers = params.layers,
        uniforms = params.layers.mapIndexed { i, layer ->
            resolveLayer(layer, i, phases[i], activation, scale, params.countEasing, params.rotationEasing)
        },
        effect = params.effect,
        expo = lerp(0.7f, 6f, params.sharpness.coerceIn(0f, 1f)),
        intensity = params.effectIntensity.coerceIn(0f, 1f),
        // Never negative: there is either no collar or a real one. It also grows with activation, so
        // the band emerges from the shape's edge instead of popping in at full width.
        collarPx = params.collar.toPx().coerceAtLeast(0f) * activation,
        radius = cornerRadius(params.shape, scale, cache),
        scale = scale,
        halfW = halfW,
        halfH = halfH,
        margin = scale * (maxPeak + 1.05f) + params.collar.toPx().coerceAtLeast(0f),
        time = t,
    )
}

/**
 * Draws the nimbus with a runtime shader: AGSL on Android 33+, Skia SkSL on iOS/Desktop/Web.
 * This is the reference rendering — the other two backends exist to imitate it.
 *
 * Each layer gets its own shader instance and its own full-area draw, letting Compose composite
 * them with normal source-over blending. The draw area is the node grown by `margin` on every side,
 * and [translate] moves the origin out to its top-left corner; a draw modifier is not clipped to
 * its bounds, which is what lets the spikes extend past the composable.
 *
 * The shader works in that expanded space: `iResolution` is the expanded size, and the shape stays
 * centred in it, so `iHalfSize` still describes the node itself.
 */
internal fun ContentDrawScope.drawNimbusShader(shaders: List<AgslShader>, spec: NimbusDrawSpec) {
    val expW = size.width + spec.margin * 2f
    val expH = size.height + spec.margin * 2f

    translate(-spec.margin, -spec.margin) {
        spec.uniforms.forEachIndexed { index, u ->
            val shader = shaders[index]
            // Skia requires every declared uniform to be set, or it fails when making the shader.
            shader.setFloat2("iResolution", expW, expH)
            shader.setFloat("iTime", spec.time)
            shader.setFloat3("iColor", u.r, u.g, u.b)
            shader.setFloat("iAlpha", u.alpha)
            shader.setFloat2("iHalfSize", spec.halfW, spec.halfH)
            shader.setFloat("iRadius", spec.radius)
            shader.setFloat("iScale", spec.scale)
            shader.setFloat("iMaxPeakH", u.maxPeakH)
            shader.setFloat("iExpo", spec.expo)
            shader.setFloat("iBias", u.bias)
            shader.setFloat("iSizePhase", u.sizePhase)
            shader.setFloat("iSpawnPhase", u.spawnPhase)
            shader.setFloat("iMaxSpikes", u.maxSpikes)
            shader.setFloat("iIntensity", spec.intensity)
            shader.setFloat("iMotionMode", u.motionMode)
            shader.setFloat("iRotation", u.rotation)
            shader.setFloat("iJitter", u.jitter)
            shader.setFloat("iWobbleAmp", u.wobbleAmp)
            shader.setFloat("iWobblePhase", u.wobblePhase)
            shader.setFloat("iWidthK", u.widthK)
            shader.setFloat("iCollar", spec.collarPx)
            shader.draw(this, expW, expH)
        }
    }
}

/**
 * Draws the nimbus through the off-screen GL backend, used on Android below API 33 where no runtime
 * shader exists. The renderer runs the very same shader body as GLSL, hands back an image, and we
 * blit it here — in this same draw pass, at the same offset the shader backend uses. That is why the
 * public API and the out-of-bounds rendering stay identical across backends.
 *
 * @return false if the renderer could not produce a frame, in which case the caller should fall back
 *   to [drawNimbusCanvas].
 */
internal fun ContentDrawScope.drawNimbusGl(renderer: NimbusGlRenderer, spec: NimbusDrawSpec): Boolean {
    val expW = size.width + spec.margin * 2f
    val expH = size.height + spec.margin * 2f
    val frame = NimbusFrame(
        // Round up: a fractional buffer size is not a thing, and being half a pixel generous is
        // harmless while being short would clip the outermost spike.
        widthPx = ceil(expW).toInt(),
        heightPx = ceil(expH).toInt(),
        halfW = spec.halfW,
        halfH = spec.halfH,
        radius = spec.radius,
        scale = spec.scale,
        expo = spec.expo,
        intensity = spec.intensity,
        collarPx = spec.collarPx,
        time = spec.time,
        effect = spec.effect,
        layers = spec.uniforms,
    )
    val image = renderer.render(frame) ?: return false
    translate(-spec.margin, -spec.margin) { drawImage(image) }
    return true
}

/**
 * Last-resort backend: rebuilds the spike ring with plain Compose drawing when no GPU path is
 * available.
 *
 * It reproduces the shader's GEOMETRY faithfully — same presence maths, same spacing, same bump
 * profile, same collar — by sampling the ring's outline and filling the resulting path. What it
 * cannot reproduce cheaply is the per-pixel shading: instead of a real glow it lays a soft radial
 * gradient behind the spikes, and the fill has hard edges rather than the shader's smooth coverage.
 * That trade is deliberate — this path runs entirely on the CPU, so it stays a handful of draw calls
 * per layer instead of a per-pixel simulation.
 *
 * The ring is sampled radially, so it is exact for circles and an approximation for other shapes.
 */
internal fun ContentDrawScope.drawNimbusCanvas(spec: NimbusDrawSpec) {
    val center = Offset(spec.halfW, spec.halfH)
    val baseR = spec.scale + spec.collarPx

    spec.layers.forEachIndexed { index, layer ->
        val u = spec.uniforms[index]
        val maxSpikes = layer.maxSpikesCount.coerceIn(1, MAX_SLOTS)

        // Pass 1: presence of every slot, mirroring the shader's first loop.
        val presence = FloatArray(maxSpikes)
        var total = 0f
        for (i in 0 until maxSpikes) {
            val phaseA = TWO_PI * frac(i * 0.6180339f)
            val raw = (sin(u.spawnPhase + phaseA) + u.bias).coerceIn(0f, 1f)
            presence[i] = raw * raw * raw * (raw * (raw * 6f - 15f) + 10f) // smootherstep
            total += presence[i]
        }
        if (total < 0.0001f) return@forEachIndexed

        // Spikes divide the circle in proportion to their presence, so fading one never leaves a gap.
        val spacing = TWO_PI / total
        val halfWidth = (spacing * 0.5f * layer.widthFactor).coerceAtLeast(0.0001f)

        // Pass 2: where each spike sits and how tall it currently is.
        val centers = FloatArray(maxSpikes)
        val heights = FloatArray(maxSpikes)
        var prefix = 0f
        for (i in 0 until maxSpikes) {
            val a = presence[i]
            val baseAngle = TWO_PI * (prefix + a * 0.5f) / total
            val jit = (hash11(i + 1.7f) * 2f - 1f) * layer.jitter * spacing
            val wob = sin(u.wobblePhase * (0.5f + hash11(i.toFloat())) + hash11(i + 4.1f) * TWO_PI) *
                u.wobbleAmp * spacing
            centers[i] = baseAngle + (1f - u.motionMode) * u.rotation + jit + u.motionMode * wob
            val phaseB = TWO_PI * frac(i * 0.7548777f)
            val sizeOsc = 0.65f + 0.35f * sin(u.sizePhase + phaseB)
            heights[i] = u.maxPeakH * sizeOsc * (a * a * (3f - 2f * a)) // smoothstep(presence)
            prefix += a
        }

        // Cheap stand-in for the glow: one soft radial gradient, brightest around the spike band.
        val k = spec.intensity * u.alpha
        if (k > 0.01f) {
            val maxR = (baseR + u.maxPeakH * 1.5f).coerceAtLeast(1f)
            val halo = Brush.radialGradient(
                0.0f to layer.color.copy(alpha = 0.16f * k),
                0.72f to layer.color.copy(alpha = 0.34f * k),
                1.0f to Color.Transparent,
                center = center,
                radius = maxR,
            )
            drawCircle(halo, radius = maxR, center = center)
        }

        // Outline: at every sampled angle the radius is the collar plus the tallest bump there —
        // the same "max over bumps" rule the shader uses.
        val samples = (maxSpikes * 18).coerceIn(96, 288)
        val path = Path()
        for (s in 0 until samples) {
            val ang = TWO_PI * s / samples
            var tallest = 0f
            for (i in 0 until maxSpikes) {
                var dA = ang - centers[i]
                dA -= TWO_PI * floor((dA + PI.toFloat()) / TWO_PI) // wrap into [-PI, PI]
                val x = dA / halfWidth
                if (x > -1f && x < 1f) {
                    val c = cos(1.5707963f * x)
                    if (c > 0f) {
                        val h = heights[i] * c.pow(spec.expo)
                        if (h > tallest) tallest = h
                    }
                }
            }
            val r = baseR + tallest
            val px = center.x + r * cos(ang)
            val py = center.y + r * sin(ang)
            if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        drawPath(path, color = layer.color, alpha = u.alpha.coerceIn(0f, 1f))
    }
}
