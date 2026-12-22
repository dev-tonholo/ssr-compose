package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals

internal const val REPLACEMENT_SCREEN = "receipt"
private const val SIDE = ROOT_SIDE_DP

class SsrScreenViewportReplacedScreenTest {
    @Test
    fun `given a new screen in the same place and space, when shown, then it opens with that space`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        runControlledScene(
            content = { screen.Content(modifier = Modifier.height(height = OLD_HEIGHT_DP.dp)) },
        ) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            screen.screenName = REPLACEMENT_SCREEN
            awaitControlled(scene = scene) { screen.replacementOpenedViewports().isNotEmpty() }
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = SIDE, height = OLD_HEIGHT_DP.toFloat())),
            actual = screen.replacementOpenedViewports(),
        )
    }

    @Test
    fun `given a new screen in the same place and a problem, when it loads, then it opens with the loading room`() {
        // Arrange
        val screen = ViewportScreenUnderTest(problem = ShortProblem)

        // Act
        runControlledScene(content = { MinHeightHost(screen = screen) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            showUnavailable(scene = scene, screen = screen)
            screen.screenName = REPLACEMENT_SCREEN
            check(awaitControlled(scene = scene) { screen.replacementOpenedViewports().isNotEmpty() }) {
                "The new screen never opened"
            }
        }

        // Assert
        assertEquals(expected = listOf(LOADING_ROOM), actual = screen.replacementOpenedViewports())
    }
}
