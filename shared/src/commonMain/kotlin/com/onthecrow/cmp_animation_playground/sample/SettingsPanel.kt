package com.onthecrow.cmp_animation_playground.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusMotion
import io.github.mohammedalaamorsi.colorpicker.ColorPickerDialog
import io.github.mohammedalaamorsi.colorpicker.ColorPickerType
import kotlinx.coroutines.launch

/** Which colour the picker dialog is editing, or null when it is closed. */
private sealed interface ColorTarget {
    data object Button : ColorTarget
    data class Layer(val index: Int) : ColorTarget
}

private val RowGap = 10.dp

/** Page 0 is the shared settings; every page after it is one layer. */
private const val MAIN_PAGE = 0

/** Matches the close button's touch target, so tabs with and without one are the same height. */
private val TabHeight = 48.dp

/**
 * Every parameter of the library's public contract, split across a tab per topic: the shared
 * settings first, then one tab per layer.
 *
 * The pager takes the remaining height (`weight`) and each page scrolls on its own, so nothing here
 * is ever measured with an unbounded height.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsPanel(
    settings: SampleSettings,
    viewModel: SampleViewModel,
    modifier: Modifier = Modifier,
) {
    var colorTarget by remember { mutableStateOf<ColorTarget?>(null) }
    val scope = rememberCoroutineScope()
    val pageCount = 1 + settings.layers.size
    val pagerState = rememberPagerState(pageCount = { pageCount })

    // Deleting the last layer would leave the pager pointing past the end.
    LaunchedEffect(pageCount) {
        if (pagerState.currentPage >= pageCount) pagerState.scrollToPage(pageCount - 1)
    }

    Column(modifier.fillMaxSize()) {
        SettingsTabs(
            layerCount = settings.layers.size,
            selected = pagerState.currentPage,
            canRemoveLayer = settings.layers.size > 1,
            onSelect = { page -> scope.launch { pagerState.animateScrollToPage(page) } },
            onAddLayer = viewModel::addLayer,
            onRemoveLayer = viewModel::removeLayer,
        )
        HorizontalPager(
            state = pagerState,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.weight(1f),
        ) { page ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(RowGap),
            ) {
                if (page == MAIN_PAGE) {
                    MainSettings(
                        settings = settings,
                        viewModel = viewModel,
                        onPickButtonColor = { colorTarget = ColorTarget.Button },
                    )
                } else {
                    val index = page - 1
                    settings.layers.getOrNull(index)?.let { layer ->
                        LayerSettings(
                            layer = layer,
                            onPickColor = { colorTarget = ColorTarget.Layer(index) },
                            onChange = { transform -> viewModel.updateLayer(index, transform) },
                        )
                    }
                }
            }
        }
    }

    // The picker seeds itself from the current colour and reports the new one on confirm.
    colorTarget?.let { target ->
        val current = when (target) {
            ColorTarget.Button -> settings.buttonColor
            is ColorTarget.Layer -> settings.layers.getOrNull(target.index)?.color
        } ?: return@let
        ColorPickerDialog(
            show = true,
            onDismissRequest = { colorTarget = null },
            type = ColorPickerType.Classic(initialColor = current),
            onPickedColor = { picked ->
                when (target) {
                    ColorTarget.Button -> viewModel.update { it.copy(buttonColorArgb = picked.toArgb()) }
                    is ColorTarget.Layer -> viewModel.updateLayer(target.index) { it.copy(colorArgb = picked.toArgb()) }
                }
                colorTarget = null
            },
        )
    }
}

/**
 * A hand-rolled tab strip: "Main", then a closable tab per layer, with the add button pinned to the
 * right so it stays reachable however many layers there are.
 *
 * Material's `PrimaryTabRow` is not used because a tab here has to carry its own close button, which
 * its `Tab` slot does not lend itself to.
 */
