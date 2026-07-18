package com.onthecrow.nimbus.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * Records which code paths the app actually runs at startup and while it is used, so that ART can
 * compile them ahead of time instead of interpreting them on a cold start.
 *
 * This matters more than usual here: the settings screen is dense Compose, and the effect itself
 * spins up a shader and a frame loop on first draw. Those are exactly the paths worth capturing.
 *
 * Run with: ./gradlew :baselineprofile:generateBaselineProfile
 * The device must be rooted or running an AOSP/google_apis image, and API 28 or newer.
 */
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    /**
     * Startup only, and marked for the startup profile: that one is fed to dex layout, so the
     * classes needed to show the first frame end up adjacent in the DEX instead of scattered.
     * It has to stay narrow — everything recorded here is paid for on every cold start.
     */
    @Test
    fun startup() = rule.collect(
        packageName = PACKAGE_NAME,
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait()
    }

    @Test
    fun generate() = rule.collect(packageName = PACKAGE_NAME) {
        pressHome()
        startActivityAndWait()

        // Give the first frame time to land: the effect compiles its shader on the first draw.
        device.waitForIdle()

        // Toggling the button exercises the activation animation and the shader/GL path with the
        // effect actually on, which is the state a real user spends time in.
        device.findObject(By.clickable(true))?.click()
        device.waitForIdle()

        // Scrolling the settings drags the bulk of the Compose UI through composition and layout.
        device.findObject(By.scrollable(true))?.let { list ->
            list.setGestureMargin(device.displayWidth / 5)
            repeat(2) {
                list.scroll(Direction.DOWN, 1f)
                device.waitForIdle()
            }
            list.scroll(Direction.UP, 1f)
        }
        device.waitForIdle()

        // The layer tabs swap whole pages of controls in and out — a distinct composition path.
        device.findObject(By.textStartsWith("Layer"))?.click()
        device.wait(Until.hasObject(By.textContains("spikes")), UI_TIMEOUT_MS)
        device.waitForIdle()
    }

    private companion object {
        const val PACKAGE_NAME = "com.onthecrow.nimbus.sample"
        const val UI_TIMEOUT_MS = 3_000L
    }
}
