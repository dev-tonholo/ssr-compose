package dev.tonholo.ssrcompose.producer.internal.admission

import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.message.MessageCodec

/**
 * Codecs supported by the producer library, keyed by [ContractVersion].
 */
internal object ProducerCodecs {
    val wireCodec: MessageCodec = MessageCodec.cbor()

    val byContractVersion: Map<ContractVersion, MessageCodec> = mapOf(
        wireCodec.contractVersion to wireCodec,
    )
}
