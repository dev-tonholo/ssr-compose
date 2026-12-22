package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.consumer.testing.withSlot
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals

private const val PANEL = "panel"
private const val PANEL_ID = 2
private const val FIRST_ID = 3
private const val SECOND_ID = 4
private const val CONTENT_SIDE_DP = 100f

class MissingFamilyTest {
    @Test
    fun `given two unknown families, when one is in an earlier slot, then the first in draw order is named`() {
        // Arrange
        val panel = componentNode(id = PANEL_ID, name = PANEL)
            .withSlot(textNode(id = FIRST_ID, family = "inSlot"))
        val document = documentOf(panel, textNode(id = SECOND_ID, family = "after"))

        // Act
        val missing = document.firstFamilyMissingFrom(families = emptySet())

        // Assert
        assertEquals(expected = "inSlot", actual = missing)
    }

    @Test
    fun `given an unknown family inside a scroll, when checked, then it is named`() {
        // Arrange
        val scroll = DocumentNode.Scroll(
            id = PANEL_ID,
            x = 0f,
            y = 0f,
            width = CONTENT_SIDE_DP,
            height = CONTENT_SIDE_DP,
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            contentWidth = CONTENT_SIDE_DP,
            contentHeight = CONTENT_SIDE_DP,
            children = listOf(textNode(id = FIRST_ID, family = "scrolled")),
        )

        // Act
        val missing = documentOf(scroll).firstFamilyMissingFrom(families = setOf("brand"))

        // Assert
        assertEquals(expected = "scrolled", actual = missing)
    }
}
