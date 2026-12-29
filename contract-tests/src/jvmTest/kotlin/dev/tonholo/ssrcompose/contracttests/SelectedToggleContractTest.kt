package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.NodeToggleState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

private const val BOX_DP = 10

class SelectedToggleContractTest {
    @Test
    fun `given a selected box toggled on, when the consumer opens it, then it receives both states`() = runTest {
        // Arrange
        val producer = producer {
            Box(
                modifier = Modifier.size(size = BOX_DP.dp).semantics {
                    selected = true
                    toggleableState = ToggleableState.On
                },
            )
        }

        // Act
        withSession(producer = producer) { session ->
            val shown = session.awaitShown()

            // Assert
            val box = assertIs<DocumentNode.Box>(value = shown.document.root.children.single())
            assertEquals(
                expected = NodeSemantics(selected = true, toggleState = NodeToggleState.On),
                actual = box.semantics,
            )
        }
    }
}
