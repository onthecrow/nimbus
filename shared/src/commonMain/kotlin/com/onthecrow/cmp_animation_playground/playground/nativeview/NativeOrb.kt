package com.onthecrow.cmp_animation_playground.playground.nativeview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/**
 * Кастомный android.view.View + RenderEffect (свечение через RenderEffect.createBlurEffect).
 * Технология Android-only: на iOS показывается заглушка (аналога View/RenderEffect нет).
 */
@Composable
expect fun RenderEffectOrb(shape: OrbShape, modifier: Modifier)

/**
 * GLSurfaceView + GLSL ES (полноэкранный фрагментный шейдер).
 * Технология Android-only: на iOS показывается заглушка.
 */
@Composable
expect fun OpenGlOrb(shape: OrbShape, modifier: Modifier)
