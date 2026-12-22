package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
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
    private var confirmedDocument: ScreenDocument? = null
    private var correctionFor: Long? = null

    fun deviceShowed(revision: Long) {
        val last = (lastFrame as? ScreenFrame.Sent)?.takeIf { it.pending && it.revision == revision } ?: return
        val confirmed = confirmedDocument ?: return
        lastFrame = last.copy(document = confirmed, pending = false)
        confirmedDocument = null
    }

    fun deviceNeedsCorrection(revision: Long) {
        correctionFor = revision
    }

    /**
     * The frame to send for [read], laid out with [fontVersion], or null when there is nothing new to say. A read is
     * new when its document, its pending flag or its font version differs from the last frame's, or when a component it
     * shows has an input that no frame has numbered: a report is checked against the number of the frame that first
     * showed the input.
     */
    fun frameToSend(read: ScreenRead, fontVersion: FontBundleVersion?): ScreenFrame? {
        val frame = when (read) {
            is ScreenRead.Document -> read.toSentFrame(fontVersion = fontVersion)
            is ScreenRead.NotSendable -> ScreenFrame
                .NotSendable(reason = read.reason, detail = read.detail)
                .takeIf { it != lastFrame }
            is ScreenRead.OtherCatalog -> ScreenFrame
                .OtherCatalog(component = read.component, bridge = read.bridge)
                .takeIf { it != lastFrame }
        }
        if (frame != null) {
            lastFrame = frame
            confirmedDocument = (frame as? ScreenFrame.Sent)?.takeIf { it.pending }
                ?.document?.withEveryComponentMeasured()
        }
        return frame
    }

    private fun ScreenRead.Document.toSentFrame(fontVersion: FontBundleVersion?): ScreenFrame.Sent? {
        records.show(components = components)
        rounds?.pruneHeld(records = records)
        val pending = records.pending(holding = rounds?.isHolding == true)
        val last = lastFrame as? ScreenFrame.Sent
        val repeatsLast = last != null && last.document == document && last.pending == pending &&
            last.fontVersion == fontVersion
        val needsCorrection = correctionFor != null && correctionFor == last?.revision
        correctionFor = null
        if (repeatsLast && !needsCorrection && !records.hasUnnumberedInput) return null
        val revision = revisions.next()
        records.numbered(revision = revision)
        if (!pending) rounds?.onFrameShown()
        return ScreenFrame.Sent(revision = revision, document = document, pending = pending, fontVersion = fontVersion)
    }
}
