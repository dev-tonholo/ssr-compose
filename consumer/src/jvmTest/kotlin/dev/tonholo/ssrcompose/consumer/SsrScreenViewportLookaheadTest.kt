package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.approachLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.SessionTiming
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SIDE = ROOT_SIDE_DP
private const val APPROACH_HEIGHT_DP = 250
private const val NOT_SAMPLED = -1

class SsrScreenViewportLookaheadTest {
    @Test
    fun `given a layout pass ahead of the real one, when the real space grows, then it connects only then`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var height by mutableStateOf(value = 0.dp)
        var connectionsWithoutRealSpace = NOT_SAMPLED
        val content: @Composable SessionTiming.() -> Unit = {
            ApproachingHeight(height = height) { screen.Content(modifier = it) }
        }

        // Act
        runControlledScene(content = content) { scene ->
            scene.render().close()
            testScheduler.runCurrent()
            connectionsWithoutRealSpace = screen.connectionsOpened
            height = APPROACH_HEIGHT_DP.dp
            Snapshot.sendApplyNotifications()
            check(awaitControlled(scene = scene) { screen.openedViewports().isNotEmpty() }) {
                "The screen never opened"
            }
        }

        // Assert
        assertEquals(expected = 0, actual = connectionsWithoutRealSpace)
        assertEquals(
            expected = listOf(Viewport(width = SIDE, height = APPROACH_HEIGHT_DP.toFloat())),
            actual = screen.openedViewports(),
        )
    }
}

@Composable
private fun ApproachingHeight(height: Dp, content: @Composable (Modifier) -> Unit) {
    LookaheadScope {
        content(
            Modifier.approachLayout(isMeasurementApproachInProgress = { true }) { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints = Constraints.fixed(width = constraints.maxWidth, height = height.roundToPx()),
                )
                layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
            },
        )
    }
}
