package dev.tonholo.ssrcompose.core.font.internal

import dev.tonholo.ssrcompose.core.font.FontBundleException

private const val TAG_SIZE = 4
private const val TABLE_COUNT_OFFSET = 4
private const val TABLE_LIST_OFFSET = 12
private const val TABLE_RECORD_SIZE = 16
private const val BYTE_MASK = 0xFF

private const val TRUE_TYPE_TAG = "\u0000\u0001\u0000\u0000"
private const val OPEN_TYPE_TAG = "OTTO"
private const val APPLE_TRUE_TYPE_TAG = "true"
private const val COLLECTION_TAG = "ttcf"
private const val VARIATIONS_TAG = "fvar"

private const val NOT_A_FONT = "It is not a TTF or OTF font."
private const val COLLECTION = "It is a font collection."
private const val CUT_SHORT = "It is too short for its table list, so it is not a whole font."
private const val VARIABLE = "It is a variable font."
private const val ACTION = "Use one static TTF or OTF file per weight."

/** Refuses all but a single font with no `fvar` table, reading only the OpenType header and table list. */
internal fun requireStaticOpenType(bytes: ByteArray) {
    requireSingleFont(bytes = bytes)
    requireFont(condition = bytes.size >= TABLE_LIST_OFFSET, problem = CUT_SHORT)
    val tableCount = bytes.unsignedShortAt(offset = TABLE_COUNT_OFFSET)
    requireFont(condition = bytes.size >= TABLE_LIST_OFFSET + tableCount * TABLE_RECORD_SIZE, problem = CUT_SHORT)
    val isVariable = (0 until tableCount).any { table ->
        bytes.hasTagAt(offset = TABLE_LIST_OFFSET + table * TABLE_RECORD_SIZE, tag = VARIATIONS_TAG)
    }
    requireFont(condition = !isVariable, problem = VARIABLE)
}

private fun requireSingleFont(bytes: ByteArray) {
    requireFont(condition = bytes.size >= TAG_SIZE, problem = NOT_A_FONT)
    requireFont(condition = !bytes.hasTagAt(offset = 0, tag = COLLECTION_TAG), problem = COLLECTION)
    val isSingleFont = listOf(TRUE_TYPE_TAG, OPEN_TYPE_TAG, APPLE_TRUE_TYPE_TAG)
        .any { tag -> bytes.hasTagAt(offset = 0, tag = tag) }
    requireFont(condition = isSingleFont, problem = NOT_A_FONT)
}

private fun requireFont(condition: Boolean, problem: String) {
    if (!condition) {
        throw FontBundleException(message = "$problem $ACTION")
    }
}

private fun ByteArray.hasTagAt(offset: Int, tag: String): Boolean =
    tag.indices.all { index -> (this[offset + index].toInt() and BYTE_MASK) == tag[index].code }

private fun ByteArray.unsignedShortAt(offset: Int): Int =
    ((this[offset].toInt() and BYTE_MASK) shl Byte.SIZE_BITS) or (this[offset + 1].toInt() and BYTE_MASK)
