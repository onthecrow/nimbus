package com.onthecrow.nimbus.sample

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberKotlinFileSharer(): KotlinFileSharer = remember {
    KotlinFileSharer { fileName, content ->
        val dir = NSTemporaryDirectory()
        val name = uniqueFileName(fileName) { NSFileManager.defaultManager.fileExistsAtPath(dir + it) }
        val path = dir + name
        (content as NSString).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)

        val url = NSURL.fileURLWithPath(path)
        val activity = UIActivityViewController(activityItems = listOf(url), applicationActivities = null)

        // Present from the top-most controller so it works even if something else is already shown.
        // (iPad would also need popoverPresentationController.sourceView; the sample targets iPhone.)
        var top = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (top?.presentedViewController != null) top = top.presentedViewController
        top?.presentViewController(activity, animated = true, completion = null)
    }
}
