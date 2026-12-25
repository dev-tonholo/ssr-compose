package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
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

    @Test
    fun `given a rate and no count, when settings are read, then ten seconds of sessions arrive`() {
        // Arrange
        val arguments = listOf("rate=20")

        // Act
        val settings = LoadSettings.parse(arguments = arguments)

        // Assert
        assertEquals(expected = 200, actual = settings.arrivalCount)
    }

    @Test
    fun `given each valid answer, when settings are read, then the matching answer is set`() {
        // Arrange
        val cases = listOf(
            "shown" to UpdateAnswer.Shown,
            "waiting" to UpdateAnswer.Waiting,
            "declined" to UpdateAnswer.Declined,
        )

        // Act & Assert
        cases.forEach { [label, expected] ->
            val settings = LoadSettings.parse(arguments = listOf("answer=$label"))
            assertEquals(expected = expected, actual = settings.answer)
        }
    }

    @Test
    fun `given an invalid answer, when settings are read, then it is refused`() {
        // Arrange
        val arguments = listOf("answer=maybe")

        // Act
        val refusal = assertFailsWith<IllegalArgumentException> { LoadSettings.parse(arguments = arguments) }

        // Assert
        assertContains(charSequence = refusal.message.orEmpty(), other = "answer=maybe")
    }

    @Test
    fun `given an answer for the empty screen, when settings are read, then they are refused`() {
        // Arrange
        val arguments = listOf("answer=shown", "screen=empty")

        // Act
        val refusal = assertFailsWith<IllegalArgumentException> { LoadSettings.parse(arguments = arguments) }

        // Assert
        assertContains(charSequence = refusal.message.orEmpty(), other = "answer")
    }

    @Test
    fun `given rows-1000, when settings are read, then that screen is selected`() {
        // Arrange
        val arguments = listOf("screen=rows-1000")

        // Act
        val settings = LoadSettings.parse(arguments = arguments)

        // Assert
        assertEquals(expected = LoadScreen.Rows1000, actual = settings.screen)
    }
}
