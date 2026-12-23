package dev.tonholo.ssrcompose.core.message

/** Writes CBOR items by hand, so a test can send what no encoder of ours writes. */
internal object CborBytes {
    const val BREAK = 0xFF
    const val FALSE = 0xF4
    const val NULL = 0xF6
    const val INDEFINITE_ARRAY = 0x9F
    const val INDEFINITE_MAP = 0xBF
    const val INDEFINITE_TEXT = 0x7F
    private const val TEXT = 0x60
    private const val ARRAY = 0x80
    private const val MAP = 0xA0
    private const val SHORT_LIMIT = 24
    private const val FLOAT = 0xFA
    private const val DOUBLE = 0xFB
    private const val LONG = 0x1B

    fun bytes(vararg values: Int): ByteArray = ByteArray(size = values.size) { index -> values[index].toByte() }

    fun text(value: String): ByteArray {
        val encoded = value.encodeToByteArray()
        require(encoded.size < SHORT_LIMIT)
        return bytes(TEXT + encoded.size) + encoded
    }

    fun number(value: Int): ByteArray = bytes(value)

    fun long(value: Long): ByteArray = bytes(LONG) + bigEndian(value = value)

    fun float(value: Float): ByteArray =
        bytes(FLOAT) + bigEndian(value = value.toRawBits().toLong()).copyOfRange(Int.SIZE_BYTES, Long.SIZE_BYTES)

    fun double(value: Double): ByteArray = bytes(DOUBLE) + bigEndian(value = value.toRawBits())

    fun array(vararg items: ByteArray): ByteArray = join(head = bytes(ARRAY + items.size), items = items.asList())

    fun map(vararg entries: Pair<String, ByteArray>): ByteArray = join(
        head = bytes(MAP + entries.size),
        items = entries.map { (key, value) -> text(value = key) + value },
    )

    fun sealed(type: String, vararg entries: Pair<String, ByteArray>): ByteArray =
        array(text(value = type), map(*entries))

    /** [levels] copies of [open], then [middle], then as many copies of [close]. */
    fun nested(levels: Int, open: ByteArray, middle: ByteArray, close: ByteArray = ByteArray(size = 0)): ByteArray {
        val result = ByteArray(size = levels * (open.size + close.size) + middle.size)
        repeat(times = levels) { level -> open.copyInto(destination = result, destinationOffset = level * open.size) }
        middle.copyInto(destination = result, destinationOffset = levels * open.size)
        val tail = levels * open.size + middle.size
        repeat(times = levels) { level ->
            close.copyInto(destination = result, destinationOffset = tail + level * close.size)
        }
        return result
    }

    private fun bigEndian(value: Long): ByteArray = ByteArray(size = Long.SIZE_BYTES) { index ->
        (value ushr (Long.SIZE_BITS - Byte.SIZE_BITS * (index + 1))).toByte()
    }

    private fun join(head: ByteArray, items: List<ByteArray>): ByteArray =
        items.fold(initial = head) { joined, item -> joined + item }
}

/** A copy with the one place that holds [old] holding [new], which must be as long. */
internal fun ByteArray.replacing(old: ByteArray, new: ByteArray): ByteArray {
    require(old.size == new.size)
    val start = (0..size - old.size).single { from -> copyOfRange(from, from + old.size).contentEquals(old) }
    return copyOf().also { new.copyInto(destination = it, destinationOffset = start) }
}
