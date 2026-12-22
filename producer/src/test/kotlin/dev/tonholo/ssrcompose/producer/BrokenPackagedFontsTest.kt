package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/** Needs a JVM of its own: its class path holds a broken font versions index. */
class BrokenPackagedFontsTest {
    @Test
    fun `given a broken packaged index, when creating a producer, then it fails naming the index`() {
        // Arrange

        // Act
        val failure = assertFailsWith<IllegalStateException> { Producer {} }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = FontVersionsIndex.PATH)
        assertIs<FontBundleException>(value = failure.cause)
    }
}
