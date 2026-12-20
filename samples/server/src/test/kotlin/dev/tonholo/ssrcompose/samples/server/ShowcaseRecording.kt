package dev.tonholo.ssrcompose.samples.server

import java.io.File

private const val RECORDING_FOLDER_PROPERTY = "ssrcompose.showcase.recording"
private const val DELIVERY_FILE = "delivery.recording"
private const val FRAME_SEPARATOR = "\n"
private const val CAUSE_SEPARATOR = "\t"

/**
 * The frames of the sample delivery session, in the folder both sample builds read. Each line holds what made the
 * producer send the frame, a tab and the JSON frame. The app replays them through its own bindings. See the README
 * of that folder to record them again.
 */
internal object ShowcaseRecording {
    private val file: File
        get() = File(checkNotNull(value = System.getProperty(RECORDING_FOLDER_PROPERTY)))
            .resolve(relative = DELIVERY_FILE)

    fun read(): List<RecordedFrame> = file.readLines().map { line ->
        RecordedFrame(
            cause = FrameCause.valueOf(value = line.substringBefore(delimiter = CAUSE_SEPARATOR)),
            bytes = line.substringAfter(delimiter = CAUSE_SEPARATOR).encodeToByteArray(),
        )
    }

    fun write(frames: List<RecordedFrame>) {
        val lines = frames.map { "${it.cause}$CAUSE_SEPARATOR${it.bytes.decodeToString()}" }
        require(lines.none { it.lines().size > 1 }) { "a frame must fit on one line" }
        file.writeText(text = lines.joinToString(separator = FRAME_SEPARATOR, postfix = FRAME_SEPARATOR))
    }
}
