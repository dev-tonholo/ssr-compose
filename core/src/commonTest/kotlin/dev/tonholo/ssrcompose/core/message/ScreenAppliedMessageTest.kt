package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.message.internal.JsonMessageCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

class ScreenAppliedMessageTest {
    private val codec = JsonMessageCodec()

    @Test
    fun `given a ScreenApplied frame, when it is decoded, then it names the revision and whether it was shown`() {
        // Arrange
        // language=json
        val frame = """{"type":"ScreenApplied","revision":7,"shown":true}"""

        // Act
        val actual = codec.decodeConsumerMessage(frame = frame.encodeToByteArray())

        // Assert
        assertEquals(expected = ConsumerMessage.ScreenApplied(revision = 7, shown = true), actual = actual)
    }

    @Test
    fun `given a ScreenApplied message, when it is encoded, then the frame holds its type, revision and shown`() {
        // Arrange
        val message = ConsumerMessage.ScreenApplied(revision = 7, shown = false)

        // Act
        val actual = codec.encode(message = message).decodeToString()

        // Assert
        val expected = """{"type":"ScreenApplied","revision":7,"shown":false}"""
        assertEquals(
            expected = Json.parseToJsonElement(string = expected),
            actual = Json.parseToJsonElement(string = actual),
        )
    }
}
