package com.onthecrow.cmp_animation_playground.playground.nativeview

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import android.view.View
import com.onthecrow.cmp_animation_playground.playground.OrbShape
import kotlin.math.cos
import kotlin.math.sin

/**
 * A custom [View] that draws the orb with a plain `android.graphics.Canvas` (the same sine-sum
 * math as in the Canvas renderer), while the glow is provided by `RenderEffect.createBlurEffect`
 * at the level of the whole View (API 31+). For API 26–30 there is a `BlurMaskFilter` fallback.
 *
 * The animation is self-sustaining via `postInvalidateOnAnimation()` and stops when the View is
 * detached from the window.
 */
class OrbRenderEffectView(context: Context) : View(context) {

    private var shape: OrbShape = OrbShape.RING
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val palette = intArrayOf(
        0xFF4FC3F7.toInt(), 0xFF7C4DFF.toInt(), 0xFFE040FB.toInt(),
        0xFF18FFFF.toInt(), 0xFF4FC3F7.toInt(),
    )
    private val startNanos = System.nanoTime()

    fun setShape(newShape: OrbShape) {
        shape = newShape
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // BlurMaskFilter works more correctly on a software layer.
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && w > 0 && h > 0) {
            val radius = minOf(w, h) * 0.045f
            setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL))
        }
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRenderEffect(null)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val t = (System.nanoTime() - startNanos) / 1_000_000_000f
        val cx = width / 2f
        val cy = height / 2f
        val min = minOf(width, height).toFloat()

        canvas.drawColor(0xFF0B0B14.toInt())

        paint.shader = SweepGradient(cx, cy, palette, null)
        paint.maskFilter = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            BlurMaskFilter(min * 0.06f, BlurMaskFilter.Blur.NORMAL)
        } else {
            null
        }

        when (shape) {
            OrbShape.RING -> {
                buildWobble(cx, cy, min * 0.30f, t, floatArrayOf(0.06f, 3f, 1f, 0.04f, 5f, -1.3f, 0.05f, 2f, 0.7f))
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = min * 0.06f
                canvas.drawPath(path, paint)
            }

            OrbShape.BLOB -> {
                buildWobble(cx, cy, min * 0.28f, t, floatArrayOf(0.07f, 3f, 1f, 0.05f, 5f, -1.1f, 0.04f, 2f, -0.6f))
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }

            OrbShape.RINGS -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = min * 0.028f
                for (i in 0 until 4) {
                    val fi = i.toFloat()
                    buildWobble(cx, cy, min * (0.12f + 0.07f * fi), t, floatArrayOf(0.03f, 3f + fi, 1f + 0.2f * fi, 0.02f, 2f, -1f))
                    canvas.drawPath(path, paint)
                }
            }

            OrbShape.DISC -> {
                buildWobble(cx, cy, min * 0.32f, t, floatArrayOf(0.05f, 2f, 0.8f, 0.04f, 4f, -1f, 0.03f, 7f, 1.3f, 0.02f, 11f, -0.7f))
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }
        }
        postInvalidateOnAnimation()
    }

    /** [harmonics] — triples of (amplitude·fraction of radius, frequency, phase speed). */
    private fun buildWobble(cx: Float, cy: Float, baseR: Float, t: Float, harmonics: FloatArray) {
        path.reset()
        val steps = 140
        val twoPi = (2.0 * Math.PI).toFloat()
        for (i in 0..steps) {
            val a = i.toFloat() / steps * twoPi
            var r = baseR
            var k = 0
            while (k < harmonics.size) {
                r += baseR * harmonics[k] * sin(harmonics[k + 1] * a + t * harmonics[k + 2])
                k += 3
            }
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
}
