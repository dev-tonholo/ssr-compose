package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.testing.documentOf
import kotlin.test.Test
import kotlin.test.assertEquals

class HandledScreenTest {
    @Test
    fun `given a shown document that is never drawn, when frames run, then it is not handled`() {
        // Arrange
        val probe = FakeScreen(shown = documentOf(rowNode()), mode = PanelMode.Size)

        probe.compose { frame ->
            // Act
            frame.measure()
            frame.measure()
            frame.measure()

            // Assert
            assertEquals(expected = emptyList(), actual = probe.handledFrames)
        }
    }

    @Test
    fun `given a pending document that measures nothing, when a frame runs, then it is handled as not shown`() {
        // Arrange
        val probe = FakeScreen(shown = null, mode = PanelMode.Size)

        probe.compose { frame ->
            // Act
            probe.hold(document = documentOf())
            frame.measure()

            // Assert
            assertEquals(
                expected = listOf(HandledFrame(revision = PENDING, shown = false)),
                actual = probe.handledFrames,
            )
        }
    }
}
