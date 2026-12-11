package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

private const val BOX_SIDE_DP = 10

class CompletingOnDrawTest {
    @Test
    fun `given a composed box that was not rendered yet, when nothing draws, then it is not drawn`() {
        // Arrange
        val drawn = CompletableDeferred<Unit>()

        // Act
        withDesktopScene { scene ->
            scene.setContent { Box(modifier = Modifier.size(BOX_SIDE_DP.dp).completingOnDraw(drawn = drawn)) }
        }

        // Assert
        assertFalse(actual = drawn.isCompleted)
    }

    @Test
    fun `given a composed box, when the scene renders it, then it is drawn`() {
        // Arrange
        val drawn = CompletableDeferred<Unit>()

        // Act
        withDesktopScene { scene ->
            scene.setContent { Box(modifier = Modifier.size(BOX_SIDE_DP.dp).completingOnDraw(drawn = drawn)) }
            scene.render()
        }

        // Assert
        assertTrue(actual = drawn.isCompleted)
    }
}
