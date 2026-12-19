package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

private const val CONTAINER_WIDTH_DP = 200f
private const val CONTAINER_HEIGHT_DP = 120f
private const val FIRST_ID = 1
private const val SECOND_ID = 2
private const val FIRST_X_DP = 10f
private const val FIRST_Y_DP = 20f
private const val SECOND_X_DP = 50f
private const val SECOND_Y_DP = 70f
private const val NODE_WIDTH_DP = 40f
private const val NODE_HEIGHT_DP = 30f
private const val CHILD_SIZE_DP = 12

class PlacedNodesTest {
    @Test
    fun `given PlacedNodes with multiple nodes, when composed, then each composes in order`() {
        // Arrange
        val nodes = listOf(
            DocumentNode.Box(
                id = FIRST_ID,
                x = FIRST_X_DP,
                y = FIRST_Y_DP,
                width = NODE_WIDTH_DP,
                height = NODE_HEIGHT_DP,
                children = emptyList(),
            ),
            DocumentNode.Box(
                id = SECOND_ID,
                x = SECOND_X_DP,
                y = SECOND_Y_DP,
                width = NODE_WIDTH_DP,
                height = NODE_HEIGHT_DP,
                children = emptyList(),
            ),
        )
        val composedOrder = mutableListOf<Int>()

        // Act
        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(
                    nodes = nodes,
                    width = CONTAINER_WIDTH_DP,
                    height = CONTAINER_HEIGHT_DP,
                    drawing = object : NodeDrawing {
                        @Composable
                        override fun Draw(node: DocumentNode) {
                            composedOrder += node.id
                            NodeBox {
                                Box(modifier = Modifier.size(size = CHILD_SIZE_DP.dp))
                            }
                        }
                    },
                )
            }
            scene.render().close()
        }

        // Assert
        assertEquals(expected = listOf(FIRST_ID, SECOND_ID), actual = composedOrder)
    }

    @Test
    fun `given PlacedNodes with multiple nodes, when laid out, then each places at its node coordinates`() {
        // Arrange
        val nodes = listOf(
            DocumentNode.Box(
                id = FIRST_ID,
                x = FIRST_X_DP,
                y = FIRST_Y_DP,
                width = NODE_WIDTH_DP,
                height = NODE_HEIGHT_DP,
                children = emptyList(),
            ),
            DocumentNode.Box(
                id = SECOND_ID,
                x = SECOND_X_DP,
                y = SECOND_Y_DP,
                width = NODE_WIDTH_DP,
                height = NODE_HEIGHT_DP,
                children = emptyList(),
            ),
        )
        val placedPositions = mutableMapOf<Int, IntOffset>()

        // Act
        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(
                    nodes = nodes,
                    width = CONTAINER_WIDTH_DP,
                    height = CONTAINER_HEIGHT_DP,
                    drawing = object : NodeDrawing {
                        @Composable
                        override fun Draw(node: DocumentNode) {
                            NodeBox(
                                modifier = Modifier.onGloballyPositioned { coordinates ->
                                    val position = coordinates.positionInRoot()
                                    placedPositions[node.id] = IntOffset(
                                        x = position.x.roundToInt(),
                                        y = position.y.roundToInt(),
                                    )
                                },
                            ) {
                                Box(modifier = Modifier.size(size = CHILD_SIZE_DP.dp))
                            }
                        }
                    },
                )
            }
            scene.render().close()
        }

        // Assert
        assertEquals(
            expected = mapOf(
                FIRST_ID to IntOffset(x = FIRST_X_DP.roundToInt(), y = FIRST_Y_DP.roundToInt()),
                SECOND_ID to IntOffset(x = SECOND_X_DP.roundToInt(), y = SECOND_Y_DP.roundToInt()),
            ),
            actual = placedPositions,
        )
    }

    @Test
    fun `given NodeBox with multiple children, when laid out, then every child is placed at origin`() {
        // Arrange
        val positions = mutableMapOf<Int, IntOffset>()

        // Act
        withDesktopScene { scene ->
            scene.setContent {
                NodeBox {
                    Box(
                        modifier = Modifier
                            .size(size = CHILD_SIZE_DP.dp)
                            .onGloballyPositioned { coordinates ->
                                val position = coordinates.positionInRoot()
                                positions[FIRST_ID] = IntOffset(
                                    x = position.x.roundToInt(),
                                    y = position.y.roundToInt(),
                                )
                            },
                    )
                    Box(
                        modifier = Modifier
                            .size(size = CHILD_SIZE_DP.dp)
                            .onGloballyPositioned { coordinates ->
                                val position = coordinates.positionInRoot()
                                positions[SECOND_ID] = IntOffset(
                                    x = position.x.roundToInt(),
                                    y = position.y.roundToInt(),
                                )
                            },
                    )
                }
            }
            scene.render().close()
        }

        // Assert
        assertEquals(
            expected = mapOf(FIRST_ID to IntOffset.Zero, SECOND_ID to IntOffset.Zero),
            actual = positions,
        )
    }
}
