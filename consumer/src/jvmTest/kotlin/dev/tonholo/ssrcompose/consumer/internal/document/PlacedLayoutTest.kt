package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.snapshots.Snapshot
import kotlin.test.Test
import kotlin.test.assertSame

private const val ROWS = 3
private const val CHANGED_ROW = 0
private const val CHANGED_TEXT = "changed"
private const val HEIGHT = ROWS * TEXT_ROW_SIDE

class PlacedLayoutTest {
    @Test
    fun `given an update that was abandoned, when the same children arrive again, then the changed child is drawn`() {
        // Arrange
        val original = textNodes(count = ROWS)
        val changed = textNodes(count = ROWS, changed = mapOf(CHANGED_ROW to CHANGED_TEXT))
        val layout = PlacedLayout(
            initial = PlacedGeometry.of(nodes = original, width = VIEWPORT_SIDE, height = HEIGHT, window = null),
            nodes = original,
        )
        val abandoned = Snapshot.takeMutableSnapshot()
        abandoned.enter { layout.update(nodes = changed, width = VIEWPORT_SIDE, height = HEIGHT, window = null) }
        abandoned.dispose()

        // Act
        layout.update(nodes = changed, width = VIEWPORT_SIDE, height = HEIGHT, window = null)

        // Assert
        assertSame(expected = changed[CHANGED_ROW], actual = layout.slots[CHANGED_ROW].node)
    }
}
