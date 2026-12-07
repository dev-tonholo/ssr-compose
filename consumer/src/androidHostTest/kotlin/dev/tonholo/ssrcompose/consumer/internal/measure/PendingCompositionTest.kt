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
    fun `given an asked slot row, when pending, then its measured panel hosts only that row`() {
        // Arrange
        val probe = FakeScreen(shown = null, mode = PanelMode.SlotWidth)
        val panel = panelNode(width = COLLAPSED, rows = listOf(changedRow(), rowNode().copy(id = ROW_ID + 1)))

        probe.compose { frame ->
            // Act
            probe.hold(document = documentOf(panel))
            frame.measure()

            // Assert
            assertEquals(expected = listOf(true), actual = probe.rowLocals)
            assertTrue(actual = probe.reported().any { it.id == ROW_ID })
        }
    }

    @Test
    fun `given unchanged boxes, when device density changes, then no off-screen rows compose`() {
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
            assertTrue(actual = probe.rowLocals.isEmpty())
        }
    }

    @Test
    fun `given all asked rows are shown, when pending arrives, then no off-screen rows compose`() {
        // Arrange
        val row = rowNode()
        val probe = FakeScreen(shown = documentOf(row), mode = PanelMode.Size)
        val pending = documentOf(row.copy(measured = false), row.copy(id = ROW_ID + 1))

        probe.compose { frame ->
            frame.measure()
            probe.rowLocals.clear()

            // Act
            probe.hold(document = pending)
            frame.measure()

            // Assert
            assertTrue(actual = probe.rowLocals.isEmpty())
            assertEquals(expected = ROW_ID, actual = probe.reported().single().id)
        }
    }

    @Test
    fun `given two hundred rows, when one asks after a change, then only that row composes`() {
        // Arrange
        val probe = FakeScreen(shown = null, mode = PanelMode.Size)
        val rows = Array(COMPONENT_COUNT) { index -> rowNode().copy(id = ROW_ID + index) }
        rows[0] = changedRow()

        probe.compose { frame ->
            // Act
            probe.hold(document = documentOf(*rows))
            frame.measure()

            // Assert
            assertEquals(expected = 1, actual = probe.rowLocals.size)
            assertEquals(expected = ROW_ID, actual = probe.reported().single().id)
        }
    }
}
