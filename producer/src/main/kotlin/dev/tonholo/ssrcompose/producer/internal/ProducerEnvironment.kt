package dev.tonholo.ssrcompose.producer.internal

import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.internal.admission.ProducerCodecs
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers

/**
 * Runtime dependencies for [Producer] sessions, replaceable in tests.
 */
internal class ProducerEnvironment(
    val codecs: Map<ContractVersion, MessageCodec> = ProducerCodecs.byContractVersion,
    val sessionContext: CoroutineContext = Dispatchers.Default,
)
