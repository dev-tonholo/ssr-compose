package dev.tonholo.ssrcompose.core.message.internal

import dev.tonholo.ssrcompose.core.message.MAX_NESTING_DEPTH
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.MessageFrame
import dev.tonholo.ssrcompose.core.message.isJsonNestedTooDeeply
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

/**
 * The JSON codec for contract version 1. A frame is UTF-8 JSON, except the first consumer frame, which has
 * the contract version in front of the JSON, see [MessageFrame]. Nesting deeper than [MAX_NESTING_DEPTH] is refused.
 */
internal class JsonMessageCodec : MessageCodec by VersionedMessageCodec(format = JsonWireFormat)

private object JsonWireFormat : WireFormat {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { maxNestingDepth = MAX_NESTING_DEPTH }

    override fun <T> encode(strategy: SerializationStrategy<T>, value: T): ByteArray =
        json.encodeToString(serializer = strategy, value = value).encodeToByteArray()

    override fun <T> decode(strategy: DeserializationStrategy<T>, payload: ByteArray): T =
        try {
            val element = json.parseToJsonElement(string = payload.decodeToString())
            json.decodeFromJsonElement(deserializer = strategy, element = element)
        } catch (cause: IllegalArgumentException) {
            throw MessageDecodingException(message = "The frame is not a message", cause = cause)
        }

    override fun isNestedTooDeeply(payload: ByteArray): Boolean = isJsonNestedTooDeeply(frame = payload)
}
