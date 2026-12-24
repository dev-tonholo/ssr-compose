package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

private const val RANDOM_RUNS = 600
private const val SEEDS = 300

class RandomPatchTest {
    @Test
    fun `given a random document and a patch, when applied, then it equals the whole document`() {
        // Arrange
        val cases = (1..RANDOM_RUNS).map { seed ->
            val maker = RandomDocuments(seed = seed)
            val base = maker.document()
            base to maker.changed(base = base)
        }

        // Act
        val applied = cases.map { [base, change] ->
            IndexedDocument.of(document = base).patched(patch = change.patch).indexed.document
        }

        // Assert
        cases.zip(other = applied).forEachIndexed { index, [case, document] ->
            val whole = case.second.result
            assertEquals(expected = whole, actual = document, message = "seed ${index + 1}")
            assertEquals(expected = whole.slotNames(), actual = document.slotNames(), message = "seed ${index + 1}")
        }
    }

    @Test
    fun `given random changes, when patched, then the indexes are those of the whole document`() {
        // Arrange
        val cases = (1..SEEDS).map { seed ->
            val maker = RandomDocuments(seed = seed)
            val document = maker.document()
            document to maker.changed(base = document)
        }

        // Act
        val patched = cases.map { [document, change] ->
            IndexedDocument.of(document = document).patched(patch = change.patch)
        }

        // Assert
        cases.zip(other = patched).forEach { [case, result] ->
            val held = IndexedDocument.of(document = case.first)
            val whole = IndexedDocument.of(document = case.second.result)
            assertEquals(expected = whole.nodesById, actual = result.indexed.nodesById)
            assertEquals(expected = whole.parentsById, actual = result.indexed.parentsById)
            assertEquals(expected = held.nodesById.keys - whole.nodesById.keys, actual = result.leftIds)
            val notTheSame = result.indexed.nodesById.filter { [id, node] -> held.nodesById[id] !== node }
            assertEquals(expected = notTheSame.keys, actual = result.changedNodes.keys)
            notTheSame.forEach { [id, node] -> assertSame(expected = node, actual = result.changedNodes[id]) }
        }
    }
}

private fun ScreenDocument.slotNames(): Map<Int, List<String>?> = heldById(document = this)
    .mapValues { [_, held] -> (held.node as? DocumentNode.Component)?.slots?.keys?.toList() }
