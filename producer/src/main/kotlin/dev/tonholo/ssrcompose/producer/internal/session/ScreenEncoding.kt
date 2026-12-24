package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.PatchDoesNotFitException
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import dev.tonholo.ssrcompose.core.message.MAX_NESTING_DEPTH
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame

/** A document the device is to hold, with the bytes of the frames that build it. */
internal data class HeldScreen(
    val revision: Long,
    val indexed: IndexedDocument,
    val builtBytes: BuiltBytes,
    val fontVersion: FontBundleVersion?,
)

/** A new document as the message that carries it, or why it cannot be sent. */
internal sealed interface EncodedScreen {
    sealed interface Sendable : EncodedScreen {
        val frame: ByteArray
        val screen: HeldScreen
        val pending: Boolean
    }

    class Patch(
        override val frame: ByteArray,
        override val screen: HeldScreen,
        override val pending: Boolean,
    ) : Sendable

    class Whole(
        override val frame: ByteArray,
        override val screen: HeldScreen,
        override val pending: Boolean,
    ) : Sendable

    data class Refused(val reason: String) : EncodedScreen
}

/** Chooses between a patch from what the device shows and the whole screen. */
internal class ScreenEncoding(
    private val codec: MessageCodec,
    private val documentBytes: Int,
    private val findChanges: (ScreenDocument, ScreenDocument) -> DocumentPatch? = ::changesBetween,
) {
    /**
     * [frame] as a patch from [base], or as the whole screen called [name] when there is no base or a patch may not be
     * sent. Only the whole screen can be refused.
     */
    fun encode(name: String, frame: ScreenFrame.Sent, base: HeldScreen?): EncodedScreen =
        base?.let { patch(frame = frame, base = it) } ?: whole(name = name, frame = frame)

    private fun patch(frame: ScreenFrame.Sent, base: HeldScreen): EncodedScreen.Patch? {
        if (frame.fontVersion != base.fontVersion) return null
        val patch = findChanges(base.indexed.document, frame.document)?.let { changes ->
            checked(base = base.indexed, changes = changes, expected = frame.document)
                ?.let { patched -> encoded(frame = frame, base = base, changes = changes, patched = patched) }
        }
        return patch?.takeIf { mayCarry(encoded = it.frame, builtBytes = it.screen.builtBytes) }
    }

    private fun encoded(
        frame: ScreenFrame.Sent,
        base: HeldScreen,
        changes: DocumentPatch,
        patched: IndexedDocument,
    ): EncodedScreen.Patch {
        val message = ProducerMessage.ScreenPatch(
            revision = frame.revision,
            base = base.revision,
            pending = frame.pending,
            content = changes,
        )
        val encoded = codec.encode(message = message)
        val screen = HeldScreen(
            revision = frame.revision,
            indexed = patched,
            builtBytes = base.builtBytes.plusPatch(frameBytes = encoded.size),
            fontVersion = frame.fontVersion,
        )
        return EncodedScreen.Patch(frame = encoded, screen = screen, pending = frame.pending)
    }

    /** [base] with [changes] put on it, or null when that is not [expected]. */
    private fun checked(base: IndexedDocument, changes: DocumentPatch, expected: ScreenDocument): IndexedDocument? {
        val result = try {
            base.patched(patch = changes).indexed
        } catch (_: PatchDoesNotFitException) {
            null
        }
        return result?.takeIf {
            it.document == expected && slotOrders(root = it.document.root) == slotOrders(root = expected.root)
        }
    }

    private fun mayCarry(encoded: ByteArray, builtBytes: BuiltBytes): Boolean = builtBytes.isWithinLimit &&
        builtBytes.total <= documentBytes &&
        !codec.isNestedTooDeeply(frame = encoded)

    private fun whole(name: String, frame: ScreenFrame.Sent): EncodedScreen {
        val message = ProducerMessage.Screen(
            screen = name,
            revision = frame.revision,
            pending = frame.pending,
            content = frame.document,
            fontVersion = frame.fontVersion,
        )
        val encoded = codec.encode(message = message)
        val refusal = codec.refusalFor(encoded = encoded, documentBytes = documentBytes)
        if (refusal != null) return EncodedScreen.Refused(reason = refusal)
        val screen = HeldScreen(
            revision = frame.revision,
            indexed = IndexedDocument.of(document = frame.document),
            builtBytes = BuiltBytes(screen = encoded.size.toLong()),
            fontVersion = frame.fontVersion,
        )
        return EncodedScreen.Whole(frame = encoded, screen = screen, pending = frame.pending)
    }
}

/** The names of the slots of each component under [root], in order, which equality of documents ignores. */
private fun slotOrders(root: DocumentNode): List<List<String>> = buildList {
    val pending = ArrayDeque<DocumentNode>()
    pending.add(element = root)
    while (pending.isNotEmpty()) {
        val node = pending.removeLast()
        if (node is DocumentNode.Component) add(element = node.slots.keys.toList())
        node.childLists().forEach { list -> pending.addAll(elements = list.nodes) }
    }
}

/** Why the whole screen in [encoded] cannot be sent, or null when it can. */
internal fun MessageCodec.refusalFor(encoded: ByteArray, documentBytes: Int): String? = when {
    encoded.size > documentBytes -> "a document larger than $documentBytes bytes"
    isNestedTooDeeply(frame = encoded) ->
        "a document nested deeper than $MAX_NESTING_DEPTH levels; boxes, slots and list values all add levels"
    else -> null
}
