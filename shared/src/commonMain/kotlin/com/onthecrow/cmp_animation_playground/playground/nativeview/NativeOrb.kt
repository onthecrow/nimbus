package com.onthecrow.cmp_animation_playground.playground.nativeview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/**
 * Custom android.view.View + RenderEffect (glow via RenderEffect.createBlurEffect).
 * Android-only technology: on iOS a placeholder is shown (there is no View/RenderEffect analog).
 */
@Composable
expect fun RenderEffectOrb(shape: OrbShape, modifier: Modifier)

/**
 * GLSurfaceView + GLSL ES (a full-screen fragment shader).
 * Android-only technology: on iOS a placeholder is shown.
 */
@Composable
expect fun OpenGlOrb(shape: OrbShape, modifier: Modifier)
