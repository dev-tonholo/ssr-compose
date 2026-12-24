package dev.tonholo.ssrcompose.core.message

import kotlin.test.Test
import kotlin.test.assertEquals

private const val REVISION = 42L

class ScreenPatchMessageTest {
    private val codec = MessageCodec.cbor()

    @Test
    fun `given a PatchNotApplied, when encoded then decoded with CBOR, then it is equal`() {
        // Arrange
        val message = ConsumerMessage.PatchNotApplied(revision = REVISION)

        // Act
        val actual = codec.decodeConsumerMessage(frame = codec.encode(message = message))

        // Assert
        assertEquals(expected = message, actual = actual)
    }
}
