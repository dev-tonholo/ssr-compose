package dev.tonholo.ssrcompose.core.message.internal

import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.MessageFrame
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.serialization.DeserializationStrategy

/** The rules of contract version 1 that hold for every [WireFormat]. */
internal class VersionedMessageCodec(private val format: WireFormat) : MessageCodec {
    override val contractVersion: ContractVersion = ContractVersion(value = 1)

    override fun encodeFirstFrame(introduce: ConsumerMessage.Introduce): ByteArray =
        MessageFrame.withContractVersion(version = contractVersion, payload = encode(message = introduce))

    override fun decodeFirstFrame(frame: ByteArray): ConsumerMessage.Introduce {
        val prefixVersion = requireContractVersion(version = MessageFrame.readContractVersion(frame = frame))
        val payload = MessageFrame.payloadOf(firstFrame = frame)
        val message = decode(strategy = ConsumerMessage.serializer(), payload = payload)
        return requireSameContractVersion(introduce = asIntroduce(message = message), prefixVersion = prefixVersion)
    }

    private fun requireContractVersion(version: ContractVersion): ContractVersion {
        if (version != contractVersion) {
            throw MessageDecodingException(message = "This codec reads contract version ${contractVersion.value}")
        }
        return version
    }

    private fun asIntroduce(message: ConsumerMessage): ConsumerMessage.Introduce =
        message as? ConsumerMessage.Introduce
            ?: throw MessageDecodingException(message = "The first frame must be an Introduce")

    private fun requireSameContractVersion(
        introduce: ConsumerMessage.Introduce,
        prefixVersion: ContractVersion,
    ): ConsumerMessage.Introduce {
        if (introduce.introduction.contractVersion != prefixVersion) {
            throw MessageDecodingException(message = "The contract version differs inside the first frame")
        }
        return introduce
    }

    override fun encode(message: ConsumerMessage): ByteArray =
        format.encode(strategy = ConsumerMessage.serializer(), value = message)

    override fun encode(message: ProducerMessage): ByteArray =
        format.encode(strategy = ProducerWireMessage.serializer(), value = message.toWire())

    override fun decodeConsumerMessage(frame: ByteArray): ConsumerMessage {
        val message = decode(strategy = ConsumerMessage.serializer(), payload = frame)
        if (message is ConsumerMessage.Introduce) {
            throw MessageDecodingException(message = "An Introduce is only valid as the first frame")
        }
        return message
    }

    override fun decodeProducerMessage(frame: ByteArray): ProducerMessage =
        decode(strategy = ProducerWireMessage.serializer(), payload = frame).toMessage()

    override fun isNestedTooDeeply(frame: ByteArray): Boolean = format.isNestedTooDeeply(payload = frame)

    private fun <T> decode(strategy: DeserializationStrategy<T>, payload: ByteArray): T =
        format.decode(strategy = strategy, payload = payload)
}
