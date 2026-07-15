package com.onthecrow.cmp_animation_playground.playground

import androidx.compose.ui.graphics.Color

/**
 * Четыре «похожих, но разных» анимации орба. Каждая рисуется всеми доступными рендерерами,
 * поэтому геометрия/цвета держатся максимально одинаковыми между Canvas / шейдером / GL.
 */
enum class OrbShape(val title: String) {
    RING("Кольцо"),
    BLOB("Блоб"),
    RINGS("Кольца"),
    DISC("Жидкий диск"),
}

/**
 * Технологии рендеринга.
 *
 * - [CANVAS] — Compose Canvas + математика, чистый commonMain, работает везде.
 * - [SHADER] — GPU-шейдер: AGSL (Android 33+) / Skia RuntimeEffect (iOS). Общий исходник.
 * - [RENDER_EFFECT] — кастомный android.view.View + RenderEffect. Только Android.
 * - [OPENGL] — GLSurfaceView + GLSL ES. Только Android.
 */
enum class OrbRenderer(val title: String, val subtitle: String) {
    CANVAS("Canvas + math", "commonMain · всё"),
    SHADER("AGSL / SkSL", "GPU-шейдер · всё"),
    RENDER_EFFECT("RenderEffect View", "androidView · Android"),
    OPENGL("OpenGL ES", "GLSurfaceView · Android"),
}

/** Неоновая палитра со скриншотов. Те же значения зашиты в шейдерах ([orbBody]). */
val OrbPalette = listOf(
    Color(0xFF4FC3F7), // голубой
    Color(0xFF7C4DFF), // фиолетовый
    Color(0xFFE040FB), // маджента
    Color(0xFF18FFFF), // циан
)

/** Тёмный фон ячейки — согласован с `bg` внутри шейдеров. */
val OrbBackground = Color(0xFF0B0B14)
