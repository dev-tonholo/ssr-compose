package dev.tonholo.ssrcompose.samples.app.harness

import java.io.File
import java.io.RandomAccessFile

private const val RESIDENT_KEY = "VmRSS:"
private const val STATUS_CAPACITY_BYTES = 8 * 1_024
private const val DECIMAL_BASE = 10

internal const val NO_RESIDENT_SIZE = -1L

/** The `VmRSS` of a process status text in kilobytes, or [NO_RESIDENT_SIZE] when the text has none. */
internal fun residentKilobytes(status: CharSequence): Long {
    var index = 0
    while (index < status.length && !status.hasResidentLineAt(index = index)) index++
    index += RESIDENT_KEY.length
    while (index < status.length && (status[index] == ' ' || status[index] == '\t')) index++
    var kilobytes = NO_RESIDENT_SIZE
    while (index < status.length && status[index] in '0'..'9') {
        kilobytes = maxOf(kilobytes, 0L) * DECIMAL_BASE + (status[index] - '0')
        index++
    }
    return kilobytes
}

private fun CharSequence.hasResidentLineAt(index: Int) =
    (index == 0 || this[index - 1] == '\n') && startsWith(prefix = RESIDENT_KEY, startIndex = index)

/** Reads the resident memory of this process. Every reading reuses the same open file and buffer. */
internal class ResidentMemoryReader(file: File = File("/proc/self/status")) : AutoCloseable {
    private val source = RandomAccessFile(file, "r")
    private val status = AsciiBuffer(capacity = STATUS_CAPACITY_BYTES)

    fun kilobytes(): Long {
        source.seek(0)
        status.fill(source = source)
        val kilobytes = residentKilobytes(status = status)
        check(kilobytes != NO_RESIDENT_SIZE) { "No $RESIDENT_KEY in the process status" }
        return kilobytes
    }

    override fun close() = source.close()
}

private class AsciiBuffer(capacity: Int) : CharSequence {
    private val bytes = ByteArray(size = capacity)

    override var length = 0
        private set

    fun fill(source: RandomAccessFile) {
        length = 0
        do {
            val count = source.read(bytes, length, bytes.size - length)
            if (count > 0) length += count
        } while (count > 0)
    }

    override fun get(index: Int) = bytes[index].toInt().toChar()

    override fun subSequence(startIndex: Int, endIndex: Int) =
        String(bytes, startIndex, endIndex - startIndex, Charsets.US_ASCII)
}
