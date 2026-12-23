package dev.tonholo.ssrcompose.core.message.internal

private const val BREAK = 0xFF
private const val MAJOR_SHIFT = 5
private const val INFO_MASK = 0x1F
private const val INDEFINITE_INFO = 31
private const val BYTE_MASK = 0xFF

private val INLINE_ARGUMENTS = 0..23
private val ARGUMENT_INFOS = 24..27

/**
 * Walks the heads of a CBOR frame. It never reads or skips past the end. After [next] returns true, [major],
 * [argument], [isIndefinite] and [isBreak] describe the head it read.
 */
internal class CborHeadReader(private val frame: ByteArray) {
    private var initial = 0

    var position = 0
        private set

    /** The argument of the head as unsigned bits. It holds nothing when [isIndefinite] is true. */
    var argument = 0L
        private set

    val major: Int get() = initial shr MAJOR_SHIFT

    /** True for an indefinite length and for the break code. */
    val isIndefinite: Boolean get() = initial and INFO_MASK == INDEFINITE_INFO

    val isBreak: Boolean get() = initial == BREAK

    val left: Int get() = frame.size - position

    /** Reads the next head, or returns false when the frame ends inside it or it is not valid CBOR. */
    fun next(): Boolean {
        if (left == 0) return false
        initial = frame[position++].toInt() and BYTE_MASK
        return when (val info = initial and INFO_MASK) {
            in INLINE_ARGUMENTS -> {
                argument = info.toLong()
                true
            }

            in ARGUMENT_INFOS -> readArgument(bytes = 1 shl (info - ARGUMENT_INFOS.first))

            else -> isIndefinite
        }
    }

    /** Skips [length] bytes of content, or returns false when the frame has fewer left. */
    fun skip(length: Long): Boolean {
        val fits = length in 0..left
        if (fits) position += length.toInt()
        return fits
    }

    /** Goes back to an earlier [position]. The head stays the last one read. */
    fun returnTo(position: Int) {
        this.position = position
    }

    private fun readArgument(bytes: Int): Boolean {
        if (bytes > left) return false
        var number = 0L
        repeat(times = bytes) {
            number = (number shl Byte.SIZE_BITS) or (frame[position++].toLong() and BYTE_MASK.toLong())
        }
        argument = number
        return true
    }
}
