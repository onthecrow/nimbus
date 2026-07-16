package com.onthecrow.nimbus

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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * GL-фолбэк для Android < 33 (нет AGSL). Рендерит ТОТ ЖЕ шейдер на GLSL ES 3.0 офскрин и отдаёт
 * изображение, которое модификатор рисует в том же draw-проходе → публичный API не меняется.
 *
 * Два тира вывода:
 *   - API 29+ : ZERO-COPY. GL рендерит в Surface от [ImageReader]; забираем [Image.getHardwareBuffer]
 *               (API 28) и оборачиваем в hardware-[Bitmap] через `Bitmap.wrapHardwareBuffer` (API 29).
 *               Без чтения на CPU. (Java-биндинг glEGLImageTargetTexture2DOES для EGLImage непригоден,
 *               поэтому идём через ImageReader — это и даёт zero-copy без NDK.)
 *   - API 26-28: glReadPixels из pbuffer в [Bitmap]. Вид идентичный, но есть GPU→CPU чтение за кадр.
 */
internal actual fun createNimbusGlRenderer(): NimbusGlRenderer? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) null else AndroidGlRenderer()

private const val RETAIN_FRAMES = 2

private class AndroidGlRenderer : NimbusGlRenderer {

    private val zeroCopy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var program = 0
    private var programEffect: NimbusEffect? = null
    private var vao = 0

    private var width = 0
    private var height = 0

    private var reader: ImageReader? = null
    private val retained = ArrayDeque<Pair<Image, HardwareBuffer>>()

    private var readBuf: ByteBuffer? = null
    private var cpuBitmap: Bitmap? = null

    private var failed = false

