package dev.tonholo.ssrcompose.core.message.internal

import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.MessageFrame
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.cbor.Cbor

private const val NOT_A_MESSAGE = "The frame is not a message"

/**
 * The CBOR codec for contract version 1. A frame is one CBOR item, except the first consumer frame, which has
 * the contract version in front of it, see [MessageFrame]. [cborFrameProblem] says what is refused before decoding.
 */
internal class CborMessageCodec : MessageCodec by VersionedMessageCodec(format = CborWireFormat)

@OptIn(ExperimentalSerializationApi::class)
private object CborWireFormat : WireFormat {
    private val cbor = Cbor { alwaysUseByteString = true }

    override fun <T> encode(strategy: SerializationStrategy<T>, value: T): ByteArray =
        cbor.encodeToByteArray(serializer = strategy, value = value)

    override fun <T> decode(strategy: DeserializationStrategy<T>, payload: ByteArray): T {
        if (cborFrameProblem(frame = payload) != null) throw MessageDecodingException(message = NOT_A_MESSAGE)
        return try {
            cbor.decodeFromByteArray(deserializer = strategy, bytes = payload)
        } catch (cause: IllegalArgumentException) {
            throw MessageDecodingException(message = NOT_A_MESSAGE, cause = cause)
        }
    }

    override fun isNestedTooDeeply(payload: ByteArray): Boolean =
        cborFrameProblem(frame = payload) == CborFrameProblem.TooDeep
}
