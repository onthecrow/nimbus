package com.onthecrow.cmp_animation_playground.playground.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.onthecrow.cmp_animation_playground.playground.OrbBackground
import com.onthecrow.cmp_animation_playground.playground.OrbPalette
import com.onthecrow.cmp_animation_playground.playground.OrbShape
import com.onthecrow.cmp_animation_playground.playground.rememberOrbTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()

/**
 * Compose Canvas + math. Entirely in commonMain, works on all platforms.
 *
 * Glow: we draw the orb twice — a blurred layer (halo) underneath the sharp one. `Modifier.blur`
 * always works on iOS, and on Android only from API 31+; on 26–30 it is a no-op, so the bottom
 * layer additionally provides a soft "backing" via semi-transparent strokes.
 */
@Composable
fun CanvasOrb(shape: OrbShape, modifier: Modifier = Modifier) {
    val time by rememberOrbTime()
    Box(modifier) {
        Canvas(
            Modifier.fillMaxSize().blur(20.dp, BlurredEdgeTreatment.Unbounded)
        ) {
            drawScene(shape, time, glow = true)
        }
        Canvas(Modifier.fillMaxSize()) {
            drawScene(shape, time, glow = false)
        }
    }
}

/** A single term of the sine sum: (amplitude as a fraction of the radius, frequency, phase speed). */
private class Harmonic(val amp: Float, val freq: Float, val speed: Float)

private fun DrawScope.wobblePath(
    baseRadius: Float,
    t: Float,
    harmonics: List<Harmonic>,
    steps: Int = 140,
): Path {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val path = Path()
    for (i in 0..steps) {
        val a = i.toFloat() / steps * TWO_PI
        var r = baseRadius
        for (h in harmonics) r += baseRadius * h.amp * sin(h.freq * a + t * h.speed)
        val x = cx + cos(a) * r
        val y = cy + sin(a) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun DrawScope.sweep(): Brush =
    Brush.sweepGradient(
        colors = OrbPalette + OrbPalette.first(),
        center = Offset(size.width / 2f, size.height / 2f),
    )

private fun DrawScope.drawScene(shape: OrbShape, t: Float, glow: Boolean) {
    if (!glow) drawRect(OrbBackground)
    val min = size.minDimension
    when (shape) {
        OrbShape.RING -> {
            val path = wobblePath(
                min * 0.30f, t,
                listOf(Harmonic(0.06f, 3f, 1f), Harmonic(0.04f, 5f, -1.3f), Harmonic(0.05f, 2f, 0.7f)),
            )
            val w = if (glow) min * 0.10f else min * 0.05f
            drawPath(path, sweep(), style = Stroke(width = w))
        }

        OrbShape.BLOB -> {
            val path = wobblePath(
                min * 0.28f, t,
                listOf(Harmonic(0.07f, 3f, 1f), Harmonic(0.05f, 5f, -1.1f), Harmonic(0.04f, 2f, -0.6f)),
            )
            drawPath(path, sweep())
            if (!glow) drawPath(path, sweep(), style = Stroke(width = min * 0.03f), alpha = 0.9f)
        }

        OrbShape.RINGS -> {
            for (i in 0 until 4) {
                val fi = i.toFloat()
                val path = wobblePath(
                    min * (0.12f + 0.07f * fi), t,
                    listOf(Harmonic(0.03f, 3f + fi, 1f + 0.2f * fi), Harmonic(0.02f, 2f, -1f)),
                )
                val w = if (glow) min * 0.05f else min * 0.02f
                drawPath(path, sweep(), style = Stroke(width = w), alpha = 0.9f)
            }
        }

        OrbShape.DISC -> {
            // Approximating "liquid" noise with a sum of sines at higher frequencies (CPU-friendly).
            val path = wobblePath(
                min * 0.32f, t,
                listOf(
                    Harmonic(0.05f, 2f, 0.8f), Harmonic(0.04f, 4f, -1.0f),
                    Harmonic(0.03f, 7f, 1.3f), Harmonic(0.02f, 11f, -0.7f),
                ),
            )
            val fill = Brush.radialGradient(
                colors = OrbPalette,
                center = Offset(size.width / 2f, size.height / 2f),
                radius = min * 0.4f,
            )
            drawPath(path, fill)
            if (!glow) drawPath(path, sweep(), style = Stroke(width = min * 0.03f), alpha = 0.8f)
        }
    }
}
