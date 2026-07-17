package com.onthecrow.cmp_animation_playground.sample

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the tweakable settings and writes every change straight back to [store], so the sample comes
 * back exactly as it was left. Persisting synchronously is fine here: it is one small JSON string,
 * and edits only ever come from a human dragging a slider.
 */
class SampleViewModel(
    private val store: SettingsStore = SettingsStore(),
) : ViewModel() {

    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<SampleSettings> = _settings.asStateFlow()

    fun update(transform: (SampleSettings) -> SampleSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        store.save(updated)
    }

    fun updateLayer(index: Int, transform: (LayerSettings) -> LayerSettings) = update { current ->
        if (index !in current.layers.indices) return@update current
        current.copy(layers = current.layers.toMutableList().apply { this[index] = transform(this[index]) })
    }

    fun addLayer() = update { it.copy(layers = it.layers + SampleSettings.newLayer()) }

    fun removeLayer(index: Int) = update { current ->
        if (index !in current.layers.indices) return@update current
        current.copy(layers = current.layers.toMutableList().apply { removeAt(index) })
    }

    fun toggleActive() = update { it.copy(active = !it.active) }

    fun resetToDefaults() {
        store.clear()
        _settings.value = SampleSettings()
    }
}
