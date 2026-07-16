package com.onthecrow.nimbus.internal

import androidx.compose.animation.core.Easing
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusLayer

/**
 * Everything `Modifier.nimbus` was told about how the effect should LOOK, bundled together.
 *
 * `active` and its animation spec are deliberately not here: those describe when the effect is
 * shown rather than what it looks like, and the node treats a change to them differently.
 */
internal data class NimbusParams(
    val shape: Shape,
    val layers: List<NimbusLayer>,
    val sharpness: Float,
    val collar: Dp,
    val effect: NimbusEffect,
    val effectIntensity: Float,
    val countEasing: Easing,
    val rotationEasing: Easing,
)
