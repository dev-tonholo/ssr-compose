package dev.tonholo.ssrcompose.producer.internal.scene

import dev.tonholo.ssrcompose.producer.testing.SMALL_SIZE_SP
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.heightOf
import kotlin.test.Test
import kotlin.test.assertTrue

/** Needs a JVM of its own: an earlier scene that registers Skiko would hide a screen scene that does not. */
class SkikoRegisteredFirstScreenTest {
    @Test
    fun `given the first scene of the JVM is a screen scene, when it shows text, then the text has a height`() {
        // Arrange
        val spec = SceneSpec()

        // Act
        val height = heightOf(spec = spec, sizeSp = SMALL_SIZE_SP)

        // Assert
        assertTrue(actual = height > 0)
    }
}
