package com.onthecrow.nimbus.sample.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.onthecrow.nimbus.sample.App

/**
 * Desktop entry point for the sample.
 *
 * Worth knowing what this exercises: on Desktop, Compose renders through Skia, so this runs the very
 * same `AgslShader.skiko.kt` that iOS and the web targets use. It is the quickest way to see the
 * Skia branch of the effect without an iOS device or Xcode.
 */
fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Nimbus",
        // Phone-ish proportions: the sample's layout is a button on top and a settings panel filling
        // the rest, which needs height far more than width.
        state = rememberWindowState(width = 420.dp, height = 900.dp),
    ) {
        App()
    }
}
