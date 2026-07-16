package com.onthecrow.nimbus.gl

/**
 * iOS, Desktop and Web always have a runtime shader through Skia, so they never need the GL
 * fallback and this path is never taken.
 */
internal actual fun createNimbusGlRenderer(): NimbusGlRenderer? = null
