package com.onthecrow.cmp_animation_playground.playground.nativeview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onthecrow.cmp_animation_playground.playground.OrbShape

/*
 * RenderEffect и OpenGL/GLSurfaceView — это API платформы Android (android.view.View,
 * android.graphics.RenderEffect, android.opengl.GLSurfaceView). Прямых аналогов в CMP/iOS нет
 * (теоретически можно UIKitView + Metal, но это уже другая технология), поэтому на iOS
 * показываем честную заглушку.
 */

@Composable
actual fun RenderEffectOrb(shape: OrbShape, modifier: Modifier) =
    NativeUnavailable(modifier, "RenderEffect View\n— только Android")

@Composable
actual fun OpenGlOrb(shape: OrbShape, modifier: Modifier) =
    NativeUnavailable(modifier, "OpenGL ES\n— только Android")

@Composable
private fun NativeUnavailable(modifier: Modifier, label: String) {
    Box(modifier.background(Color(0xFF14141F)), contentAlignment = Alignment.Center) {
        Text(
            text = label,
            color = Color(0xFF6A6A80),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(8.dp),
        )
    }
}
