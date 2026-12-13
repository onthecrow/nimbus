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

    /**
     * One shader instance per layer: a single instance would clobber its own uniforms per frame. Made the
     * first time the effect is drawn ([shadersOrNull]), not on attach.
     */
    private var shaders: List<AgslShader>? = null

    /** GL backend, created lazily and only if this platform has one. */
    private var glRenderer: NimbusGlRenderer? = null
    private var glChecked = false

    /** Seconds of animation played so far. Advances by frame deltas, so pausing freezes it. */
    private var timeSec: Float = 0f

    /** Each layer's motions, advanced by its speeds frame by frame: see [LayerPhases]. */
    private var phases: List<LayerPhases> = List(params.layers.size) { LayerPhases() }

    /**
     * Show/hide progress, 0 = fully hidden, 1 = fully shown.
     *
     * A `var`, not a `val`, so [onReset] can snap it to a resting value by swapping in a fresh
     * [Animatable]: `snapTo` is suspending and [onReset] is not a coroutine, so recreating the
     * instance is the only way to jump without animating from there.
     */
    private var progress = Animatable(if (active) 1f else 0f)
    private var progressJob: Job? = null

    /**
     * Whether the node has drawn since it was last attached. A lazy list hands a node over to another item: it
     * is reset ([onReset]) and attached with the item it leaves, and only then [update]d with the one it goes to.
     * A change of `active` before the node has drawn is that hand-over, not one anyone saw: it snaps. Animated,
     * the node of the active item faded out on an item that isn't, and the active item faded in on scrolling in.
     */
    private var drawnSinceAttach = false
    private var loopJob: Job? = null

    private val radiusCache = CornerRadiusCache()

    override fun onAttach() {
        drawnSinceAttach = false
        // Resume an animation that a previous detach cut short: if progress sits away from the
        // resting value for the current `active`, carry it the rest of the way rather than leave it
        // frozen at a middle value. For a freshly recycled node this is a no-op, because onReset has
        // already snapped progress onto the target.
        val target = if (active) 1f else 0f
        if (progress.value != target) {
            progressJob?.cancel()
            progressJob = coroutineScope.launch { progress.animateTo(target, activationSpec) }
        }
        ensureAnimating()
    }

    override fun onDetach() {
        glRenderer?.dispose()
        glRenderer = null
        glChecked = false
    }

    /**
     * Called when a reusable slot — a `LazyColumn`/`LazyRow` item is the usual one — hands this node
     * to a different element.
     *
     * The node arrives here carrying whatever state the previous element left behind. In particular,
     * a show/hide animation interrupted by the preceding [onDetach] (its coroutine scope was
     * cancelled mid-flight) leaves [progress] frozen at a middle value such as 0.5. Without resetting
     * it the recycled element would show a permanent half-nimbus and keep the frame loop spinning
     * forever, because [update] only starts an animation when `active` actually flips — and a reused
     * element very often carries the same `active` as the one before it, so the flip never comes.
     *
     * Snap progress onto the resting value for the current `active` and drop the stale jobs. That
     * `active` is still the previous element's: [update] (for a changed element) then snaps to the new
     * one, the node not having drawn yet (see [drawnSinceAttach]); an identical element gets no update,
     * and the value stays right.
     */
    override fun onReset() {
        progressJob?.cancel()
        loopJob?.cancel()
        progress = Animatable(if (active) 1f else 0f)
        // Start the spike animation of the next element from the beginning rather than wherever the
        // previous one happened to be.
        timeSec = 0f
        phases = List(params.layers.size) { LayerPhases() }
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
        // Hidden and staying so: no coroutine for a loop that would end at once. A lazy list attaches
        // such a node for every item that scrolls in.
        if (!active && progress.value <= 0.001f && !progress.isRunning) return
        loopJob = coroutineScope.launch {
            var last = 0L
            while (active || progress.value > 0.001f || progress.isRunning) {
                withInfiniteAnimationFrameNanos { now ->
                    if (last != 0L) advance((now - last) / 1_000_000_000f)
                    last = now
                }
                invalidateDraw()
            }
        }
    }

    /** [seconds] more played: the clock, and each layer's motions at the speeds it has now. */
    private fun advance(seconds: Float) {
        timeSec += seconds
        val layers = params.layers
        if (phases.size != layers.size) {
            // Layers added or taken away: the ones kept go on from where they were.
            phases = List(layers.size) { phases.getOrNull(it) ?: LayerPhases() }
        }
        layers.forEachIndexed { i, layer -> phases[i].advance(layer, seconds) }
    }

    fun update(newParams: NimbusParams, newActive: Boolean, newActivationSpec: AnimationSpec<Float>) {
        // The shader source depends on the effect, and there is one shader per layer.
        val needRebuild = newParams.effect != params.effect || newParams.layers.size != params.layers.size
        val activeChanged = newActive != active
        if (newParams.shape != params.shape) radiusCache.dirty = true
        params = newParams
        active = newActive
        activationSpec = newActivationSpec
        if (needRebuild) shaders = null
        if (activeChanged) {
            progressJob?.cancel()
            val target = if (newActive) 1f else 0f
            if (drawnSinceAttach) {
                progressJob = coroutineScope.launch { progress.animateTo(target, activationSpec) }
            } else {
                progress = Animatable(target)
            }
        }
        ensureAnimating() // restarts the loop if the effect was switched back on
        invalidateDraw()
    }

    /**
     * The runtime shaders, made when the effect is first drawn and kept across detach and attach. Each one
     * compiles its source on the UI thread (about 0.15 ms on an M1, more on a phone), so a node that never
     * shows — the inactive items of a lazy list — makes none, and one scrolled out and back in makes them
     * once. Null below Android 33: GL, then Canvas.
     */
    private fun shadersOrNull(): List<AgslShader>? {
        if (!AgslShader.isSupported()) return null
        return shaders ?: List(params.layers.size) { AgslShader(nimbusShaderSource(params.effect)) }
            .also { shaders = it }
    }

    override fun ContentDrawScope.draw() {
        drawnSinceAttach = true
        val activation = progress.value
        if (activation > 0.001f && size.minDimension > 0f) {
            if (phases.size != params.layers.size) advance(0f)
            val spec = buildSpec(params, radiusCache, timeSec, phases, activation)
            if (spec != null) {
                val shaderList = shadersOrNull()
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
