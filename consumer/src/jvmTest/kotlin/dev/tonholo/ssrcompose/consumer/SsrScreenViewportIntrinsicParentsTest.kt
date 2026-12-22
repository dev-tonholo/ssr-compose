package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.Viewport
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SIDE = ROOT_SIDE_DP
private const val SHORT_DP = 70
private const val CAPPED_PARENT_HEIGHT_DP = 250
private const val NOT_SAMPLED = -1
private val NEW_HEIGHT_ROOM = Viewport(width = SIDE, height = NEW_HEIGHT_DP.toFloat())

class SsrScreenViewportIntrinsicParentsTest {
    @Test
    fun `given a parent that asks for intrinsic sizes, when the screen opens, then the viewport is the space given`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen) {
            Column(
                modifier = Modifier.width(width = PARENT_WIDTH_DP.dp).height(intrinsicSize = IntrinsicSize.Min),
            ) {
                screen.Content(modifier = Modifier.height(height = SHORT_DP.dp))
            }
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = PARENT_WIDTH_DP.toFloat(), height = SHORT_DP.toFloat())),
            actual = opened,
        )
    }

    @Test
    fun `given an intrinsic query but no room for the screen, when shown, then it does not connect`() {
        // Arrange
        val noConnections = IntrinsicQuery.entries.associateWith { 0 }

        // Act
        val connections = IntrinsicQuery.entries.associateWith { query -> connectionsWithoutRoom(query = query) }

        // Assert
        assertEquals(expected = noConnections, actual = connections)
    }

    @Test
    fun `given a minimum or maximum height parent, when the screen loads, then it opens with the room given`() {
        // Arrange
        val sizes = listOf(IntrinsicSize.Min, IntrinsicSize.Max)

        // Act
        val opened = sizes.associateWith { size ->
            val screen = ViewportScreenUnderTest()
            openedViewports(screen = screen) {
                Box(modifier = Modifier.width(width = PARENT_WIDTH_DP.dp)) {
                    screen.Content(modifier = Modifier.height(intrinsicSize = size))
                }
            }
        }

        // Assert
        assertEquals(expected = sizes.associateWith { listOf(LOADING_ROOM) }, actual = opened)
    }

    @Test
    fun `given a parent smaller than the window, when the screen loads by height, then the parent caps it`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen) {
            Box(modifier = Modifier.height(height = CAPPED_PARENT_HEIGHT_DP.dp)) {
                screen.Content(modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min))
            }
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = SIDE, height = CAPPED_PARENT_HEIGHT_DP.toFloat())),
            actual = opened,
        )
    }

    @Test
    fun `given a minimum or maximum width parent, when the screen loads, then it opens with the room given`() {
        // Arrange
        val sizes = listOf(IntrinsicSize.Min, IntrinsicSize.Max)

        // Act
        val opened = sizes.associateWith { size ->
            val screen = ViewportScreenUnderTest()
            openedViewports(screen = screen) {
                Box(modifier = Modifier.height(height = NEW_HEIGHT_DP.dp)) {
                    screen.Content(modifier = Modifier.width(intrinsicSize = size))
                }
            }
        }

        // Assert
        assertEquals(expected = sizes.associateWith { listOf(NEW_HEIGHT_ROOM) }, actual = opened)
    }
}

private enum class IntrinsicQuery { MIN_WIDTH, MAX_WIDTH, MIN_HEIGHT, MAX_HEIGHT }

private fun connectionsWithoutRoom(query: IntrinsicQuery): Int {
    val screen = ViewportScreenUnderTest()
    var roomHeight by mutableIntStateOf(value = 0)
    var connectionsWithoutRoom = NOT_SAMPLED
    runControlledScene(
        content = { IntrinsicThenRoom(query = query, height = roomHeight) { screen.Content() } },
    ) { scene ->
        drawAndRun(scene = scene)
        connectionsWithoutRoom = screen.connectionsOpened
        roomHeight = SHORT_DP
        check(awaitControlled(scene = scene) { screen.connectionsOpened > 0 }) {
            "The screen never connected once it had room after the $query query"
        }
    }
    return connectionsWithoutRoom
}

@Composable
private fun IntrinsicThenRoom(query: IntrinsicQuery, height: Int, content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        val width = constraints.maxWidth
        val placeables = measurables.map { measurable ->
            query.askIntrinsic(measurable = measurable, constraints = constraints)
            measurable.measure(constraints = Constraints.fixed(width = width, height = height))
        }
        layout(width = width, height = height) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}

private fun IntrinsicQuery.askIntrinsic(measurable: IntrinsicMeasurable, constraints: Constraints): Int =
    when (this) {
        IntrinsicQuery.MIN_WIDTH -> measurable.minIntrinsicWidth(height = constraints.maxHeight)
        IntrinsicQuery.MAX_WIDTH -> measurable.maxIntrinsicWidth(height = constraints.maxHeight)
        IntrinsicQuery.MIN_HEIGHT -> measurable.minIntrinsicHeight(width = constraints.maxWidth)
        IntrinsicQuery.MAX_HEIGHT -> measurable.maxIntrinsicHeight(width = constraints.maxWidth)
    }
