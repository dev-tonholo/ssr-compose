package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.producer.internal.Revisions
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead

/**
 * Turns the reads of one hosted screen into the frames to send, numbering each document with [revisions] and keeping
 * [records] up to date with it. Not safe for concurrent use.
 */
internal class FrameNumbering(private val revisions: Revisions, private val records: ComponentRecords) {
    private var lastFrame: ScreenFrame? = null

    /** The frame to send for [read], or null when it would repeat what the last frame says. */
    fun frameToSend(read: ScreenRead): ScreenFrame? {
        val frame = when (read) {
            is ScreenRead.Document -> read.toSentFrame()
            is ScreenRead.NotSendable -> ScreenFrame.NotSendable(reason = read.reason).takeIf { it != lastFrame }
        }
        if (frame != null) lastFrame = frame
        return frame
    }

    private fun ScreenRead.Document.toSentFrame(): ScreenFrame.Sent? {
        records.show(components = components)
        val pending = records.pending
        val last = lastFrame as? ScreenFrame.Sent
        if (last != null && last.document == document && last.pending == pending) return null
        val revision = revisions.next()
        records.numbered(revision = revision)
        return ScreenFrame.Sent(revision = revision, document = document, pending = pending)
    }
}
