package dev.tonholo.ssrcompose.producer.internal.admission

import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.message.MessageCodec

/**
 * Codecs supported by the producer library, keyed by [ContractVersion].
 */
internal object ProducerCodecs {
    private val jsonCodec: MessageCodec = MessageCodec.json()

    val byContractVersion: Map<ContractVersion, MessageCodec> = mapOf(
        jsonCodec.contractVersion to jsonCodec,
    )
}
