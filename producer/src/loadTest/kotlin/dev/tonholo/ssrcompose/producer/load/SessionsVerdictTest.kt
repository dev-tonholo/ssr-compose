package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains

class SessionsVerdictTest {
    @Test
    fun `given 10,000 held with no swap, when judged, then SC-011 is met for one catalog version`() {
        // Arrange
        val held = 10_000

        // Act
        val verdict = sessionsVerdict(asked = held, held = held, swapped = false)

        // Assert
        assertContains(charSequence = verdict, other = "SC-011 met for one catalog version")
    }

    @Test
    fun `given a small run that held all it asked, when judged, then SC-011 is not checked`() {
        // Arrange
        val held = 300

        // Act
        val verdict = sessionsVerdict(asked = held, held = held, swapped = false)

        // Assert
        assertContains(charSequence = verdict, other = "SC-011 not checked")
    }
}
