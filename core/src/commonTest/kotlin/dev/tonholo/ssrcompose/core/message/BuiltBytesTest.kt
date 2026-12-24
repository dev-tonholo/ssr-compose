package dev.tonholo.ssrcompose.core.message

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MIB = 1024 * 1024

class BuiltBytesTest {
    @Test
    fun `given a Screen of 5 MiB, when patches of 4 MiB are added, then it is within the limit`() {
        // Arrange
        val built = BuiltBytes(screen = 5L * MIB)

        // Act
        val actual = built.plusPatch(frameBytes = 4 * MIB)

        // Assert
        assertTrue(actual = actual.isWithinLimit)
    }

    @Test
    fun `given patches up to twice a large Screen, when one byte is added, then it is over the limit`() {
        // Arrange
        val atLimit = BuiltBytes(screen = 5L * MIB).plusPatch(frameBytes = 5 * MIB)

        // Act
        val over = atLimit.plusPatch(frameBytes = 1)

        // Assert
        assertTrue(actual = atLimit.isWithinLimit)
        assertFalse(actual = over.isWithinLimit)
    }

    @Test
    fun `given 8 MiB after a small Screen, when one byte is added, then it is over the limit`() {
        // Arrange
        val atLimit = BuiltBytes(screen = 1L * MIB, patches = 7L * MIB)

        // Act
        val over = atLimit.plusPatch(frameBytes = 1)

        // Assert
        assertTrue(actual = atLimit.isWithinLimit)
        assertFalse(actual = over.isWithinLimit)
    }

    @Test
    fun `given frames of the largest Int, when they are added, then the sum does not overflow`() {
        // Arrange
        val built = BuiltBytes(screen = Int.MAX_VALUE.toLong())

        // Act
        val actual = built.plusPatch(frameBytes = Int.MAX_VALUE).plusPatch(frameBytes = Int.MAX_VALUE)

        // Assert
        assertEquals(expected = 3L * Int.MAX_VALUE, actual = actual.total)
        assertFalse(actual = actual.isWithinLimit)
    }
}
