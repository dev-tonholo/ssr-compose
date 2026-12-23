package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.producer.internal.font.RobotoFace
import java.nio.ByteBuffer

private const val LOZENGE = 0x25CA
private const val TABLE_COUNT_AT = 4
private const val TABLE_RECORDS_AT = 12
private const val TABLE_RECORD_BYTES = 16
private const val TABLE_OFFSET_AT = 8
private const val TABLE_LENGTH_AT = 12
private const val CMAP_TAG = 0x636D6170
private const val SUBTABLE_OFFSET_AT = 8
private const val SEGMENT_BYTES_AT = 6
private const val END_CODES_AT = 14
private const val UNSIGNED_SHORT = 0xFFFF
private const val CMAP_VERSION: Short = 0
private const val ONE_SUBTABLE: Short = 1
private const val WINDOWS: Short = 3
private const val FULL_UNICODE: Short = 10
private const val CMAP_HEADER_BYTES = 12
private const val SEGMENTED_COVERAGE: Short = 12
private const val RESERVED: Short = 0
private const val ONE_GROUP_BYTES = 28
private const val ANY_LANGUAGE = 0

/** Roboto Regular with only [codePoint], which gets the glyph of the lozenge. Its `cmap` can hold any code point. */
internal fun robotoWithOnly(codePoint: Int): ByteArray {
    val bytes = RobotoFace.Regular.readBytes()
    val font = ByteBuffer.wrap(bytes)
    val records = (0 until font.getShort(TABLE_COUNT_AT)).map { TABLE_RECORDS_AT + it * TABLE_RECORD_BYTES }
    val cmapRecord = records.first { font.getInt(it) == CMAP_TAG }
    val cmap = cmapWithOnly(
        codePoint = codePoint,
        glyph = font.lozengeGlyph(cmap = font.getInt(cmapRecord + TABLE_OFFSET_AT)),
    )
    font.putInt(cmapRecord + TABLE_OFFSET_AT, bytes.size)
    font.putInt(cmapRecord + TABLE_LENGTH_AT, cmap.size)
    return bytes + cmap
}

private fun ByteBuffer.lozengeGlyph(cmap: Int): Int {
    val segments = cmap + getInt(cmap + SUBTABLE_OFFSET_AT)
    val segmentBytes = getShort(segments + SEGMENT_BYTES_AT).toInt()
    val starts = segments + END_CODES_AT + segmentBytes + Short.SIZE_BYTES
    val index = (0 until segmentBytes step Short.SIZE_BYTES).first { getChar(starts + it).code == LOZENGE }
    return (LOZENGE + getShort(starts + segmentBytes + index)) and UNSIGNED_SHORT
}

private fun cmapWithOnly(codePoint: Int, glyph: Int): ByteArray =
    ByteBuffer.allocate(CMAP_HEADER_BYTES + ONE_GROUP_BYTES)
        .putShort(CMAP_VERSION).putShort(ONE_SUBTABLE)
        .putShort(WINDOWS).putShort(FULL_UNICODE).putInt(CMAP_HEADER_BYTES)
        .putShort(SEGMENTED_COVERAGE).putShort(RESERVED).putInt(ONE_GROUP_BYTES).putInt(ANY_LANGUAGE)
        .putInt(1).putInt(codePoint).putInt(codePoint).putInt(glyph)
        .array()
