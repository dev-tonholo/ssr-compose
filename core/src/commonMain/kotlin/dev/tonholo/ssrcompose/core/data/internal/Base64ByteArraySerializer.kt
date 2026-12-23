package dev.tonholo.ssrcompose.core.data.internal

import kotlin.io.encoding.Base64
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.builtins.ByteArraySerializer
import kotlinx.serialization.cbor.CborDecoder
import kotlinx.serialization.cbor.CborEncoder
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Bytes as they are in CBOR, which has a type for them, and as Base64 text in any other format. */
@OptIn(ExperimentalSerializationApi::class)
internal object Base64ByteArraySerializer : KSerializer<ByteArray> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor(serialName = "Base64Bytes", kind = PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ByteArray) {
        if (encoder is CborEncoder) {
            encoder.encodeSerializableValue(serializer = ByteArraySerializer(), value = value)
        } else {
            encoder.encodeString(value = Base64.encode(source = value))
        }
    }

    override fun deserialize(decoder: Decoder): ByteArray =
        if (decoder is CborDecoder) {
            decoder.decodeSerializableValue(deserializer = ByteArraySerializer())
        } else {
            Base64.decode(source = decoder.decodeString())
        }
}
