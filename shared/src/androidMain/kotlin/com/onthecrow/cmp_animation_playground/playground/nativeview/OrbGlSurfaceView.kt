package com.onthecrow.cmp_animation_playground.playground.nativeview

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.onthecrow.cmp_animation_playground.playground.OrbShape
import com.onthecrow.cmp_animation_playground.playground.shader.orbBody
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Real OpenGL ES: a full-screen fragment shader in a [GLSurfaceView] (GLES 3.0).
 *
 * The very same [orbBody] (as in AGSL/SkSL), but wrapped in a GLSL header with
 * `#define float2 vec2` and so on — the orb logic is identical, only the "dialect header"
 * differs. The full-screen triangle is generated from `gl_VertexID` without a VBO.
 */
class OrbGlSurfaceView(context: Context, shape: OrbShape) : GLSurfaceView(context) {

    init {
        setEGLContextClientVersion(3)
        setRenderer(OrbRenderer(shape))
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    private class OrbRenderer(private val shape: OrbShape) : Renderer {
        private var program = 0
        private var resLoc = 0
        private var timeLoc = 0
        private var width = 1f
        private var height = 1f
        private var startNanos = 0L

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES30.glClearColor(0.043f, 0.043f, 0.078f, 1f)
            val vs = compile(GLES30.GL_VERTEX_SHADER, VERTEX_SRC)
            val fs = compile(GLES30.GL_FRAGMENT_SHADER, glslSource(shape))
            if (vs == 0 || fs == 0) return
            program = GLES30.glCreateProgram()
            GLES30.glAttachShader(program, vs)
            GLES30.glAttachShader(program, fs)
            GLES30.glLinkProgram(program)
            val ok = IntArray(1)
            GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, ok, 0)
            if (ok[0] == 0) {
                Log.e(TAG, "Program link failed: ${GLES30.glGetProgramInfoLog(program)}")
                GLES30.glDeleteProgram(program)
                program = 0
            }
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            resLoc = GLES30.glGetUniformLocation(program, "iResolution")
            timeLoc = GLES30.glGetUniformLocation(program, "iTime")
            startNanos = System.nanoTime()
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            GLES30.glViewport(0, 0, w, h)
            width = w.toFloat()
            height = h.toFloat()
        }

        override fun onDrawFrame(gl: GL10?) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            if (program == 0) return
            GLES30.glUseProgram(program)
            GLES30.glUniform2f(resLoc, width, height)
            GLES30.glUniform1f(timeLoc, (System.nanoTime() - startNanos) / 1_000_000_000f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        }
    }

    companion object {
        private const val TAG = "OrbGlSurfaceView"

        private const val VERTEX_SRC = """#version 300 es
const vec2 verts[3] = vec2[3](vec2(-1.0, -1.0), vec2(3.0, -1.0), vec2(-1.0, 3.0));
void main() {
    gl_Position = vec4(verts[gl_VertexID], 0.0, 1.0);
}
"""

        private fun compile(type: Int, src: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, src)
            GLES30.glCompileShader(id)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) {
                Log.e(TAG, "Shader compile failed: ${GLES30.glGetShaderInfoLog(id)}\n---\n$src")
                GLES30.glDeleteShader(id)
                return 0
            }
            return id
        }

        /** GLSL wrapper over the shared [orbBody]: dialect #defines + Y flip (GL is bottom-up). */
        private fun glslSource(shape: OrbShape): String =
            "#version 300 es\n" +
                "precision highp float;\n" +
                "precision highp int;\n" +
                "#define half float\n#define half2 vec2\n#define half3 vec3\n#define half4 vec4\n" +
                "#define float2 vec2\n#define float3 vec3\n#define float4 vec4\n" +
                "uniform vec2 iResolution;\n" +
                "uniform float iTime;\n" +
                "out vec4 fragColor;\n" +
                orbBody(shape) +
                "\nvoid main() {\n" +
                "    vec2 fc = vec2(gl_FragCoord.x, iResolution.y - gl_FragCoord.y);\n" +
                "    fragColor = orbMain(fc, iResolution, iTime);\n" +
                "}\n"
    }
}
