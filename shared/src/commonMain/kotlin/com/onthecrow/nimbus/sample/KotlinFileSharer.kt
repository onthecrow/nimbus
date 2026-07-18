package com.onthecrow.nimbus.sample

import androidx.compose.runtime.Composable

/** Writes generated text to a temp file and hands it to the system share sheet. */
fun interface KotlinFileSharer {
    /**
     * Writes [content] to a file named [fileName] in a temporary directory and opens the OS share
     * dialog for it. On a name clash a number is appended (`NimbusButton1.kt`), so an earlier export
     * is never overwritten while its share is still in flight.
     */
    fun share(fileName: String, content: String)
}

/** Provides the platform sharer. It is @Composable because Android needs the ambient Context. */
@Composable
expect fun rememberKotlinFileSharer(): KotlinFileSharer

/**
 * First free name given an [exists] check: `NimbusButton.kt`, then `NimbusButton1.kt`, `2`… The
 * number goes before the extension, not after it, so the file stays a `.kt`.
 */
internal fun uniqueFileName(fileName: String, exists: (String) -> Boolean): String {
    if (!exists(fileName)) return fileName
    val dot = fileName.lastIndexOf('.')
    val base = if (dot > 0) fileName.substring(0, dot) else fileName
    val ext = if (dot > 0) fileName.substring(dot) else ""
    var i = 1
    while (exists("$base$i$ext")) i++
    return "$base$i$ext"
}