@Composable
private fun SettingsTabs(
    layerCount: Int,
    selected: Int,
    canRemoveLayer: Boolean,
    onSelect: (Int) -> Unit,
    onAddLayer: () -> Unit,
    onRemoveLayer: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.Bottom,
        ) {
            TabItem(text = "Main", selected = selected == MAIN_PAGE, onClick = { onSelect(MAIN_PAGE) })
            repeat(layerCount) { index ->
                TabItem(
                    text = "Layer ${index + 1}",
                    selected = selected == index + 1,
                    onClick = { onSelect(index + 1) },
                    onClose = if (canRemoveLayer) {
                        { onRemoveLayer(index) }
                    } else {
                        null
                    },
                )
            }
        }
        IconButton(onClick = onAddLayer) {
            Icon(PlusIcon, contentDescription = "Add layer")
        }
    }
}

/** One tab; [onClose] adds the cross that deletes it, with its own 48.dp touch target. */
@Composable
private fun TabItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val accent = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    // IntrinsicSize.Max is what lets the underline span the tab: inside a horizontal scroll the
    // incoming maxWidth is infinite, so a plain fillMaxWidth() would collapse the indicator to zero.
    Column(
        Modifier.width(IntrinsicSize.Max),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Every tab is the same height whether or not it carries a close button, otherwise the
        // 48.dp icon would make the closable tabs taller and knock "Main" out of line.
        Row(
            Modifier
                .height(TabHeight)
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = if (onClose == null) 12.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = accent)
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(
                        CloseIcon,
                        contentDescription = "Remove $text",
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
    }
}

/** The settings that are not per-layer. */
@Composable
private fun MainSettings(
    settings: SampleSettings,
    viewModel: SampleViewModel,
    onPickButtonColor: () -> Unit,
) {
    TwoColumns(
        first = {
            SettingsSpinner(
                label = "Effect",
                options = NimbusEffect.entries,
                selected = settings.effect,
                optionLabel = { it.name },
                onSelect = { value -> viewModel.update { it.copy(effect = value) } },
                modifier = it,
            )
        },
        second = {
            SettingsSpinner(
                label = "Shape",
                options = ShapeOption.entries,
                selected = settings.shape,
                optionLabel = { it.label },
                onSelect = { value -> viewModel.update { it.copy(shape = value) } },
                modifier = it,
            )
        },
    )
    TwoColumns(
        first = {
            SettingsFloatField(
                label = "Collar",
                value = settings.collarDp,
                suffix = "dp",
                onChange = { value -> viewModel.update { it.copy(collarDp = value) } },
                modifier = it,
            )
        },
        second = {
            SettingsColorField(
                label = "Button",
                color = settings.buttonColor,
                onClick = onPickButtonColor,
                modifier = it,
            )
        },
    )
    // The corner radius only means anything for the rounded shape, so it gets its own row rather
    // than holding a column hostage in every other one.
    if (settings.shape == ShapeOption.ROUNDED) {
        TwoColumns(
            first = {
                SettingsFloatField(
                    label = "Corner radius",
                    value = settings.cornerRadiusDp,
                    suffix = "dp",
                    onChange = { value -> viewModel.update { it.copy(cornerRadiusDp = value) } },
                    modifier = it,
                )
            },
            second = { Spacer(it) },
        )
    }
    TwoColumns(
        first = {
            SettingsSpinner(
                label = "Count easing",
                options = EasingOption.entries,
                selected = settings.countEasing,
                optionLabel = { it.label },
                onSelect = { value -> viewModel.update { it.copy(countEasing = value) } },
                modifier = it,
            )
        },
        second = {
            SettingsSpinner(
                label = "Rotation easing",
                options = EasingOption.entries,
                selected = settings.rotationEasing,
                optionLabel = { it.label },
                onSelect = { value -> viewModel.update { it.copy(rotationEasing = value) } },
                modifier = it,
            )
        },
    )
    TwoColumns(
        first = {
            SettingsIntField(
                label = "Activation",
                value = settings.activationDurationMs,
                suffix = "ms",
                range = 0..10_000,
                onChange = { value -> viewModel.update { it.copy(activationDurationMs = value) } },
                modifier = it,
            )
        },
        second = {
            SettingsSwitch(
                label = "Active",
                checked = settings.active,
                onChange = { value -> viewModel.update { it.copy(active = value) } },
                modifier = it,
            )
        },
    )
    SettingsSlider(
        label = "Intensity",
        value = settings.effectIntensity,
        range = 0f..1f,
        onChange = { value -> viewModel.update { it.copy(effectIntensity = value) } },
    )
    SettingsSlider(
        label = "Sharpness",
        value = settings.sharpness,
        range = 0f..1f,
        onChange = { value -> viewModel.update { it.copy(sharpness = value) } },
    )
    TextButton(onClick = viewModel::resetToDefaults, modifier = Modifier.padding(top = 8.dp)) {
        Text("Reset to defaults")
    }
}

