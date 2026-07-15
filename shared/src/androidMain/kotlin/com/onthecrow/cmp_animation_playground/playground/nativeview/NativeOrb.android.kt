package com.onthecrow.cmp_animation_playground.playground.nativeview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/** Встраиваем кастомный [OrbRenderEffectView] в Compose через AndroidView-интероп. */
@Composable
actual fun RenderEffectOrb(shape: OrbShape, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context -> OrbRenderEffectView(context).apply { setShape(shape) } },
        update = { it.setShape(shape) },
    )
}

/** Встраиваем [OrbGlSurfaceView]; при выходе из композиции ставим GL-поток на паузу. */
@Composable
actual fun OpenGlOrb(shape: OrbShape, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context -> OrbGlSurfaceView(context, shape) },
        onRelease = { it.onPause() },
    )
}
