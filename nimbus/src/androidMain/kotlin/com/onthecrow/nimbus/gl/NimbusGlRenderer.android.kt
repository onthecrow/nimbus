package com.onthecrow.nimbus.gl

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.shader.NIMBUS_GLSL_VERTEX
import com.onthecrow.nimbus.shader.nimbusGlslSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * The GL fallback for Android below API 33, where AGSL does not exist yet.
 *
 * It runs the SAME shader body as the AGSL/SkSL path, compiled as GLSL ES, into an off-screen
 * surface and returns the result as an [ImageBitmap]. The modifier then blits that image inside its
 * own draw pass, which is why the public API is unchanged and the effect still renders outside the
 * node's bounds. A `TextureView` would have forced a different API — a real View cannot be slipped
 * behind a composable from a `Modifier` — so nothing of the sort is used here.
 *
 * Getting the frame back out of the GPU has two tiers:
 *  - **API 29+ — zero copy.** See [ZeroCopyOutput].
 *  - **API 26-28 — read back.** See [ReadPixelsOutput].
 *
 * ### Why a render thread
 *
 * All GL work happens on a dedicated thread ([AndroidGlRenderer]), never on the thread Compose
 * records its draw pass on. Below Android 13 the step that pulls a finished frame off the GPU blocks
 * until the GPU is done with it — the ImageReader fence wait on API 29+, `glReadPixels` on 26-28.
 * Under heavy GPU contention from elsewhere in the same process that wait can run into seconds, and
 * on the main thread that is an ANR (seen in the field on an Adreno 6xx running a second, busy
 * `GLSurfaceView`). On the render thread the same wait only slows the effect down; the UI stays
 * responsive.
 */
internal actual fun createNimbusGlRenderer(): NimbusGlRenderer? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) null else AndroidGlRenderer()

private const val TAG = "Nimbus"

/**
 * Drives [GlCore] from a dedicated render thread and hands Compose finished frames without ever
 * blocking it.
 *
 * [render] is called on the UI thread, once per drawn frame. It does no GL: it posts the new frame
 * to the render thread and returns the LAST finished one straight away. The cost is a one-frame
 * latency, invisible for a slow glow; the gain is that the GPU wait never lands on the main thread.
 *
 * Only one frame is ever in flight: while the render thread is busy, a newer frame simply overwrites
 * [pending], so the render thread always works on the freshest frame and old ones are dropped rather
 * than queued. Under contention this shows up as a lower effect frame rate, never as a backlog.
 */
private class AndroidGlRenderer : NimbusGlRenderer {

    private val thread = HandlerThread("NimbusGL").apply { start() }
    private val handler = Handler(thread.looper)
    private val core = GlCore()

    /** The newest frame awaiting render. A faster UI just replaces it; the render thread takes the latest. */
    private val pending = AtomicReference<NimbusFrame?>(null)

    /** True while the render thread is working, so [render] never queues a second frame behind the first. */
    private val rendering = AtomicBoolean(false)

    /** Last finished frame: written on the render thread, read on the UI thread. */
    @Volatile private var latest: ImageBitmap? = null

    @Volatile private var disposed = false

    override fun render(frame: NimbusFrame): ImageBitmap? {
        if (disposed || core.failed) return null
        pending.set(frame)
        if (rendering.compareAndSet(false, true)) {
            handler.post(::renderOnThread)
        }
        // Null for the first frame or two, before the render thread has produced anything — the
        // caller draws the Canvas fallback for those. Once a frame exists we keep returning the
        // latest, so the GL look takes over seamlessly after startup.
        return latest
    }

    private fun renderOnThread() {
        if (disposed) {
            rendering.set(false)
            return
        }
        val frame = pending.getAndSet(null)
        if (frame == null) {
            rendering.set(false)
            return
        }
        val bitmap = core.render(frame)
        if (bitmap != null) latest = bitmap

        // If the UI posted a newer frame while this one rendered, keep going instead of waiting for
        // the next draw — core.render already blocked on the GPU, so this cannot spin hot. Stop once
        // there is nothing pending, the renderer failed, or we are tearing down.
        if (!disposed && !core.failed && pending.get() != null) {
            handler.post(::renderOnThread)
        } else {
            rendering.set(false)
        }
    }

    override fun dispose() {
        disposed = true
        latest = null
        // GL teardown has to run on the thread that owns the context. quitSafely lets this queued
        // teardown (and any render already queued) finish before the looper stops.
        handler.post { core.dispose() }
        thread.quitSafely()
    }
}

