package com.onthecrow.cmp_animation_playground.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onthecrow.cmp_animation_playground.playground.canvas.CanvasOrb
import com.onthecrow.cmp_animation_playground.playground.nativeview.OpenGlOrb
import com.onthecrow.cmp_animation_playground.playground.nativeview.RenderEffectOrb
import com.onthecrow.cmp_animation_playground.playground.shader.ShaderOrb
import androidx.compose.material3.Text

private val ScreenBackground = Color(0xFF07070C)
private val TitleColor = Color(0xFFEDEDF5)
private val SubtitleColor = Color(0xFF8A8AA0)

/**
 * Showcase screen: a vertical Column where, for each of the four shapes, all four
 * renderers are shown in a 2×2 grid.
 */
@Composable
fun PlaygroundScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScreenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = "CMP Animation Playground",
            color = TitleColor,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "4 анимации × 4 рендерера · Canvas и шейдер работают везде, RenderEffect и OpenGL — только Android",
            color = SubtitleColor,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        for (shape in OrbShape.entries) {
            ShapeSection(shape)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ShapeSection(shape: OrbShape) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(
            text = shape.title,
            color = TitleColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        val renderers = OrbRenderer.entries
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrbCell(shape, renderers[0], Modifier.weight(1f))
                OrbCell(shape, renderers[1], Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrbCell(shape, renderers[2], Modifier.weight(1f))
                OrbCell(shape, renderers[3], Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OrbCell(shape: OrbShape, renderer: OrbRenderer, modifier: Modifier = Modifier) {
    Column(modifier) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(OrbBackground),
            contentAlignment = Alignment.Center,
        ) {
            when (renderer) {
                OrbRenderer.CANVAS -> CanvasOrb(shape, Modifier.fillMaxSize())
                OrbRenderer.SHADER -> ShaderOrb(shape, Modifier.fillMaxSize())
                OrbRenderer.RENDER_EFFECT -> RenderEffectOrb(shape, Modifier.fillMaxSize())
                OrbRenderer.OPENGL -> OpenGlOrb(shape, Modifier.fillMaxSize())
            }
        }
        Text(
            text = renderer.title,
            color = TitleColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = renderer.subtitle,
            color = SubtitleColor,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}
