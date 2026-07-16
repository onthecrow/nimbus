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
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.shader.NIMBUS_GLSL_VERTEX
import com.onthecrow.nimbus.shader.nimbusGlslSource
import java.nio.ByteBuffer
import java.nio.ByteOrder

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
 * Everything runs on the caller's thread (Compose records its draw pass on the UI thread), so the
 * EGL context is simply made current there; no render thread or cross-thread synchronisation.
 */
internal actual fun createNimbusGlRenderer(): NimbusGlRenderer? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) null else AndroidGlRenderer()

private const val TAG = "Nimbus"

private class AndroidGlRenderer : NimbusGlRenderer {

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null

    private var output: GlOutput? = null
    private var width = 0
    private var height = 0

    private var program = 0
    private var programEffect: NimbusEffect? = null
    private var vao = 0

    /** Once GL has failed we stop retrying it every frame and let Canvas take over for good. */
    private var failed = false

    override fun render(frame: NimbusFrame): ImageBitmap? {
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

    override fun dispose() {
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
 * only in that hand-off; the shader, the program and the draw calls are identical.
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

/** How many frames' buffers are kept alive after being handed to Compose. */
private const val RETAIN_FRAMES = 2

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
 * Buffers are recycled by the reader, so a frame handed to Compose must stay untouched until it has
 * actually been composited. Images are therefore released [RETAIN_FRAMES] frames late rather than
 * immediately, which keeps the compositor from reading a buffer we have already started reusing.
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
 * the effect identical on old devices.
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
    private val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    override fun produce(display: EGLDisplay): ImageBitmap? {
        readBuffer.rewind()
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, readBuffer)
        readBuffer.rewind()
        bitmap.copyPixelsFromBuffer(readBuffer)
        return bitmap.asImageBitmap()
    }

    override fun release(display: EGLDisplay) {
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        bitmap.recycle()
    }
}
