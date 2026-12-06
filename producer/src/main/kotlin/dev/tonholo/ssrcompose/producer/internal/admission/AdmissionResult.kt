package dev.tonholo.ssrcompose.producer.internal.admission

import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.MessageCodec

/**
 * Outcome of inspecting a consumer's first frame before starting a session conversation.
 */
internal sealed interface AdmissionResult {
    /**
     * The consumer's introduction passed every check and can proceed with [codec].
     */
    data class Admitted(
        val introduction: Introduction,
        val codec: MessageCodec,
    ) : AdmissionResult

    /**
     * The consumer's introduction was rejected with [kind]; [introduction] is null when decoding failed.
     */
    data class Refusal(
        val kind: RefusalKind,
        val introduction: Introduction? = null,
    ) : AdmissionResult
}