    override fun render(frame: NimbusFrame): ImageBitmap? {
        if (failed || frame.widthPx <= 0 || frame.heightPx <= 0) return null
        return try {
            ensureEgl()
            ensureTarget(frame.widthPx, frame.heightPx)
            ensureProgram(frame.effect)
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) error("eglMakeCurrent failed")
            drawFrame(frame)
            if (zeroCopy) produceZeroCopy() else produceReadPixels()
        } catch (t: Throwable) {
            // Любой сбой GL → отдаём null, модификатор нарисует Canvas-фолбэком.
            android.util.Log.w("Nimbus", "GL fallback unavailable, using Canvas: ${t.message}", t)
            failed = true
            dispose()
            null
        }
    }

    // ---------- EGL ----------

    private fun ensureEgl() {
        if (display != EGL14.EGL_NO_DISPLAY) return
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) error("no EGL display")
        val ver = IntArray(2)
        if (!EGL14.eglInitialize(display, ver, 0, ver, 1)) error("eglInitialize failed")

        val surfaceBit = if (zeroCopy) EGL14.EGL_WINDOW_BIT else EGL14.EGL_PBUFFER_BIT
        val cfgAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, surfaceBit,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val cfgs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        if (!EGL14.eglChooseConfig(display, cfgAttribs, 0, cfgs, 0, 1, n, 0) || n[0] == 0) {
            error("eglChooseConfig failed")
        }
        config = cfgs[0]
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        if (context == EGL14.EGL_NO_CONTEXT) error("eglCreateContext failed")
    }

    private fun ensureTarget(w: Int, h: Int) {
        if (w == width && h == height && surface != EGL14.EGL_NO_SURFACE) return
        releaseTarget()
        width = w
        height = h
        if (zeroCopy) {
            val r = ImageReader.newInstance(
                w, h, PixelFormat.RGBA_8888, RETAIN_FRAMES + 2,
                HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
            )
            reader = r
            surface = EGL14.eglCreateWindowSurface(display, config, r.surface, intArrayOf(EGL14.EGL_NONE), 0)
        } else {
            surface = EGL14.eglCreatePbufferSurface(
                display, config, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0,
            )
            readBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            cpuBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }
        if (surface == EGL14.EGL_NO_SURFACE) error("eglCreateSurface failed")
    }

    // ---------- Программа ----------

    private fun ensureProgram(effect: NimbusEffect) {
        if (program != 0 && programEffect == effect) return
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) error("eglMakeCurrent failed")
        if (program != 0) GLES30.glDeleteProgram(program)
        program = buildProgram(NIMBUS_GLSL_VERTEX, nimbusGlslSource(effect))
        programEffect = effect
        if (vao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            vao = ids[0]
        }
    }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vs)
        GLES30.glAttachShader(p, fs)
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(p)
            GLES30.glDeleteProgram(p)
            error("link failed: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return p
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(s)
            GLES30.glDeleteShader(s)
            error("compile failed: $log")
        }
        return s
    }

    // ---------- Кадр ----------

    private fun u(name: String) = GLES30.glGetUniformLocation(program, name)

    private fun drawFrame(f: NimbusFrame) {
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        // Шейдер отдаёт премультиплированный цвет → SrcOver для premultiplied.
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(program)
        GLES30.glBindVertexArray(vao)

        // Y: у GL начало снизу. Для ImageReader/Surface (буфер сверху вниз) нужен флип;
        // для glReadPixels флип НЕ нужен — чтение снизу вверх само компенсирует.
        GLES30.glUniform1f(u("iFlipY"), if (zeroCopy) 1f else 0f)
        GLES30.glUniform2f(u("iResolution"), width.toFloat(), height.toFloat())
        GLES30.glUniform2f(u("iHalfSize"), f.halfW, f.halfH)
        GLES30.glUniform1f(u("iRadius"), f.radius)
        GLES30.glUniform1f(u("iScale"), f.scale)
        GLES30.glUniform1f(u("iExpo"), f.expo)
        GLES30.glUniform1f(u("iIntensity"), f.intensity)
        GLES30.glUniform1f(u("iCollar"), f.collarPx)
        GLES30.glUniform1f(u("iTime"), f.time)

        for (l in f.layers) {
            GLES30.glUniform3f(u("iColor"), l.r, l.g, l.b)
            GLES30.glUniform1f(u("iAlpha"), l.alpha)
            GLES30.glUniform1f(u("iMaxPeakH"), l.maxPeakH)
            GLES30.glUniform1f(u("iBias"), l.bias)
            GLES30.glUniform1f(u("iSizeSpeed"), l.sizeSpeed)
            GLES30.glUniform1f(u("iCountSpeed"), l.countSpeed)
            GLES30.glUniform1f(u("iMaxSpikes"), l.maxSpikes)
            GLES30.glUniform1f(u("iMode"), l.mode)
            GLES30.glUniform1f(u("iRotation"), l.rotation)
            GLES30.glUniform1f(u("iJitter"), l.jitter)
            GLES30.glUniform1f(u("iWobbleAmp"), l.wobbleAmp)
            GLES30.glUniform1f(u("iWobbleSpeed"), l.wobbleSpeed)
            GLES30.glUniform1f(u("iWidthK"), l.widthK)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        }
        GLES30.glBindVertexArray(0)
    }

    // ---------- Вывод ----------

    private fun produceZeroCopy(): ImageBitmap? {
        if (!EGL14.eglSwapBuffers(display, surface)) return null
        val r = reader ?: return null
        val img = r.acquireLatestImage() ?: return null
        val hb = img.hardwareBuffer
        if (hb == null) {
            img.close()
            return null
        }
        val bmp = Bitmap.wrapHardwareBuffer(hb, null)
        if (bmp == null) {
            hb.close()
            img.close()
            return null
        }
        // Держим буфер живым, пока композитор может его читать (несколько кадров), потом отпускаем.
        retained.addLast(img to hb)
        while (retained.size > RETAIN_FRAMES) {
            val (oi, ob) = retained.removeFirst()
            ob.close()
            oi.close()
        }
        return bmp.asImageBitmap()
    }

    private fun produceReadPixels(): ImageBitmap? {
        val buf = readBuf ?: return null
        val bmp = cpuBitmap ?: return null
        buf.rewind()
        // ARGB_8888 в памяти лежит как RGBA — совпадает с GL_RGBA/GL_UNSIGNED_BYTE.
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        buf.rewind()
        bmp.copyPixelsFromBuffer(buf)
        return bmp.asImageBitmap()
    }

    // ---------- Очистка ----------

    private fun releaseTarget() {
        while (retained.isNotEmpty()) {
            val (i, b) = retained.removeFirst()
            b.close()
            i.close()
        }
        if (surface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroySurface(display, surface)
            surface = EGL14.EGL_NO_SURFACE
        }
        reader?.close()
        reader = null
        cpuBitmap?.recycle()
        cpuBitmap = null
        readBuf = null
        width = 0
        height = 0
    }

    override fun dispose() {
        if (display == EGL14.EGL_NO_DISPLAY) return
        try {
            EGL14.eglMakeCurrent(display, surface, surface, context)
            if (program != 0) GLES30.glDeleteProgram(program)
            if (vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        } catch (_: Throwable) {
            // игнорируем — всё равно всё сносим
        }
        program = 0
        programEffect = null
        vao = 0
        releaseTarget()
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        context = EGL14.EGL_NO_CONTEXT
        EGL14.eglTerminate(display)
        display = EGL14.EGL_NO_DISPLAY
        config = null
    }
}
