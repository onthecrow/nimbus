package com.onthecrow.cmp_animation_playground.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Fixed widths keep every slider's track starting and ending on the same two vertical lines. */
private val SliderLabelWidth = 104.dp
private val SliderValueWidth = 44.dp

/** Height of a compact control row, matching an OutlinedTextField so columns line up. */
private val FieldHeight = 56.dp

/**
 * Label, track and value on ONE line. A slider stacked under its own label eats twice the height
 * for no extra information.
 */
@Composable
fun SettingsSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueText: String = formatFloat(value),
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            modifier = Modifier.width(SliderLabelWidth),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f),
        )
        Text(
            valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(SliderValueWidth),
        )
    }
}

/**
 * A dropdown — the sample's "spinner". Its floating label is the only hint for what the value means,
 * so there is no separate heading above it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SettingsSpinner(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            label = { Text(label, style = MaterialTheme.typography.bodySmall) },
            textStyle = LocalTextStyle.current.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * Text entry for a whole number — counts and durations are typed, not dragged.
 *
 * The field keeps its own text so that a half-finished entry ("" while backspacing) is not fought
 * over by the state above. It only re-reads [value] when that value no longer matches what is
 * typed, which is what keeps the caret from jumping while you type.
 */
@Composable
fun SettingsIntField(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    range: IntRange? = null,
    suffix: String? = null,
) {
    var text by remember { mutableStateOf(value.toString()) }
    LaunchedEffect(value) {
        if (text.toIntOrNull() != value) text = value.toString()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input.filter { it.isDigit() || it == '-' }
            text.toIntOrNull()?.let { parsed -> onChange(range?.let { parsed.coerceIn(it.first, it.last) } ?: parsed) }
        },
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        suffix = suffix?.let { { Text(it, style = MaterialTheme.typography.labelSmall) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier,
    )
}

/** Text entry for a decimal number, used for the dp values. */
@Composable
fun SettingsFloatField(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
) {
    var text by remember { mutableStateOf(formatFloat(value)) }
    LaunchedEffect(value) {
        if (text.toFloatOrNull() != value) text = formatFloat(value)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input.filter { it.isDigit() || it == '.' || it == '-' }
            text.toFloatOrNull()?.let(onChange)
        },
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        suffix = suffix?.let { { Text(it, style = MaterialTheme.typography.labelSmall) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier,
    )
}

/**
 * On/off in a single column, as tall as the fields beside it. No outline: a switch already reads as
 * a control on its own.
 */
@Composable
fun SettingsSwitch(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.height(FieldHeight).padding(start = 4.dp, end = 4.dp),
        // The gap is not decorative: SpaceBetween only has room to work because the column hands
        // this row a width, and the label must not end up glued to the thumb.
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * A colour, shown exactly like the text fields around it — same outline, same floating label — with
 * the swatch as its trailing icon. Tapping anywhere on it opens the picker.
 *
 * It is a real (disabled) OutlinedTextField rather than a hand-drawn box, because that is the only
 * way to get M3's notched-outline label for free and stay consistent with the neighbouring fields.
 * `enabled = false` keeps it from taking focus or raising a keyboard; the colours are restated so it
 * does not look greyed out, and a transparent overlay takes the click.
 */
@Composable
fun SettingsColorField(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        OutlinedTextField(
            value = color.toHexLabel(),
            onValueChange = {},
            enabled = false,
            readOnly = true,
            label = { Text(label, style = MaterialTheme.typography.bodySmall) },
            singleLine = true,
            trailingIcon = {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clickable(onClick = onClick))
    }
}

/** Section heading; kept only where nothing else names the group. */
@Composable
fun SettingsSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

/**
 * Two decimal places. The sign is taken off before splitting the number: integer division truncates
 * towards zero, so a value like -0.15 would otherwise come out as "0.15" and hide the direction a
 * negative rotation speed encodes.
 */
fun formatFloat(value: Float): String {
    val scaled = (value * 100f).roundToInt()
    val sign = if (scaled < 0) "-" else ""
    val magnitude = if (scaled < 0) -scaled else scaled
    return sign + (magnitude / 100) + "." + (magnitude % 100).toString().padStart(2, '0')
}

/** "#RRGGBB", to label a swatch with something copy-pasteable. */
private fun Color.toHexLabel(): String {
    val rgb = toArgb() and 0xFFFFFF
    return "#" + rgb.toString(16).padStart(6, '0').uppercase()
}
