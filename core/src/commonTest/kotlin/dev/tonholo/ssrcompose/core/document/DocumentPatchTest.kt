package dev.tonholo.ssrcompose.core.document

import kotlin.test.Test
import kotlin.test.assertFailsWith

class DocumentPatchTest {
    @Test
    fun `given two entries for one child list, when built, then it is refused`() {
        // Arrange
        val removal = listOf(Splice(at = 0, remove = 1))
        val run = listOf(Places(from = 0, y = listOf(0f)))
        val lists = listOf(null to null, "content" to null, null to 1)

        // Act
        val builds = lists.map { [slot, variant] ->
            val cut = ChildListPatch(parent = 2, slot = slot, variant = variant, splices = removal)
            val move = ChildListPatch(parent = 2, slot = slot, variant = variant, places = run)
            return@map { DocumentPatch(lists = listOf(cut, move)) }
        }

        // Assert
        builds.forEach { build -> assertFailsWith<IllegalArgumentException> { build() } }
    }
}
