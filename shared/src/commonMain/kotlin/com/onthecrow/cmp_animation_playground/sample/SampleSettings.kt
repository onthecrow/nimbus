package com.onthecrow.cmp_animation_playground.sample

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusLayer
import com.onthecrow.nimbus.NimbusMotion
import kotlinx.serialization.Serializable

/** Shape presets offered by the sample; the modifier itself accepts any [Shape]. */
enum class ShapeOption(val label: String) {
    CIRCLE("Circle"),
    ROUNDED("Rounded"),
    RECT("Rectangle"),
}

/** Named easings offered by the sample; the modifier itself accepts any [Easing]. */
enum class EasingOption(val label: String, val easing: Easing) {
    LINEAR("Linear", LinearEasing),
    FAST_OUT_SLOW_IN("FastOutSlowIn", FastOutSlowInEasing),
    LINEAR_OUT_SLOW_IN("LinearOutSlowIn", LinearOutSlowInEasing),
    FAST_OUT_LINEAR_IN("FastOutLinearIn", FastOutLinearInEasing),
}

/**
 * A [NimbusLayer] in a form that survives a restart: [Color] is kept as a packed ARGB int, since it
 * is not serializable itself.
 */
@Serializable
data class LayerSettings(
    val colorArgb: Int,
    val minSpikesCount: Int = 4,
    val maxSpikesCount: Int = 10,
    val maxPeakHeight: Float = 0.4f,
    val alpha: Float = 0.85f,
    val spawnSpeed: Float = 0.10f,
    val sizeChangeSpeed: Float = 1.2f,
    val motionMode: NimbusMotion = NimbusMotion.RIGID,
    val rotationSpeed: Float = 0.2f,
    val wobbleAmount: Float = 0.30f,
    val wobbleSpeed: Float = 0.5f,
    val jitter: Float = 0.12f,
    val widthFactor: Float = 1.15f,
) {
    val color: Color get() = Color(colorArgb)

    fun toNimbusLayer(): NimbusLayer = NimbusLayer(
        color = color,
        minSpikesCount = minSpikesCount,
        maxSpikesCount = maxSpikesCount,
        maxPeakHeight = maxPeakHeight,
        alpha = alpha,
        spawnSpeed = spawnSpeed,
        sizeChangeSpeed = sizeChangeSpeed,
        motionMode = motionMode,
        rotationSpeed = rotationSpeed,
        wobbleAmount = wobbleAmount,
        wobbleSpeed = wobbleSpeed,
        jitter = jitter,
        widthFactor = widthFactor,
    )
}

/**
 * Everything the sample lets you tweak: the full public contract of `Modifier.nimbus`, plus the
 * couple of knobs the demo button itself needs.
 *
 * The defaults are the settings the library was tuned against.
 */
@Serializable
data class SampleSettings(
    val active: Boolean = false,
    val shape: ShapeOption = ShapeOption.CIRCLE,
    val cornerRadiusDp: Float = 24f,
    val sharpness: Float = 0.5f,
    val collarDp: Float = 4f,
    val effect: NimbusEffect = NimbusEffect.GLOW,
    val effectIntensity: Float = 1f,
    val countEasing: EasingOption = EasingOption.FAST_OUT_SLOW_IN,
    val rotationEasing: EasingOption = EasingOption.LINEAR,
    val activationDurationMs: Int = 700,
    /** Colour the button takes while the effect is on; it fades back to a dim idle tone when off. */
    val buttonColorArgb: Int = DefaultButtonColorArgb,
    val layers: List<LayerSettings> = DefaultLayers,
) {
    val buttonColor: Color get() = Color(buttonColorArgb)

    /** The [Shape] to hand both to the button and to the modifier — they must match. */
    fun toShape(): Shape = when (shape) {
        ShapeOption.CIRCLE -> CircleShape
        ShapeOption.ROUNDED -> RoundedCornerShape(cornerRadiusDp.dp)
        ShapeOption.RECT -> RectangleShape
    }

    fun toNimbusLayers(): List<NimbusLayer> = layers.map { it.toNimbusLayer() }

    companion object {
        val DefaultButtonColorArgb: Int = Color(0xFF4DD0E1).toArgb()

        val DefaultLayers: List<LayerSettings> = listOf(
            LayerSettings(
                colorArgb = Color(0xFF4DD0E1).toArgb(),
                minSpikesCount = 5,
                maxSpikesCount = 9,
                maxPeakHeight = 0.12f,
                alpha = 0.80f,
                motionMode = NimbusMotion.RIGID,
                rotationSpeed = 0.20f,
            ),
            LayerSettings(
                colorArgb = Color(0xFF7C4DFF).toArgb(),
                minSpikesCount = 4,
                maxSpikesCount = 7,
                maxPeakHeight = 0.2f,
                alpha = 0.75f,
                motionMode = NimbusMotion.RIGID,
                rotationSpeed = -0.15f,
            ),
        )

        /** A sensible starting point when the user adds a layer by hand. */
        fun newLayer(): LayerSettings = LayerSettings(
            colorArgb = Color(0xFF4DD0E1).toArgb(),
            minSpikesCount = 4,
            maxSpikesCount = 8,
            maxPeakHeight = 0.16f,
            alpha = 0.75f,
        )
    }
}

/** What the demo button fades back to once the effect is switched off. */
val ButtonColorIdle = Color(0xFF20202C)
