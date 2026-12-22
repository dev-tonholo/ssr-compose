package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

private const val DEEPEST_BOXES = 62
private const val TOO_MANY_BOXES = DEEPEST_BOXES + 1
private const val BOX_DP = 1

class DeepScreenContractTest {
    @Test
    fun `given the deepest screen the producer sends, when the consumer opens it, then it is shown`() = runTest {
        // Arrange
        val producer = producer { NestedBoxes(count = DEEPEST_BOXES) }

        // Act
        withSession(producer = producer) { session ->
            val shown = session.awaitShown()

            // Assert
            val boxes = generateSequence(seed = shown.document.root) { box ->
                box.children.singleOrNull() as? DocumentNode.Box
            }
            assertEquals(expected = DEEPEST_BOXES, actual = boxes.count() - 1)
        }
    }

    @Test
    fun `given a screen one box too deep, when the consumer opens it, then it says it is unavailable`() = runTest {
        // Arrange
        val producer = producer { NestedBoxes(count = TOO_MANY_BOXES) }

        // Act
        withSession(producer = producer) { session ->
            val result = session.state.first { it != SessionState.Connecting }

            // Assert
            val problem = assertIs<SessionState.Problem>(value = result).problem
            assertIs<ScreenProblem.Unavailable>(value = problem)
        }
    }
}

@Composable
private fun NestedBoxes(count: Int, modifier: Modifier = Modifier) {
    if (count == 0) return
    Box(modifier = modifier.size(size = BOX_DP.dp).background(color = Color.White)) {
        NestedBoxes(count = count - 1)
    }
}
