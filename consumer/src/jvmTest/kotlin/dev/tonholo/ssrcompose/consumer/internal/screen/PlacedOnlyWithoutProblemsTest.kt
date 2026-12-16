package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.read.ComponentCall
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.data.DataValue
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BOX_SIDE_DP = 10
private const val INITIAL_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val COMPONENT_ID = 2
private const val COMPONENT_NAME = "card"
private const val LABEL = "label"
private const val INITIAL_LABEL = "initial"
private const val UPDATED_LABEL = "updated"
private const val SINGLE_PLACEMENT = 1

class PlacedOnlyWithoutProblemsTest {
    @Test
    fun `given a failing document, when applied changes to a healthy document, then child is placed`() {
        // Arrange
        val problems = PlacedProblems()
        problems.reporterFor(id = COMPONENT_ID).report(
            call = ComponentCall(name = COMPONENT_NAME, values = mapOf(LABEL to DataValue.Text(value = INITIAL_LABEL))),
        )
        val firstApplied = shownFrame(
            revision = INITIAL_REVISION,
            document = documentOf(
                componentNode(
                    id = COMPONENT_ID,
                    name = COMPONENT_NAME,
                    values = mapOf(LABEL to DataValue.Text(value = INITIAL_LABEL)),
                ),
            ),
        ).applied
        val secondApplied = shownFrame(
            revision = SECOND_REVISION,
            document = documentOf(
                componentNode(
                    id = COMPONENT_ID,
                    name = COMPONENT_NAME,
                    values = mapOf(LABEL to DataValue.Text(value = UPDATED_LABEL)),
                ),
            ),
            held = firstApplied,
        ).applied
        val applied = mutableStateOf(value = firstApplied)
        var placements = 0

        // Act
        withDesktopScene { scene ->
            scene.setContent {
                Box(
                    modifier = Modifier
                        .placedOnlyWithoutProblems(problems = problems, applied = applied.value)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints = constraints)
                            layout(width = placeable.width, height = placeable.height) {
                                placements += 1
                                placeable.place(x = 0, y = 0)
                            }
                        }
                        .size(BOX_SIDE_DP.dp),
                )
            }
            scene.render().close()
            assertEquals(expected = 0, actual = placements)

            applied.value = secondApplied
            scene.render().close()
        }

        // Assert
        assertEquals(expected = SINGLE_PLACEMENT, actual = placements)
    }

    @Test
    fun `given a rendered node, when a problem is reported in snapshot state, then placement hides child`() {
        // Arrange
        val problems = PlacedProblems()
        val applied = shownFrame(
            revision = INITIAL_REVISION,
            document = documentOf(
                componentNode(
                    id = COMPONENT_ID,
                    name = COMPONENT_NAME,
                    values = mapOf(LABEL to DataValue.Text(value = INITIAL_LABEL)),
                ),
            ),
        ).applied
        var placed = false

        // Act
        withDesktopScene { scene ->
            scene.setContent {
                Box(
                    modifier = Modifier
                        .placedOnlyWithoutProblems(problems = problems, applied = applied)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints = constraints)
                            layout(width = placeable.width, height = placeable.height) {
                                placed = true
                                placeable.place(x = 0, y = 0)
                            }
                        }
                        .size(BOX_SIDE_DP.dp),
                )
            }
            scene.render().close()
            assertEquals(expected = true, actual = placed)

            placed = false
            problems.reporterFor(id = COMPONENT_ID).report(
                call = ComponentCall(
                    name = COMPONENT_NAME,
                    values = mapOf(LABEL to DataValue.Text(value = INITIAL_LABEL)),
                ),
            )
            scene.render().close()
        }

        // Assert
        assertEquals(expected = false, actual = placed)
    }
}
