package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame

/** What the device of one session shows, and what was sent to it last. Not safe for concurrent use. */
internal class HeldDocument {
    /** The document a patch starts from, or null when the whole screen has to be sent. */
    var base: HeldScreen? = null
        private set
    private var latest: Unanswered? = null

    /** [screen] left for the device and waits for its acknowledgement. */
    fun sent(screen: EncodedScreen.Sendable) {
        latest = Unanswered(
            screen = screen.screen,
            pending = screen.pending,
            isPatch = screen is EncodedScreen.Patch,
        )
    }

    /** The device answered the screen sent last. It is the base from now on only when the device [shown] it. */
    fun acknowledged(shown: Boolean) {
        val answered = latest ?: return
        latest = null
        if (!shown) return
        base = if (answered.pending) answered.screen.confirmed() else answered.screen
    }

    /**
     * The patch sent last did not fit on the device. Gives the frame to send whole, or null when what was sent last
     * was not a patch or this was already answered.
     */
    fun patchNotApplied(): ScreenFrame.Sent? {
        val refused = latest?.takeIf { it.isPatch } ?: return null
        latest = refused.copy(isPatch = false)
        base = null
        return ScreenFrame.Sent(
            revision = refused.screen.revision,
            document = refused.screen.indexed.document,
            pending = refused.pending,
            fontVersion = refused.screen.fontVersion,
        )
    }

    /** The screen was opened again, closed or refused, so the device holds nothing to start from. */
    fun clear() {
        base = null
        latest = null
    }

    private data class Unanswered(val screen: HeldScreen, val pending: Boolean, val isPatch: Boolean)
}

/** This screen with every component measured, as the device shows a pending one. */
private fun HeldScreen.confirmed(): HeldScreen {
    val unmeasured = indexed.nodesById.values
        .filterIsInstance<DocumentNode.Component>()
        .filterNot { it.measured }
        .map { it.measuredWithEmptySlots() }
    return copy(indexed = indexed.confirmedBy(entries = unmeasured))
}

private fun IndexedDocument.confirmedBy(entries: List<DocumentNode>): IndexedDocument =
    patched(patch = DocumentPatch(nodes = entries)).indexed

private fun DocumentNode.Component.measuredWithEmptySlots(): DocumentNode.Component =
    copy(measured = true, slots = slots.mapValues { [_, slot] -> slot.copy(nodes = emptyList()) })
