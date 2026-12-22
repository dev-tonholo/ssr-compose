package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.SessionTiming
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.TestScope

private const val PANE_DP = 300
private const val QUIET_MS = 150L
private const val FRAME_MS = 16L
private const val NEW_PANE_DP = 220
private val SHRINKING_PANE_DP = listOf(290, 270, 250, 230, NEW_PANE_DP)
private val CLOSING_PANE_DP = listOf(200, 100, 40, 8, 0)

class SsrScreenLiveRoomTest {
    @Test
    fun `given a document smaller than its room, when it shows, then its size is never sent`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var paneHeight by mutableStateOf(value = PANE_DP)

        // Act
        runControlledScene(content = { Pane(screen = screen, height = paneHeight) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            showDocument(scene = scene, screen = screen, document = SHORT_DOCUMENT)
            stayQuiet(scene = scene)
            paneHeight = NEW_PANE_DP
            awaitRoom(scene = scene, screen = screen, height = NEW_PANE_DP)
        }

        // Assert
        assertEquals(expected = listOf(room(height = NEW_PANE_DP)), actual = screen.sentViewports())
    }

    @Test
    fun `given an open screen, when its room changes over many frames, then only the last room is sent`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var paneHeight by mutableStateOf(value = PANE_DP)

        // Act
        runControlledScene(content = { Pane(screen = screen, height = paneHeight) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            showDocument(scene = scene, screen = screen, document = SHORT_DOCUMENT)
            SHRINKING_PANE_DP.forEach { height ->
                paneHeight = height
                nextFrame(scene = scene)
            }
            awaitRoom(scene = scene, screen = screen, height = NEW_PANE_DP)
        }

        // Assert
        assertEquals(expected = listOf(room(height = NEW_PANE_DP)), actual = screen.sentViewports())
    }

    @Test
    fun `given an open screen, when its pane closes, stays at 0 and reopens as it was, then nothing is sent`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var paneHeight by mutableStateOf(value = PANE_DP)

        // Act
        runControlledScene(content = { Pane(screen = screen, height = paneHeight) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            showDocument(scene = scene, screen = screen, document = SHORT_DOCUMENT)
            CLOSING_PANE_DP.forEach { height ->
                paneHeight = height
                nextFrame(scene = scene)
            }
            stayQuiet(scene = scene)
            paneHeight = PANE_DP
            stayQuiet(scene = scene)
            paneHeight = NEW_PANE_DP
            awaitRoom(scene = scene, screen = screen, height = NEW_PANE_DP)
        }

        // Assert
        assertEquals(expected = listOf(room(height = NEW_PANE_DP)), actual = screen.sentViewports())
    }

    @Test
    fun `given a problem, when a document replaces it in a new room, then that room is sent`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var paneHeight by mutableStateOf(value = PANE_DP)

        // Act
        runControlledScene(content = { Pane(screen = screen, height = paneHeight) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            showUnavailable(scene = scene, screen = screen)
            paneHeight = NEW_PANE_DP
            stayQuiet(scene = scene)
            showDocument(scene = scene, screen = screen, document = SHORT_DOCUMENT)
            awaitRoom(scene = scene, screen = screen, height = NEW_PANE_DP)
        }

        // Assert
        assertEquals(expected = listOf(room(height = NEW_PANE_DP)), actual = screen.sentViewports())
    }
}

context(_: SessionTiming)
@Composable
private fun Pane(screen: ViewportScreenUnderTest, height: Int) {
    Box(modifier = Modifier.width(width = PARENT_WIDTH_DP.dp).height(height = height.dp)) {
        screen.Content()
    }
}

private fun room(height: Int) = Viewport(width = PARENT_WIDTH_DP.toFloat(), height = height.toFloat())

private fun TestScope.nextFrame(scene: ImageComposeScene) {
    drawAndRun(scene = scene)
    testScheduler.advanceTimeBy(delayTimeMillis = FRAME_MS)
}

private fun TestScope.stayQuiet(scene: ImageComposeScene) {
    drawAndRun(scene = scene)
    testScheduler.advanceTimeBy(delayTimeMillis = QUIET_MS)
    drawAndRun(scene = scene)
}

private suspend fun TestScope.awaitRoom(scene: ImageComposeScene, screen: ViewportScreenUnderTest, height: Int) {
    stayQuiet(scene = scene)
    awaitControlled(scene = scene) { screen.sentViewports().lastOrNull() == room(height = height) }
}
