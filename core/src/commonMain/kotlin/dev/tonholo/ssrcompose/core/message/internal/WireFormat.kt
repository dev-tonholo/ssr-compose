package dev.tonholo.ssrcompose.core.message.internal

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy

/** How a payload is written as bytes and read back. */
internal interface WireFormat {
    fun <T> encode(strategy: SerializationStrategy<T>, value: T): ByteArray

    /** Every failure is a `MessageDecodingException`. */
    fun <T> decode(strategy: DeserializationStrategy<T>, payload: ByteArray): T

    fun isNestedTooDeeply(payload: ByteArray): Boolean
}