/**
 * The GL worker: EGL context, program and output, plus the per-frame draw and read-back. Every
 * method here runs on the render thread — an EGL context is bound to one thread, so nothing on it
 * may be touched from anywhere else. The only field read from outside is [failed], which is why it
 * is `@Volatile`.
 */
private class GlCore {

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null

    private var output: GlOutput? = null
    private var width = 0
    private var height = 0

    private var program = 0
    private var programEffect: NimbusEffect? = null
    private var vao = 0

    /** Once GL has failed we stop retrying it and let Canvas take over for good. Read from the UI thread. */
    @Volatile var failed = false
        private set

    fun render(frame: NimbusFrame): ImageBitmap? {
        if (failed || frame.widthPx <= 0 || frame.heightPx <= 0) return null
        return try {
            ensureEgl()
            val out = ensureOutput(frame.widthPx, frame.heightPx)
            makeCurrent(out)
            ensureProgram(frame.effect)
            drawFrame(frame, out.flipY)
            out.produce(display)
        } catch (t: Throwable) {
            // GL is a best-effort optimisation here: on any failure we quietly hand the frame to the
            // Canvas fallback rather than take the app down.
            Log.w(TAG, "GL fallback unavailable, using Canvas instead: ${t.message}", t)
            failed = true
            dispose()
            null
        }
    }

    // ---------- EGL ----------

    /**
     * Brings up an off-screen EGL context once.
     *
     * The config's surface type has to match the tier: API 29+ renders into an [ImageReader]'s
     * Surface (a window surface), everything older renders into a pbuffer.
     */
    private fun ensureEgl() {
        if (display != EGL14.EGL_NO_DISPLAY) return
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) error("no EGL display")
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) error("eglInitialize failed")

        val surfaceBit =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) EGL14.EGL_WINDOW_BIT else EGL14.EGL_PBUFFER_BIT
        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, surfaceBit,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, count, 0) || count[0] == 0) {
            error("eglChooseConfig failed")
        }
        config = configs[0]
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        if (context == EGL14.EGL_NO_CONTEXT) error("eglCreateContext failed")
    }

    private fun makeCurrent(out: GlOutput) {
        if (!EGL14.eglMakeCurrent(display, out.surface, out.surface, context)) error("eglMakeCurrent failed")
    }

    /** Rebuilds the output whenever the required size changes; otherwise reuses it. */
    private fun ensureOutput(w: Int, h: Int): GlOutput {
        val existing = output
        if (existing != null && w == width && h == height) return existing
        releaseOutput()
        val cfg = config ?: error("EGL config missing")
        // The inline SDK check is what lets both us and lint know ZeroCopyOutput is safe to build.
        val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ZeroCopyOutput(display, cfg, w, h)
        } else {
            ReadPixelsOutput(display, cfg, w, h)
        }
        width = w
        height = h
        output = created
        return created
    }

    // ---------- Program ----------

    /** Compiles the GLSL for [effect], reusing the program until the effect changes. */
    private fun ensureProgram(effect: NimbusEffect) {
        if (program != 0 && programEffect == effect) return
        if (program != 0) GLES30.glDeleteProgram(program)
        program = buildProgram(NIMBUS_GLSL_VERTEX, nimbusGlslSource(effect))
        programEffect = effect
        if (vao == 0) {
            // GLES3 still wants a bound vertex array even though the vertex shader takes no inputs.
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            vao = ids[0]
        }
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, vs)
        GLES30.glAttachShader(id, fs)
        GLES30.glLinkProgram(id)
        val status = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(id)
            GLES30.glDeleteProgram(id)
            error("program link failed: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return id
    }

    private fun compile(type: Int, src: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        val status = IntArray(1)
        GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(id)
            GLES30.glDeleteShader(id)
            error("shader compile failed: $log")
        }
        return id
    }

    // ---------- Frame ----------

    private fun uniform(name: String) = GLES30.glGetUniformLocation(program, name)

    /**
     * Renders every layer into the current surface.
     *
     * Layers are drawn one after another with source-over blending, which reproduces what the shader
     * path gets for free by issuing one Compose draw per layer. The shader outputs PREMULTIPLIED
     * colour, hence `GL_ONE, GL_ONE_MINUS_SRC_ALPHA` rather than the usual `GL_SRC_ALPHA` pair.
     */
    private fun drawFrame(frame: NimbusFrame, flipY: Boolean) {
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(program)
        GLES30.glBindVertexArray(vao)

        GLES30.glUniform1f(uniform("iFlipY"), if (flipY) 1f else 0f)
        GLES30.glUniform2f(uniform("iResolution"), width.toFloat(), height.toFloat())
        GLES30.glUniform2f(uniform("iHalfSize"), frame.halfW, frame.halfH)
        GLES30.glUniform1f(uniform("iRadius"), frame.radius)
        GLES30.glUniform1f(uniform("iScale"), frame.scale)
        GLES30.glUniform1f(uniform("iExpo"), frame.expo)
        GLES30.glUniform1f(uniform("iIntensity"), frame.intensity)
        GLES30.glUniform1f(uniform("iCollar"), frame.collarPx)
        GLES30.glUniform1f(uniform("iTime"), frame.time)

        for (layer in frame.layers) {
            GLES30.glUniform3f(uniform("iColor"), layer.r, layer.g, layer.b)
            GLES30.glUniform1f(uniform("iAlpha"), layer.alpha)
            GLES30.glUniform1f(uniform("iMaxPeakH"), layer.maxPeakH)
            GLES30.glUniform1f(uniform("iBias"), layer.bias)
            GLES30.glUniform1f(uniform("iSizeChangeSpeed"), layer.sizeChangeSpeed)
            GLES30.glUniform1f(uniform("iSpawnSpeed"), layer.spawnSpeed)
            GLES30.glUniform1f(uniform("iMaxSpikes"), layer.maxSpikes)
            GLES30.glUniform1f(uniform("iMotionMode"), layer.motionMode)
            GLES30.glUniform1f(uniform("iRotation"), layer.rotation)
            GLES30.glUniform1f(uniform("iJitter"), layer.jitter)
            GLES30.glUniform1f(uniform("iWobbleAmp"), layer.wobbleAmp)
            GLES30.glUniform1f(uniform("iWobbleSpeed"), layer.wobbleSpeed)
            GLES30.glUniform1f(uniform("iWidthK"), layer.widthK)
            // Three vertices, no buffers: the vertex shader builds a full-screen triangle from
            // gl_VertexID alone.
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        }
        GLES30.glBindVertexArray(0)
    }

    // ---------- Cleanup ----------

    private fun releaseOutput() {
        output?.release(display)
        output = null
        width = 0
        height = 0
    }

    fun dispose() {
        if (display == EGL14.EGL_NO_DISPLAY) return
        try {
            output?.let { EGL14.eglMakeCurrent(display, it.surface, it.surface, context) }
            if (program != 0) GLES30.glDeleteProgram(program)
            if (vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        } catch (t: Throwable) {
            Log.w(TAG, "ignoring GL teardown failure: ${t.message}")
        }
        program = 0
        programEffect = null
        vao = 0
        releaseOutput()
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        context = EGL14.EGL_NO_CONTEXT
        EGL14.eglTerminate(display)
        display = EGL14.EGL_NO_DISPLAY
        config = null
    }
}

