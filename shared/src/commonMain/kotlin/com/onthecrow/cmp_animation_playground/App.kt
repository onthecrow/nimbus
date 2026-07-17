package com.onthecrow.cmp_animation_playground

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.onthecrow.cmp_animation_playground.sample.NimbusSampleScreen

// A dark scheme: the effect is light emitted around the shape, and that only reads on a dark surface.
private val NimbusColorScheme = darkColorScheme(
    primary = Color(0xFF4DD0E1),
    onPrimary = Color(0xFF00363D),
    secondary = Color(0xFF7C4DFF),
    background = Color(0xFF07070C),
    surface = Color(0xFF12121A),
)

@Composable
@Preview
fun App() {
    MaterialTheme(colorScheme = NimbusColorScheme) {
        NimbusSampleScreen()
    }
}
