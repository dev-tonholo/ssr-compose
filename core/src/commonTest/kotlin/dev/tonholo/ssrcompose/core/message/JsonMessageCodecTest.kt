package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.internal.JsonMessageCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JsonMessageCodecTest : MessageCodecContractTest(codec = JsonMessageCodec()) {
    private val codec = JsonMessageCodec()

    private fun deepTriggerText(levels: Int): String = buildString {
        append(/* language=json */ """{"type":"Trigger","action":"a","arguments":[""")
        repeat(times = levels) { append('[') }
        repeat(times = levels) { append(']') }
        append("]}")
    }

    private fun deepScreenText(levels: Int): String = buildString {
        append(/* language=json */ """{"type":"Screen","screen":"home","revision":1,"pending":false,""")
        append(""""content":{"root":{"type":"Box","id":1,"x":0,"y":0,"width":1,"height":1,"children":[""")
        repeat(times = levels) {
            append(/* language=json */ """{"type":"Component","slots":{"content":{"nodes":[""")
        }
        repeat(times = levels) { append("]}}}") }
        append("]}}}")
    }

    @Test
    fun `given R20 example 1 as a Screen, when decoded with MessageCodec json, then it is expected and round trips`() {
        // Arrange
        val publicCodec = MessageCodec.json()
        val expected = ExampleOneScreen.message

        // Act
        val actual = publicCodec.decodeProducerMessage(frame = ExampleOneScreen.FRAME.encodeToByteArray())
        val roundTripped = publicCodec.decodeProducerMessage(frame = publicCodec.encode(message = actual))

        // Assert
        assertEquals(expected = expected, actual = actual)
        assertEquals(expected = expected, actual = roundTripped)
    }

    @Test
    fun `given an accepted answer, when it is encoded, then the JSON shows Accepted with its field`() {
        // Arrange
        val message = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = version))

        // Act
        val actual = codec.encode(message = message).decodeToString()

        // Assert
        assertEquals(expected = /* language=json */ """{"type":"Accepted","contractVersion":1}""", actual = actual)
    }

    @Test
    fun `given a refused answer, when it is encoded, then the JSON shows Refused with its fields`() {
        // Arrange
        val message = ProducerMessage.Answered(
            answer = Answer.Refused(kind = RefusalKind.IntroductionNotValid, reason = "Not valid"),
        )

        // Act
        val actual = codec.encode(message = message).decodeToString()

        // Assert
        assertEquals(
            // language=json
            expected = """{"type":"Refused","kind":"IntroductionNotValid","reason":"Not valid"}""",
            actual = actual,
        )
    }

    @Test
    fun `given an Introduce, when it is encoded as an ordinary frame, then it has no prefix`() {
        // Arrange
        val message = introduce

        // Act
        val actual = codec.encode(message = message).decodeToString()

        // Assert
        assertTrue(actual = actual.startsWith(prefix = /* language=json */ """{"type":"Introduce""""))
    }

    @Test
    fun `given a later frame, when it is encoded, then it is the JSON payload alone`() {
        // Arrange
        val message = ConsumerMessage.OpenScreen(screen = "home", viewport = openViewport)

        // Act
        val actual = codec.encode(message = message).decodeToString()

        // Assert
        assertEquals(expected = OPEN_SCREEN_JSON, actual = actual)
    }

    @Test
    fun `given a later frame that starts with whitespace, when it is decoded, then it is read as a message`() {
        // Arrange
        val frame = "  $OPEN_SCREEN_JSON".encodeToByteArray()

        // Act
        val actual = codec.decodeConsumerMessage(frame = frame)

        // Assert
        assertEquals(expected = ConsumerMessage.OpenScreen(screen = "home", viewport = openViewport), actual = actual)
    }

    @Test
    fun `given an Introduce with an invalid catalog version, when decoded, then only a decoding error is thrown`() {
        // Arrange
        val validText = codec.encode(message = introduce).decodeToString()
        val invalidVersions = listOf("", "v".repeat(n = 65), "a\\u0001b")
        val frames = invalidVersions.map { invalid ->
            val payload = validText.replace(oldValue = "home-2", newValue = invalid).encodeToByteArray()
            MessageFrame.withContractVersion(version = version, payload = payload)
        }

        // Act
        val failures = frames.map { frame -> failureClassOf { codec.decodeFirstFrame(frame = frame) } }

        // Assert
        assertEquals(expected = invalidVersions.map { MessageDecodingException::class }, actual = failures)
    }

    @Test
    fun `given a JSON array, when it is decoded as a consumer message, then only a decoding error is thrown`() {
        // Arrange
        val frame = "[1,2,3]".encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeConsumerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given an empty JSON object, when it is decoded as a consumer message, then only a decoding error is thrown`() {
        // Arrange
        val frame = "{}".encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeConsumerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given JSON null, when it is decoded as a consumer message, then only a decoding error is thrown`() {
        // Arrange
        val frame = "null".encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeConsumerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given an unknown message type, when decoded as a producer message, then only a decoding error is thrown`() {
        // Arrange
        // language=json
        val frame = """{"type":"Nothing"}""".encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeProducerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given a message missing a field, when it is decoded, then only a decoding error is thrown`() {
        // Arrange
        // language=json
        val frame = """{"type":"OpenScreen"}""".encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeConsumerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given a broken bytes value, when it is decoded, then only a decoding error is thrown`() {
        // Arrange
        // language=json
        val frame = """{"type":"Trigger","action":"a","arguments":[{"type":"Bytes","value":"%%not base64%%"}]}"""
            .encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeConsumerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given a frame with a very deep list, when it is decoded, then only a decoding error is thrown`() {
        // Arrange
        val frame = deepTriggerText(levels = VERY_DEEP).encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeConsumerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given a frame with very deep slots, when it is decoded, then only a decoding error is thrown`() {
        // Arrange
        val frame = deepScreenText(levels = VERY_DEEP).encodeToByteArray()

        // Act
        val actual = failureClassOf { codec.decodeProducerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    private companion object {
        // language=json
        const val OPEN_SCREEN_JSON = """{"type":"OpenScreen","screen":"home","viewport":{"width":360.0,"height":640.0}}"""

        const val VERY_DEEP = 200_000
    }
}