/**
 * Where a rendered frame goes and how it becomes an [ImageBitmap]. The two implementations differ
 * only in that hand-off; the shader, the program and the draw calls are identical. Both live on, and
 * are only ever touched from, the render thread.
 */
private interface GlOutput {
    val surface: EGLSurface

    /**
     * Whether the shader must flip its Y axis for this output. GL's origin is bottom-left, Compose's
     * is top-left, but whether that needs correcting depends on how the pixels leave the GPU.
     */
    val flipY: Boolean

    fun produce(display: EGLDisplay): ImageBitmap?

    fun release(display: EGLDisplay)
}

/**
 * How many frames' buffers are kept alive after being handed to Compose.
 *
 * A frame handed to the UI thread must stay valid until the compositor (RenderThread) has actually
 * sampled it, which happens a little after our draw pass and on a different thread again. We cannot
 * observe that moment, so we keep the last few frames' buffers alive and recycle them only once this
 * many newer frames exist — by then the UI has long moved on. One deeper than the single-threaded
 * version used to be, to cover the extra render-thread -> UI-thread hop.
 */
private const val RETAIN_FRAMES = 3

/**
 * Zero-copy hand-off, API 29+.
 *
 * GL renders into the Surface of an [ImageReader]; the finished frame is then pulled out as a
 * [HardwareBuffer] and wrapped in a hardware [Bitmap]. The pixels never touch the CPU — Compose
 * samples the very same GPU buffer.
 *
 * Why an ImageReader and not an EGLImage bound to a texture: the Java binding of
 * `glEGLImageTargetTexture2DOES` takes a `java.nio.Buffer` and cannot accept an `EGLImage`, so
 * rendering straight into a HardwareBuffer is not expressible from Kotlin. Routing through an
 * ImageReader's Surface sidesteps that entirely and keeps the whole thing NDK-free.
 *
 * The fence wait that used to stall the caller — `acquireLatestImage` blocking on the GPU — now
 * happens on the render thread, so it costs the effect a frame, not the UI a stall.
 */
