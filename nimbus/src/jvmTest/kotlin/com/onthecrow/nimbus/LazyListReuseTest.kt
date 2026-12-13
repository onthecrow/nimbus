package com.onthecrow.nimbus

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A lazy list hands a node from item to item as it scrolls: the node is reset and attached with the item it
 * leaves, and only then updated with the one it goes to. That hand-over is not a change of `active` anyone saw:
 * the item shows at once as it is, glowing or not, with no show or hide animation.
 */
@OptIn(ExperimentalTestApi::class)
class LazyListReuseTest {

    private val layers = listOf(NimbusLayer(Color.Red, maxPeakHeight = 0.2f, alpha = 1f))

    /** A hundred boxes on black, five on screen at a time; only [active] glows. */
    private fun ComposeUiTest.showList(state: LazyListState, active: Int) = showList(state) { active }

    private fun ComposeUiTest.showList(state: LazyListState, active: () -> Int) {
        mainClock.autoAdvance = false
        setContent {
            LazyColumn(state = state, modifier = Modifier.size(300.dp, 600.dp).background(Color.Black)) {
                items(100) { index ->
                    Box(
                        Modifier.padding(20.dp).fillMaxWidth().height(80.dp)
                            .nimbus(active = index == active(), layers = layers, activationSpec = tween(700)),
                    )
                }
            }
        }
        mainClock.advanceTimeByFrame()
    }

    /**
     * Scrolls in the measure pass right away and draws the frame after it. The items a scroll brings take the
     * nodes of those an earlier one took away: the list composes the new ones before it lets go of the old.
     */
    private fun ComposeUiTest.scrollTo(state: LazyListState, index: Int) {
        runOnIdle { runBlocking { state.scrollToItem(index) } }
        mainClock.advanceTimeByFrame()
    }

    /** How many pixels the glow lights: red ones, the boxes themselves draw nothing. */
    private fun ComposeUiTest.glowPixels(): Int {
        val pixels = onRoot().captureToImage().toPixelMap()
        var count = 0
        for (x in 0 until pixels.width) {
            for (y in 0 until pixels.height) {
                val color = pixels[x, y]
                if (color.red - color.green > 0.15f) count++
            }
        }
        return count
    }

    @Test
    fun anItemThatTakesOverAGlowingNodeDoesNotGlow() = runComposeUiTest {
        val state = LazyListState()
        showList(state, active = 0)
        assertTrue(glowPixels() > 0, "the active item glows")

        scrollTo(state, 40)
        assertEquals(0, glowPixels(), "no item on screen is active")
        scrollTo(state, 80)

        assertEquals(0, glowPixels(), "no item on screen is active, one has the node of the active one")
    }

    @Test
    fun anItemOnScreenStillFadesInWhenItBecomesActive() = runComposeUiTest {
        val state = LazyListState()
        var active by mutableIntStateOf(-1)
        showList(state) { active }
        scrollTo(state, 40)
        scrollTo(state, 80)

        active = 82
        mainClock.advanceTimeByFrame()
        val first = glowPixels()
        mainClock.advanceTimeBy(1_000)
        val settled = glowPixels()

        assertTrue(settled > 0, "the active item glows")
        assertTrue(first < settled * 0.3, "the glow fades in: $first of $settled pixels in its first frame")
    }

    @Test
    fun theActiveItemTakingOverANodeGlowsAtOnce() = runComposeUiTest {
        val state = LazyListState()
        showList(state, active = 82)
        scrollTo(state, 40)
        assertEquals(0, glowPixels(), "no item on screen is active")

        scrollTo(state, 80)
        val first = glowPixels()
        mainClock.advanceTimeBy(1_000)
        val settled = glowPixels()

        assertTrue(settled > 0, "the active item glows")
        assertTrue(first >= settled * 0.8, "the active item glows in its first frame: $first of $settled pixels")
    }
}
