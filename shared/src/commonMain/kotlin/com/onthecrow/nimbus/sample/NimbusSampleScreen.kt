package com.onthecrow.nimbus.sample

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onthecrow.nimbus.nimbus

private val ButtonSize = 140.dp

/**
 * The button sits at the top and the settings fill everything below it.
 *
 * The button's row is given a fixed height rather than wrapping the button: the effect is drawn
 * OUTSIDE the button's bounds, and without that headroom its glow would spill over the settings.
 */
@Composable
fun NimbusSampleScreen() {
    val viewModel: SampleViewModel = viewModel { SampleViewModel() }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val fileSharer = rememberKotlinFileSharer()

    val buttonColor by animateColorAsState(
        targetValue = if (settings.active) settings.buttonColor else ButtonColorIdle,
        animationSpec = tween(settings.activationDurationMs),
    )
    // The button and the effect must be given the same shape, or the spikes will not sit on its edge.
    val shape = settings.toShape()

    // A Surface, not a bare background: it is what publishes the content colour every Text below
    // inherits. Without it they fall back to black on a black background.
    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Box(
                    Modifier.fillMaxWidth().height(ButtonAreaHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        onClick = viewModel::toggleActive,
                        shape = shape,
                        color = buttonColor,
                        modifier = Modifier
                            .size(ButtonSize)
                            .nimbus(
                                shape = shape,
                                active = settings.active,
                                layers = settings.toNimbusLayers(),
                                sharpness = settings.sharpness,
                                collar = settings.collarDp.dp,
                                effect = settings.effect,
                                effectIntensity = settings.effectIntensity,
                                countEasing = settings.countEasing.easing,
                                rotationEasing = settings.rotationEasing.easing,
                                activationSpec = tween(settings.activationDurationMs),
                            ),
                        content = {},
                    )
                }
                SettingsPanel(
                    settings = settings,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f),
                )
            }
            // Export the current settings as a ready-to-paste NimbusButton.kt.
            IconButton(
                onClick = { fileSharer.share(ExportFileName, exportNimbusButton(settings)) },
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp),
            ) {
                Icon(ExportIcon, contentDescription = "Export as .kt")
            }
        }
    }
}

/** Enough room for the button plus the halo the effect throws around it. */
private val ButtonAreaHeight = 260.dp
