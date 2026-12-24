package dev.tonholo.ssrcompose.core.document

import kotlin.test.Test
import kotlin.test.assertEquals

class IndexedDocumentTest {
    private val rows = (0 until 3).map { index ->
        box(id = 10 + index, y = index * 32f, children = listOf(text(id = 20 + index)))
    }

    private val scrolled = scroll(id = 2, children = rows)

    @Test
    fun `given a document, when indexed, then each node has its parent and the root has none`() {
        // Arrange
        val document = documentOf(scrolled)

        // Act
        val indexed = IndexedDocument.of(document = document)

        // Assert
        val parents = mapOf(2 to 1, 10 to 2, 11 to 2, 12 to 2, 20 to 10, 21 to 11, 22 to 12)
        assertEquals(expected = parents, actual = indexed.parentsById)
        assertEquals(expected = parents.keys + ROOT_NODE_ID, actual = indexed.nodesById.keys)
    }
}
