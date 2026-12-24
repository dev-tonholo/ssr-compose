package dev.tonholo.ssrcompose.core.message.internal

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
internal sealed interface ProducerWireMessage {
    @Serializable
    @SerialName("Accepted")
    data class Accepted(val contractVersion: ContractVersion) : ProducerWireMessage

    @Serializable
    @SerialName("Refused")
    data class Refused(val kind: RefusalKind, val reason: String) : ProducerWireMessage

    @Serializable
    @SerialName("Screen")
    data class Screen(
        val screen: String,
        val revision: Long,
        val pending: Boolean,
        val fontVersion: FontBundleVersion? = null,
        val content: ScreenDocument,
    ) : ProducerWireMessage

    @Serializable
    @SerialName("ScreenPatch")
    data class ScreenPatch(
        val revision: Long,
        val base: Long,
        val pending: Boolean,
        val nodes: List<DocumentNode> = emptyList(),
        val lists: List<ChildListPatch> = emptyList(),
    ) : ProducerWireMessage {
        /** Built while the frame is decoded, so a patch that breaks a rule fails inside the codec. */
        @Transient
        val content: DocumentPatch = DocumentPatch(nodes = nodes, lists = lists)
    }

    @Serializable
    @SerialName("ScreenUnavailable")
    data class ScreenUnavailable(val screen: String, val reason: String) : ProducerWireMessage
}

internal fun ProducerMessage.toWire(): ProducerWireMessage = when (this) {
    is ProducerMessage.Answered -> answer.toWire()
    is ProducerMessage.Screen -> ProducerWireMessage.Screen(
        screen = screen,
        revision = revision,
        pending = pending,
        fontVersion = fontVersion,
        content = content,
    )
    is ProducerMessage.ScreenPatch -> ProducerWireMessage.ScreenPatch(
        revision = revision,
        base = base,
        pending = pending,
        nodes = content.nodes,
        lists = content.lists,
    )
    is ProducerMessage.ScreenUnavailable ->
        ProducerWireMessage.ScreenUnavailable(screen = screen, reason = reason)
}

private fun Answer.toWire(): ProducerWireMessage = when (this) {
    is Answer.Accepted -> ProducerWireMessage.Accepted(contractVersion = contractVersion)
    is Answer.Refused -> ProducerWireMessage.Refused(kind = kind, reason = reason)
}

internal fun ProducerWireMessage.toMessage(): ProducerMessage = when (this) {
    is ProducerWireMessage.Accepted ->
        ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = contractVersion))
    is ProducerWireMessage.Refused ->
        ProducerMessage.Answered(answer = Answer.Refused(kind = kind, reason = reason))
    is ProducerWireMessage.Screen -> ProducerMessage.Screen(
        screen = screen,
        revision = revision,
        pending = pending,
        fontVersion = fontVersion,
        content = content,
    )
    is ProducerWireMessage.ScreenPatch -> ProducerMessage.ScreenPatch(
        revision = revision,
        base = base,
        pending = pending,
        content = content,
    )
    is ProducerWireMessage.ScreenUnavailable ->
        ProducerMessage.ScreenUnavailable(screen = screen, reason = reason)
}
