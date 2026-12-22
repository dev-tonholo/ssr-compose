package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.semanticsNodes
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.consumer.testing.withDrawnDocument
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BOX_ID = 3
private const val TEXT = "3/5"
private const val TEXT_HEIGHT = 40f
private const val BOX_Y = 100f
private const val BOX_WIDTH = 120f
private const val BOX_HEIGHT = 50f
private const val DESCRIPTION = "3 of 5 done"

/** Draws a text above a box, both with [semantics], and reads [property] from the node of each, text first. */
private fun <T> readFromTextAndBox(semantics: NodeSemantics, property: (SemanticsNode) -> T): List<T> {
    val text = textBox(text = TEXT, height = TEXT_HEIGHT).copy(semantics = semantics)
    val box = DocumentNode.Box(
        id = BOX_ID,
        x = 0f,
        y = BOX_Y,
        width = BOX_WIDTH,
        height = BOX_HEIGHT,
        children = emptyList(),
        semantics = semantics,
    )
    return withDrawnDocument(document = documentOf(text, box)) { scene ->
        val nodes = scene.semanticsNodes()
        val textNode = nodes.single { node -> SemanticsProperties.Text in node.config }
        val boxNode = nodes.single { node -> node.boundsInRoot.top == BOX_Y }
        listOf(property(textNode), property(boxNode))
    }
}

class DrawnSemanticsTest {
    @Test
    fun `given a text and a box with a description, when drawn, then each is described by it`() {
        // Arrange
        val semantics = NodeSemantics(description = DESCRIPTION)

        // Act
        val descriptions = readFromTextAndBox(semantics = semantics) { node ->
            node.config.getOrNull(key = SemanticsProperties.ContentDescription)
        }

        // Assert
        assertEquals(expected = listOf(listOf(DESCRIPTION), listOf(DESCRIPTION)), actual = descriptions)
    }

    @Test
    fun `given a text and a box marked as headings, when drawn, then each is a heading`() {
        // Arrange
        val semantics = NodeSemantics(heading = true)

        // Act
        val headings = readFromTextAndBox(semantics = semantics) { node -> SemanticsProperties.Heading in node.config }

        // Assert
        assertEquals(expected = listOf(true, true), actual = headings)
    }

    @Test
    fun `given a text and a box with a role, when drawn, then each has that role`() {
        // Arrange
        val semantics = NodeSemantics(role = NodeRole.Tab)

        // Act
        val roles = readFromTextAndBox(semantics = semantics) { node ->
            node.config.getOrNull(key = SemanticsProperties.Role)
        }

        // Assert
        assertEquals(expected = listOf(Role.Tab, Role.Tab), actual = roles)
    }
}
