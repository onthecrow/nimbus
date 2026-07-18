package com.onthecrow.nimbus.sample

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

@Composable
actual fun rememberKotlinFileSharer(): KotlinFileSharer {
    // In setContent this is the Activity, which is what startActivity and the file provider need.
    val context = LocalContext.current
    return remember(context) {
        KotlinFileSharer { fileName, content ->
            // cacheDir is the app's private temp; the "shared" subfolder matches file_paths.xml.
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val name = uniqueFileName(fileName) { File(dir, it).exists() }
            val file = File(dir, name).apply { writeText(content) }

            // A file:// URI would throw FileUriExposedException on API 24+, so hand out a content://
            // URI from our FileProvider (declared in the app manifest) and grant read on it.
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Share $name"))
        }
    }
}
