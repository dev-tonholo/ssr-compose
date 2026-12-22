package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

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
}
