package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals

private const val OPENS_AFTER_ONE_RETRY = 2

class SsrScreenViewportCollapsedPaneTest {
    @Test
    fun `given a pane that collapses while a problem shows, when retried, then it opens with the last usable room`() {
        // Arrange
        val screen = ViewportScreenUnderTest(problem = ShortProblem)
        var paneHeight by mutableStateOf(value = OLD_HEIGHT_DP.dp)

        // Act
        runControlledScene(
            content = { MinHeightHost(screen = screen, pane = Modifier.height(height = paneHeight)) },
        ) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            retryAfterUnavailable(scene = scene, screen = screen) { paneHeight = 0.dp }
        }

        // Assert
        val lastUsable = Viewport(width = PARENT_WIDTH_DP.toFloat(), height = OLD_HEIGHT_DP.toFloat())
        assertEquals(expected = List(size = OPENS_AFTER_ONE_RETRY) { lastUsable }, actual = screen.openedViewports())
    }
}
