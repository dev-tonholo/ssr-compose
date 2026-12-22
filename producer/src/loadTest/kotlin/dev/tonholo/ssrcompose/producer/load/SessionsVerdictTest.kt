package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionsVerdictTest {
    @Test
    fun `given 10,000 held with no swap, when judged, then SC-011 is met for one catalog version`() {
        // Arrange
        val held = 10_000

        // Act
        val verdict = sessionsVerdict(asked = held, held = held, swap = SwapUse.None, screen = LoadScreen.Rows)

        // Assert
        assertContains(charSequence = verdict.text, other = "SC-011 met for one catalog version")
        assertFalse(actual = verdict.failed)
    }

    @Test
    fun `given a small run that held all it asked, when judged, then SC-011 is not checked`() {
        // Arrange
        val held = 300

        // Act
        val verdict = sessionsVerdict(asked = held, held = held, swap = SwapUse.None, screen = LoadScreen.Rows)

        // Assert
        assertContains(charSequence = verdict.text, other = "SC-011 not checked")
        assertFalse(actual = verdict.failed)
    }

    @Test
    fun `given 10,000 held that swapped, when judged, then SC-011 is not met`() {
        // Arrange
        val held = 10_000

        // Act
        val verdict = sessionsVerdict(asked = held, held = held, swap = SwapUse.Used, screen = LoadScreen.Rows)

        // Assert
        assertContains(charSequence = verdict.text, other = "SC-011 not met")
        assertTrue(actual = verdict.failed)
    }

    @Test
    fun `given 10,000 held and swap that could not be read, when judged, then SC-011 is not met`() {
        // Arrange
        val held = 10_000

        // Act
        val verdict = sessionsVerdict(asked = held, held = held, swap = SwapUse.Unknown, screen = LoadScreen.Rows)

        // Assert
        assertContains(charSequence = verdict.text, other = "SC-011 not met")
        assertTrue(actual = verdict.failed)
    }

    @Test
    fun `given 10,000 held with the empty screen, when judged, then SC-011 is not checked`() {
        // Arrange
        val held = 10_000

        // Act
        val verdict = sessionsVerdict(asked = held, held = held, swap = SwapUse.None, screen = LoadScreen.Empty)

        // Assert
        assertContains(charSequence = verdict.text, other = "SC-011 not checked: the empty screen")
        assertFalse(actual = verdict.failed)
    }
}
