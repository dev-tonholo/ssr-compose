package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals

class ClientWorkTest {
    @Test
    fun `given a frame still being answered, when the frames are read, then it is already counted`() {
        // Arrange
        val work = ClientWork()

        // Act
        val whileAnswering = work.measured { work.frames }

        // Assert
        assertEquals(expected = 1, actual = whileAnswering)
    }
}
