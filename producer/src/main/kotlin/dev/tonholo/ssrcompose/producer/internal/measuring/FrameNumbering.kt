package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.producer.internal.Revisions
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead

/**
 * Turns the reads of one hosted screen into the frames to send, numbering each document with [revisions] and keeping
 * [records] up to date with it. Not safe for concurrent use.
 */
internal class FrameNumbering(
    private val revisions: Revisions,
    private val records: ComponentRecords,
    private val rounds: MeasuringRounds? = null,
) {
    private var lastFrame: ScreenFrame? = null

    /**
     * The frame to send for [read], or null when there is nothing new to say. A read is new when its document or its
     * pending flag differs from the last frame's, or when a component it shows has an input that no frame has numbered:
     * a report is checked against the number of the frame that first showed the input.
     */
    fun frameToSend(read: ScreenRead): ScreenFrame? {
        val frame = when (read) {
            is ScreenRead.Document -> read.toSentFrame()
            is ScreenRead.NotSendable -> ScreenFrame.NotSendable(reason = read.reason).takeIf { it != lastFrame }
            is ScreenRead.OtherCatalog -> ScreenFrame
                .OtherCatalog(component = read.component, bridge = read.bridge)
                .takeIf { it != lastFrame }
        }
        if (frame != null) lastFrame = frame
        return frame
    }

    private fun ScreenRead.Document.toSentFrame(): ScreenFrame.Sent? {
        records.show(components = components)
        rounds?.pruneHeld(records = records)
        val pending = records.pending(holding = rounds?.isHolding == true)
        val last = lastFrame as? ScreenFrame.Sent
        val repeatsLast = last != null && last.document == document && last.pending == pending
        if (repeatsLast && !records.hasUnnumberedInput) return null
        val revision = revisions.next()
        records.numbered(revision = revision)
        rounds?.onFrameSent(pending = pending)
        return ScreenFrame.Sent(revision = revision, document = document, pending = pending)
    }
}
