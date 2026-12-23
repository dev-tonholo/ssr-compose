@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import java.io.File

private const val RECORDING_FOLDER_PROPERTY = "ssrcompose.showcase.recording"
private const val DELIVERY_FILE = "delivery.recording"
private const val FRAME_SEPARATOR = "\n"
private const val CAUSE_SEPARATOR = "\t"
private val recordingCodec = MessageCodec.json()

/**
 * The frames of the sample delivery session, in the folder both sample builds read. Each line holds what made the
 * producer send the frame, a tab and the message as JSON text, so that a change can be reviewed. The app replays
 * them through its own bindings. See the README of that folder to record them again.
 */
internal object ShowcaseRecording {
    private val file: File
        get() = File(checkNotNull(value = System.getProperty(RECORDING_FOLDER_PROPERTY)))
            .resolve(relative = DELIVERY_FILE)

    fun read(): List<RecordedFrame> = file.readLines().map { line ->
        RecordedFrame(
            cause = FrameCause.valueOf(value = line.substringBefore(delimiter = CAUSE_SEPARATOR)),
            bytes = codec.encode(message = line.recordedMessage()),
        )
    }

    fun write(frames: List<RecordedFrame>) {
        val lines = frames.map { "${it.cause}$CAUSE_SEPARATOR${it.message.recordedText()}" }
        require(lines.none { it.lines().size > 1 }) { "a frame must fit on one line" }
        file.writeText(text = lines.joinToString(separator = FRAME_SEPARATOR, postfix = FRAME_SEPARATOR))
    }

    private fun String.recordedMessage(): ProducerMessage = recordingCodec.decodeProducerMessage(
        frame = substringAfter(delimiter = CAUSE_SEPARATOR).encodeToByteArray(),
    )

    private fun ProducerMessage.recordedText(): String = recordingCodec.encode(message = this).decodeToString()
}
