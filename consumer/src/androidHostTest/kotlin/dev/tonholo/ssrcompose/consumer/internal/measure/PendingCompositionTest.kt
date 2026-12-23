package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.testing.documentOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val COMPONENT_COUNT = 200
private const val SHOWN_MAX_WIDTH = 40f
private const val PENDING_MAX_WIDTH = 40.4f

class PendingCompositionTest {
    @Test
    fun `given an asked slot row, when pending, then its measured panel hosts every new row`() {
        // Arrange
        val probe = FakeScreen(shown = null, mode = PanelMode.SlotWidth)
        val panel = panelNode(width = COLLAPSED, rows = listOf(changedRow(), rowNode().copy(id = ROW_ID + 1)))

        probe.compose { frame ->
            // Act
            probe.hold(document = documentOf(panel))
            frame.measure()

            // Assert
            assertEquals(expected = listOf(true, true), actual = probe.rowLocals)
            assertTrue(actual = probe.reported().any { it.id == ROW_ID })
        }
    }

    @Test
    fun `given a width change under a pixel, when density shows it, then the row composes off screen`() {
        // Arrange
        val row = rowNode().copy(maxWidth = SHOWN_MAX_WIDTH)
        val shown = documentOf(row)
        val pending = documentOf(row.copy(maxWidth = PENDING_MAX_WIDTH))
        val probe = FakeScreen(shown = shown, mode = PanelMode.Size)

        probe.compose { frame ->
            frame.measure()
            assertEquals(expected = ComponentOwners.Tree.Shown, actual = probe.ownerOf(id = row.id, pending = pending))

            // Act
            probe.changeDensity()
            frame.measure()
            probe.rowLocals.clear()
            probe.hold(document = pending)
            frame.measure()

            // Assert
            val owner = probe.ownerOf(id = row.id, pending = pending)
            assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
            assertEquals(expected = 1, actual = probe.rowLocals.size)
        }
    }

    @Test
    fun `given a new row beside a shown asked row, when pending arrives, then only the new row composes`() {
        // Arrange
        val row = rowNode()
        val probe = FakeScreen(shown = documentOf(row), mode = PanelMode.Size)
        val added = row.copy(id = ROW_ID + 1, width = FRESH_ROW_WIDTH.toFloat())
        val pending = documentOf(row.copy(measured = false), added)

        probe.compose { frame ->
            frame.measure()
            probe.rowLocals.clear()

            // Act
            probe.hold(document = pending)
            frame.measure()

            // Assert
            assertEquals(expected = 1, actual = probe.rowLocals.size)
            assertEquals(expected = ROW_ID, actual = probe.reported().single().id)
        }
    }

    @Test
    fun `given two hundred rows, when one asks after a change, then only that row composes`() {
        // Arrange
        val rows = Array(COMPONENT_COUNT) { index ->
            rowNode().copy(id = ROW_ID + index, width = FRESH_ROW_WIDTH.toFloat())
        }
        rows[0] = rowNode()
        val probe = FakeScreen(shown = documentOf(*rows), mode = PanelMode.Size)
        rows[0] = changedRow()

        probe.compose { frame ->
            frame.measure()
            probe.rowLocals.clear()

            // Act
            probe.hold(document = documentOf(*rows))
            frame.measure()

            // Assert
            assertEquals(expected = 1, actual = probe.rowLocals.size)
            assertEquals(expected = ROW_ID, actual = probe.reported().single().id)
        }
    }
}
