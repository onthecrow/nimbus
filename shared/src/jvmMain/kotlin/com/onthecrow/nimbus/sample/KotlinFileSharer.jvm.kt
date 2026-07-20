package com.onthecrow.nimbus.sample

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * Desktop has no share sheet, so the export becomes what a desktop app is expected to do: a native
 * "Save as…" dialog, with the generated name filled in.
 *
 * [FileDialog] rather than Swing's `JFileChooser` because it is the real platform dialog — on macOS
 * that means the actual Finder save panel, with its sidebar, tags and iCloud locations.
 */
@Composable
actual fun rememberKotlinFileSharer(): KotlinFileSharer = remember {
    KotlinFileSharer { fileName, content ->
        // A parentless dialog: the sample has one window and nothing to anchor to. AWT gives the
        // dialog its own frame, which is fine — it still comes up modal and centred.
        val dialog = FileDialog(null as Frame?, "Save $fileName", FileDialog.SAVE).apply {
            // Only a suggestion: the dialog itself resolves clashes with the user's own files, and
            // the OS asks before overwriting, so uniqueFileName is not needed on this platform.
            file = fileName
            isVisible = true
        }

        // Both are null when the dialog is dismissed, which is a plain cancel, not an error.
        val dir = dialog.directory ?: return@KotlinFileSharer
        val chosen = dialog.file ?: return@KotlinFileSharer

        File(dir, chosen).writeText(content)
    }
}