/** All thirteen knobs of a single [LayerSettings]. */
@Composable
private fun LayerSettings(
    layer: LayerSettings,
    onPickColor: () -> Unit,
    onChange: ((LayerSettings) -> LayerSettings) -> Unit,
) {
    TwoColumns(
        first = {
            SettingsColorField(label = "Color", color = layer.color, onClick = onPickColor, modifier = it)
        },
        second = {
            SettingsSpinner(
                label = "Motion",
                options = NimbusMotion.entries,
                selected = layer.motionMode,
                optionLabel = { mode -> mode.name },
                onSelect = { value -> onChange { l -> l.copy(motionMode = value) } },
                modifier = it,
            )
        },
    )
    TwoColumns(
        first = {
            SettingsIntField(
                label = "Min spikes",
                value = layer.minSpikesCount,
                range = 0..20,
                // Keep the range sane: min can never exceed max.
                onChange = { value -> onChange { l -> l.copy(minSpikesCount = value.coerceAtMost(l.maxSpikesCount)) } },
                modifier = it,
            )
        },
        second = {
            SettingsIntField(
                label = "Max spikes",
                value = layer.maxSpikesCount,
                range = 1..20,
                onChange = { value ->
                    onChange { l -> l.copy(maxSpikesCount = value, minSpikesCount = l.minSpikesCount.coerceAtMost(value)) }
                },
                modifier = it,
            )
        },
    )
    SettingsSlider(
        label = "Peak height",
        value = layer.maxPeakHeight,
        range = 0f..1f,
        onChange = { value -> onChange { it.copy(maxPeakHeight = value) } },
    )
    SettingsSlider(
        label = "Alpha",
        value = layer.alpha,
        range = 0f..1f,
        onChange = { value -> onChange { it.copy(alpha = value) } },
    )
    SettingsSlider(
        label = "Spawn speed",
        value = layer.spawnSpeed,
        range = 0f..1f,
        onChange = { value -> onChange { it.copy(spawnSpeed = value) } },
    )
    SettingsSlider(
        label = "Size speed",
        value = layer.sizeChangeSpeed,
        range = 0f..5f,
        onChange = { value -> onChange { it.copy(sizeChangeSpeed = value) } },
    )
    SettingsSlider(
        label = "Rotation speed",
        value = layer.rotationSpeed,
        range = -2f..2f,
        onChange = { value -> onChange { it.copy(rotationSpeed = value) } },
    )
    SettingsSlider(
        label = "Wobble amount",
        value = layer.wobbleAmount,
        range = 0f..1f,
        onChange = { value -> onChange { it.copy(wobbleAmount = value) } },
    )
    SettingsSlider(
        label = "Wobble speed",
        value = layer.wobbleSpeed,
        range = 0f..3f,
        onChange = { value -> onChange { it.copy(wobbleSpeed = value) } },
    )
    SettingsSlider(
        label = "Jitter",
        value = layer.jitter,
        range = 0f..1f,
        onChange = { value -> onChange { it.copy(jitter = value) } },
    )
    SettingsSlider(
        label = "Width factor",
        value = layer.widthFactor,
        range = 0.2f..3f,
        onChange = { value -> onChange { it.copy(widthFactor = value) } },
    )
}

/** Two equal columns; each slot is handed the weight modifier it must apply. */
@Composable
private fun TwoColumns(
    first: @Composable RowScope.(Modifier) -> Unit,
    second: @Composable RowScope.(Modifier) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RowGap)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }
}
