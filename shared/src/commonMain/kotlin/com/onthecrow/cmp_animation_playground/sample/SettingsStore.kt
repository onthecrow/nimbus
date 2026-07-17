package com.onthecrow.cmp_animation_playground.sample

import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json

/**
 * Persists [SampleSettings] across restarts as a single JSON blob.
 *
 * `multiplatform-settings` gives us platform storage without any wiring — SharedPreferences on
 * Android, NSUserDefaults on iOS — and one JSON string keeps the schema in one place instead of
 * spreading a few dozen primitive keys across the store.
 */
class SettingsStore(private val settings: Settings = Settings()) {

    private val json = Json {
        // Reading back a blob written by an older build must not throw: unknown keys are skipped and
        // missing ones fall back to their defaults.
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): SampleSettings {
        val raw = settings.getStringOrNull(KEY) ?: return SampleSettings()
        return runCatching { json.decodeFromString<SampleSettings>(raw) }.getOrElse { SampleSettings() }
    }

    fun save(value: SampleSettings) {
        settings.putString(KEY, json.encodeToString(value))
    }

    fun clear() {
        settings.remove(KEY)
    }

    private companion object {
        const val KEY = "nimbus_sample_settings"
    }
}
