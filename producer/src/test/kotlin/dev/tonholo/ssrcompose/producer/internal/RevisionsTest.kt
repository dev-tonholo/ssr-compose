package dev.tonholo.ssrcompose.producer.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class RevisionsTest {
    @Test
    fun `given many coroutines asking at once, when numbered, then each number from 1 to the total comes once`() =
        runTest {
            // Arrange
            val revisions = Revisions()

            // Act
            val numbers = withContext(Dispatchers.Default) {
                List(ASKER_COUNT) { async { List(NUMBERS_PER_ASKER) { revisions.next() } } }.awaitAll().flatten()
            }

            // Assert
            val expected = List(ASKER_COUNT * NUMBERS_PER_ASKER) { index -> index + 1L }
            assertEquals(expected = expected, actual = numbers.sorted())
        }

    private companion object {
        const val ASKER_COUNT = 64
        const val NUMBERS_PER_ASKER = 2_000
    }
}
