package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

class LoadSettingsTest {
    @Test
    fun `given an unknown argument, when settings are read, then it is refused by name`() {
        // Arrange
        val arguments = listOf("sessions=10", "sesions=20")

        // Act
        val refusal = assertFailsWith<IllegalArgumentException> { LoadSettings.parse(arguments = arguments) }

        // Assert
        assertContains(charSequence = refusal.message.orEmpty(), other = "sesions")
    }

    @Test
    fun `given a hold in seconds, when settings are read, then the hold lasts that long`() {
        // Arrange
        val arguments = listOf("hold=5")

        // Act
        val settings = LoadSettings.parse(arguments = arguments)

        // Assert
        assertEquals(expected = 5.seconds, actual = settings.hold)
    }
}
