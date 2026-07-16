package com.onthecrow.nimbus

/**
 * На Skia-таргетах (iOS, Desktop, Web) runtime-шейдер доступен всегда, поэтому GL-фолбэк
 * не нужен — этот путь никогда не используется.
 */
internal actual fun createNimbusGlRenderer(): NimbusGlRenderer? = null
