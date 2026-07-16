package com.onthecrow.nimbus

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.nimbus.internal.NimbusElement
import com.onthecrow.nimbus.internal.NimbusParams

/**
 * Draws an animated nimbus — a ring of spikes — around [shape]. It is rendered OUTSIDE the node's
 * bounds and changes neither the node's size nor the layout around it, so it can be applied to any
 * composable.
 *
 * Because it draws past its own bounds, no ancestor may clip it.
 *
 * A backend is picked automatically and the result looks the same on all of them: Skia SkSL on iOS,
 * Desktop and Web; AGSL on Android 33+; off-screen GLSL on older Android (zero-copy on API 29-32,
 * `glReadPixels` on 26-28); and a Canvas fallback if GL turns out to be unavailable.
 *
 * @param shape the shape the spikes are built around. Pass the same shape the composable itself
 *   uses, otherwise the spikes will not line up with its edges.
 * @param active whether the effect is shown. Toggling it animates the effect in or out over
 *   [activationSpec] instead of making it pop; while it is off, the node is not redrawn at all.
 * @param layers the spike layers, drawn back to front (see [NimbusLayer]).
 * @param sharpness the spike profile, `0f`..`1f`. `0f` gives wide, rounded, dome-like spikes, `1f`
 *   gives narrow ones drawn out into pointed tips. Technically it is the exponent applied to each
 *   spike's bump profile.
 * @param collar width of the band that joins the spikes at their base. `0.dp` leaves the spikes
 *   separate and starting right at the shape's edge; larger values wrap the shape in a continuous
 *   band the spikes grow out of. Never negative — there is either no band or a real one.
 * @param effect the visual style applied to the spikes (see [NimbusEffect]).
 * @param effectIntensity strength of that style, `0f`..`1f`. `0f` leaves the bare spike geometry.
 * @param countEasing easing applied while a layer's spike count sweeps between its min and max.
 * @param rotationEasing easing applied within each revolution of a rotating layer; [LinearEasing]
 *   keeps the rotation perfectly even, other easings make it speed up and slow down each turn.
 * @param activationSpec the animation used when [active] changes — set its duration here.
 */
fun Modifier.nimbus(
    shape: Shape = RectangleShape,
    active: Boolean = true,
    layers: List<NimbusLayer> = NimbusLayer.DefaultLayers,
    sharpness: Float = 0.5f,
    collar: Dp = 4.dp,
    effect: NimbusEffect = NimbusEffect.GLOW,
    effectIntensity: Float = 1f,
    countEasing: Easing = FastOutSlowInEasing,
    rotationEasing: Easing = LinearEasing,
    activationSpec: AnimationSpec<Float> = tween(600),
): Modifier = this then NimbusElement(
    params = NimbusParams(
        shape = shape,
        layers = layers,
        sharpness = sharpness,
        collar = collar,
        effect = effect,
        effectIntensity = effectIntensity,
        countEasing = countEasing,
        rotationEasing = rotationEasing,
    ),
    active = active,
    activationSpec = activationSpec,
)
