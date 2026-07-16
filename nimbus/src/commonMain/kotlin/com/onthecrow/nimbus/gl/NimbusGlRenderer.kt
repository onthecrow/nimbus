package com.onthecrow.nimbus.gl

import androidx.compose.ui.graphics.ImageBitmap

/**
 * A platform backend used when no runtime shader is available (Android below API 33).
 *
 * It renders the effect off-screen and returns the result, which the modifier then draws in the
 * very same draw pass. That is what keeps the public API unchanged and still lets the effect
 * spill outside the node's bounds.
 */
internal interface NimbusGlRenderer {
    /** Renders one frame, or returns null if it could not — the caller then falls back to Canvas. */
    fun render(frame: NimbusFrame): ImageBitmap?

    fun dispose()
}

/** Creates the GL backend if this platform has one, otherwise null (the Canvas fallback is used). */
internal expect fun createNimbusGlRenderer(): NimbusGlRenderer?
