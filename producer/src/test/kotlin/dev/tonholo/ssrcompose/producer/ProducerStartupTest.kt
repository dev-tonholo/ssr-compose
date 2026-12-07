package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.producer.internal.runtime.SkikoRuntime
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.jetbrains.skiko.LibraryLoadException

class ProducerStartupTest {
    @Test
    fun `given missing Skiko, when creating a producer, then names the runtime and keeps the cause`() {
        // Arrange
        val missing = LibraryLoadException(message = "Missing native library")

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = { throw missing }) {}
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "org.jetbrains.skiko:skiko-awt-runtime-")
        assertSame(expected = missing, actual = failure.cause)
    }

    @Test
    fun `given failed default loading, when checked again, then rethrows the first failure`() {
        // Arrange
        val missing = LibraryLoadException(message = "Missing native library")
        var attempts = 0
        val load = { if (attempts++ == 0) throw missing }
        val runtime = SkikoRuntime(defaultLoad = load)

        // Act
        val first = assertFailsWith<IllegalStateException> { runtime.check() }
        val repeated = assertFailsWith<IllegalStateException> { runtime.check() }
        runtime.check(load = load)

        // Assert
        assertSame(expected = first, actual = repeated)
        assertSame(expected = missing, actual = first.cause)
    }

    @Test
    fun `given an unwritable Skiko cache, when checked twice, then both checks fail with the extraction cause`() {
        // Arrange
        val unwritable = IOException("Cache directory is read-only")
        var attempts = 0
        val runtime = SkikoRuntime(defaultLoad = { if (attempts++ == 0) throw unwritable })

        // Act
        val first = assertFailsWith<IllegalStateException> { runtime.check() }
        val repeated = assertFailsWith<IllegalStateException> { runtime.check() }

        // Assert
        assertSame(expected = first, actual = repeated)
        assertSame(expected = unwritable, actual = first.cause)
    }

    @Test
    fun `given the Skiko runtime, when creating a producer, then runs configuration`() {
        // Arrange
        var configured = false

        // Act
        Producer { configured = true }

        // Assert
        assertTrue(actual = configured)
    }
}