@RequiresApi(Build.VERSION_CODES.Q)
private class ZeroCopyOutput(
    display: EGLDisplay,
    config: EGLConfig,
    width: Int,
    height: Int,
) : GlOutput {

    // The buffer is stored top-down while GL draws bottom-up, so the shader has to flip.
    override val flipY = true

    private val reader: ImageReader = ImageReader.newInstance(
        width, height, PixelFormat.RGBA_8888, RETAIN_FRAMES + 2,
        HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
    )

    override val surface: EGLSurface =
        EGL14.eglCreateWindowSurface(display, config, reader.surface, intArrayOf(EGL14.EGL_NONE), 0)
            .also { if (it == EGL14.EGL_NO_SURFACE) error("eglCreateWindowSurface failed") }

    private val retained = ArrayDeque<Pair<Image, HardwareBuffer>>()

    override fun produce(display: EGLDisplay): ImageBitmap? {
        if (!EGL14.eglSwapBuffers(display, surface)) return null
        val image = reader.acquireLatestImage() ?: return null
        val buffer = image.hardwareBuffer
        if (buffer == null) {
            image.close()
            return null
        }
        val bitmap = Bitmap.wrapHardwareBuffer(buffer, null)
        if (bitmap == null) {
            buffer.close()
            image.close()
            return null
        }
        retained.addLast(image to buffer)
        while (retained.size > RETAIN_FRAMES) {
            val (oldImage, oldBuffer) = retained.removeFirst()
            oldBuffer.close()
            oldImage.close()
        }
        return bitmap.asImageBitmap()
    }

    override fun release(display: EGLDisplay) {
        while (retained.isNotEmpty()) {
            val (image, buffer) = retained.removeFirst()
            buffer.close()
            image.close()
        }
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        reader.close()
    }
}

/**
 * Read-back hand-off, API 26-28, where neither `EGL15.eglCreateImage` nor
 * `Bitmap.wrapHardwareBuffer` exists yet and zero copy is out of reach without the NDK.
 *
 * GL renders into a pbuffer and the pixels are read back into a [Bitmap]. The result looks exactly
 * like the other tiers, but each frame pays for a GPU-to-CPU transfer — a deliberate trade to keep
 * the effect identical on old devices. The `glReadPixels` wait, like the fence wait above, is on the
 * render thread.
 *
 * Unlike the single-threaded version, the read-back cannot reuse one Bitmap: the UI thread may still
 * be compositing the frame we handed it while we fill the next. So frames round-robin across a few
 * bitmaps — by the time a bitmap comes round again the UI is several frames past it.
 *
 * Two details that quietly line up: `glReadPixels` returns rows bottom-up while a Bitmap wants them
 * top-down, and GL already draws bottom-up — the two cancel out, so this output must NOT flip Y.
 * And `ARGB_8888` is laid out as RGBA bytes in memory, matching `GL_RGBA` + `GL_UNSIGNED_BYTE`
 * exactly, so the read-back can be copied straight in.
 */
private class ReadPixelsOutput(
    display: EGLDisplay,
    config: EGLConfig,
    private val width: Int,
    private val height: Int,
) : GlOutput {

    override val flipY = false

    override val surface: EGLSurface = EGL14.eglCreatePbufferSurface(
        display, config, intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE), 0,
    ).also { if (it == EGL14.EGL_NO_SURFACE) error("eglCreatePbufferSurface failed") }

    private val readBuffer: ByteBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())

    // One more bitmap than frames we retain elsewhere, so the one being filled is never the one the
    // UI might still be drawing.
    private val bitmaps = Array(RETAIN_FRAMES) { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }
    private var next = 0

    override fun produce(display: EGLDisplay): ImageBitmap? {
        readBuffer.rewind()
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, readBuffer)
        readBuffer.rewind()
        val bitmap = bitmaps[next]
        next = (next + 1) % bitmaps.size
        bitmap.copyPixelsFromBuffer(readBuffer)
        return bitmap.asImageBitmap()
    }

    override fun release(display: EGLDisplay) {
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        bitmaps.forEach { it.recycle() }
    }
}
