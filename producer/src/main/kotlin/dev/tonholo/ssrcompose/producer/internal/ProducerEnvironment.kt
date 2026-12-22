package dev.tonholo.ssrcompose.producer.internal

import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.internal.admission.ProducerCodecs
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Runtime dependencies for [Producer] sessions, replaceable in tests.
 */
internal class ProducerEnvironment(
    val textLayout: ServerTextLayout,
    val heldFonts: HeldFonts = HeldFonts.Empty,
    val codecs: Map<ContractVersion, MessageCodec> = ProducerCodecs.byContractVersion,
    val sessionContext: CoroutineContext = Dispatchers.Default,
    val sceneContext: CoroutineDispatcher? = null,
    val measuringClock: TimeSource = TimeSource.Monotonic,
)
