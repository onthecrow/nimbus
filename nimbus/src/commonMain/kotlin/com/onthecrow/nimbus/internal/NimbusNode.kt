package com.onthecrow.nimbus.internal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import com.onthecrow.nimbus.gl.NimbusGlRenderer
import com.onthecrow.nimbus.gl.createNimbusGlRenderer
import com.onthecrow.nimbus.shader.AgslShader
import com.onthecrow.nimbus.shader.nimbusShaderSource
import com.onthecrow.nimbus.util.CornerRadiusCache
import com.onthecrow.nimbus.util.buildSpec
import com.onthecrow.nimbus.util.drawNimbusCanvas
import com.onthecrow.nimbus.util.drawNimbusGl
import com.onthecrow.nimbus.util.drawNimbusShader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The node behind `Modifier.nimbus`. It owns the animation state and decides which backend draws
 * the effect; the drawing itself lives in `util/ContentDrawScopeExt.kt`.
 *
 * Responsibilities:
 *  - drive the clock and invalidate the node while the effect is alive (see [ensureAnimating]);
 *  - animate the show/hide [progress] when `active` flips;
 *  - pick a backend: runtime shader -> GL -> Canvas.
 */
internal class NimbusNode(
    private var params: NimbusParams,
    private var active: Boolean,
    private var activationSpec: AnimationSpec<Float>,
) : Modifier.Node(), DrawModifierNode {

    /** One shader instance per layer: a single instance would clobber its own uniforms per frame. */
    private var shaders: List<AgslShader>? = null

    /** GL backend, created lazily and only if this platform has one. */
    private var glRenderer: NimbusGlRenderer? = null
    private var glChecked = false

    /** Seconds of animation played so far. Advances by frame deltas, so pausing freezes it. */
    private var timeSec: Float = 0f

    /** Show/hide progress, 0 = fully hidden, 1 = fully shown. */
    private val progress = Animatable(if (active) 1f else 0f)
    private var progressJob: Job? = null
    private var loopJob: Job? = null

    private val radiusCache = CornerRadiusCache()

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
     * Starts the frame loop unless it is already running, and keeps it alive only while the effect
     * is actually on screen — shown, animating in, or still fading out. Once none of that holds the
     * loop ends by itself, so a hidden nimbus costs nothing instead of invalidating 60 times a
     * second.
     *
     * [timeSec] accumulates frame DELTAS rather than reading a wall clock. That way a pause simply
     * freezes the animation where it was, and resuming carries on from there: no jump forward to
     * "catch up", and no reset back to the start.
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

    fun update(newParams: NimbusParams, newActive: Boolean, newActivationSpec: AnimationSpec<Float>) {
        // The shader source depends on the effect, and there is one shader per layer.
        val needRebuild = newParams.effect != params.effect || newParams.layers.size != params.layers.size
        val activeChanged = newActive != active
        if (newParams.shape != params.shape) radiusCache.dirty = true
        params = newParams
        active = newActive
        activationSpec = newActivationSpec
        if (needRebuild) rebuildShaders()
        if (activeChanged) {
            progressJob?.cancel()
            progressJob = coroutineScope.launch { progress.animateTo(if (newActive) 1f else 0f, activationSpec) }
        }
        ensureAnimating() // restarts the loop if the effect was switched back on
        invalidateDraw()
    }

    private fun rebuildShaders() {
        shaders = if (AgslShader.isSupported()) {
            List(params.layers.size) { AgslShader(nimbusShaderSource(params.effect)) }
        } else {
            null // Android below 33: fall through to GL, then Canvas
        }
    }

    override fun ContentDrawScope.draw() {
        val activation = progress.value
        if (activation > 0.001f && size.minDimension > 0f) {
            val spec = buildSpec(params, radiusCache, timeSec, activation)
            if (spec != null) {
                val shaderList = shaders
                val renderer = glRendererOrNull()
                when {
                    shaderList != null -> drawNimbusShader(shaderList, spec)
                    renderer != null && drawNimbusGl(renderer, spec) -> Unit
                    else -> drawNimbusCanvas(spec)
                }
            }
        }
        drawContent()
    }

    private fun glRendererOrNull(): NimbusGlRenderer? {
        if (!glChecked) {
            glRenderer = createNimbusGlRenderer()
            glChecked = true
        }
        return glRenderer
    }
}
