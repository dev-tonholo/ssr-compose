package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.document.FIRST_SHOWN_REVISION
import dev.tonholo.ssrcompose.consumer.internal.document.LayoutCounts
import dev.tonholo.ssrcompose.consumer.internal.document.SECOND_SHOWN_REVISION
import dev.tonholo.ssrcompose.consumer.internal.document.counted
import dev.tonholo.ssrcompose.consumer.internal.read.ComponentCall
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.data.DataValue
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BOX_SIDE_DP = 10
private const val COMPONENT_ID = 2
private const val COMPONENT_NAME = "card"
private const val LABEL = "label"

class StableRootLayoutTest {
    @Test
    fun `given a hidden document, when the next revision has no problem, then it is placed and not measured`() {
        // Arrange
        val problems = PlacedProblems()
        val failing = componentNode(id = COMPONENT_ID, name = COMPONENT_NAME, values = values(text = "a"))
        problems.reporterFor(id = COMPONENT_ID).report(
            call = ComponentCall(name = COMPONENT_NAME, values = values(text = "a")),
        )
        val first = shownFrame(revision = FIRST_SHOWN_REVISION, document = documentOf(failing)).applied
        val second = shownFrame(
            revision = SECOND_SHOWN_REVISION,
            document = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT_NAME, values = values(text = "b"))),
            held = first,
        ).applied
        val applied = mutableStateOf(value = first)
        val counts = LayoutCounts()
        var placedWhileHidden = 0

        withDesktopScene { scene ->
            scene.setContent {
                Box(
                    modifier = Modifier
                        .placedOnlyWithoutProblems(problems = problems, applied = applied.value)
                        .then(remember { Modifier.counted(counts = counts) })
                        .size(BOX_SIDE_DP.dp),
                )
            }
            scene.render().close()
            placedWhileHidden = counts.placed
            counts.reset()

            // Act
            applied.value = second
            scene.render().close()
        }

        // Assert
        assertEquals(expected = 0, actual = placedWhileHidden)
        assertEquals(expected = 1, actual = counts.placed)
        assertEquals(expected = 0, actual = counts.measured)
    }

    @Test
    fun `given a hidden document in a lookahead scope, when a revision has no problem, then both passes place it`() {
        // Arrange
        val problems = PlacedProblems()
        problems.reporterFor(id = COMPONENT_ID).report(
            call = ComponentCall(name = COMPONENT_NAME, values = values(text = "a")),
        )
        val first = shownFrame(
            revision = FIRST_SHOWN_REVISION,
            document = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT_NAME, values = values(text = "a"))),
        ).applied
        val second = shownFrame(
            revision = SECOND_SHOWN_REVISION,
            document = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT_NAME, values = values(text = "b"))),
            held = first,
        ).applied
        val applied = mutableStateOf(value = first)
        val placedInLookahead = mutableListOf<Boolean>()
        var placedWhileHidden = emptyList<Boolean>()

        withDesktopScene { scene ->
            scene.setContent {
                LookaheadScope {
                    Box(
                        modifier = Modifier
                            .placedOnlyWithoutProblems(problems = problems, applied = applied.value)
                            .then(remember { placementRecorder(placedInLookahead = placedInLookahead) })
                            .size(BOX_SIDE_DP.dp),
                    )
                }
            }
            scene.render().close()
            placedWhileHidden = placedInLookahead.toList()
            placedInLookahead.clear()

            // Act
            applied.value = second
            scene.render().close()
        }

        // Assert
        assertEquals(expected = emptyList(), actual = placedWhileHidden)
        assertEquals(expected = listOf(true, false), actual = placedInLookahead.sorted().reversed())
    }
}

private fun placementRecorder(placedInLookahead: MutableList<Boolean>): Modifier =
    Modifier.layout { measurable, constraints ->
        val lookingAhead = isLookingAhead
        val placeable = measurable.measure(constraints = constraints)
        layout(width = placeable.width, height = placeable.height) {
            placedInLookahead += lookingAhead
            placeable.place(x = 0, y = 0)
        }
    }

private fun values(text: String) = mapOf(LABEL to DataValue.Text(value = text))
