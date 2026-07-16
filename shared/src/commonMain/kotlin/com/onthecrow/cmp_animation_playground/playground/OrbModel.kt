package com.onthecrow.cmp_animation_playground.playground

import androidx.compose.ui.graphics.Color

/**
 * Four "similar but different" orb animations. Each one is drawn by every available renderer,
 * so the geometry/colors are kept as close as possible between Canvas / shader / GL.
 */
enum class OrbShape(val title: String) {
    RING("Кольцо"),
    BLOB("Блоб"),
    RINGS("Кольца"),
    DISC("Жидкий диск"),
}

/**
 * Rendering technologies.
 *
 * - [CANVAS] — Compose Canvas + math, pure commonMain, works everywhere.
 * - [SHADER] — GPU shader: AGSL (Android 33+) / Skia RuntimeEffect (iOS). Shared source.
 * - [RENDER_EFFECT] — custom android.view.View + RenderEffect. Android only.
 * - [OPENGL] — GLSurfaceView + GLSL ES. Android only.
 */
enum class OrbRenderer(val title: String, val subtitle: String) {
    CANVAS("Canvas + math", "commonMain · всё"),
    SHADER("AGSL / SkSL", "GPU-шейдер · всё"),
    RENDER_EFFECT("RenderEffect View", "androidView · Android"),
    OPENGL("OpenGL ES", "GLSurfaceView · Android"),
}

/** Neon palette from the screenshots. The same values are hardcoded in the shaders ([orbBody]). */
val OrbPalette = listOf(
    Color(0xFF4FC3F7), // light blue
    Color(0xFF7C4DFF), // purple
    Color(0xFFE040FB), // magenta
    Color(0xFF18FFFF), // cyan
)

/** Dark cell background — kept in sync with `bg` inside the shaders. */
val OrbBackground = Color(0xFF0B0B14)
