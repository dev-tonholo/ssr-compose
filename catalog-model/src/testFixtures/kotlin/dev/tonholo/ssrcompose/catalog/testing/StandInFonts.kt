package dev.tonholo.ssrcompose.catalog.testing

private const val STATIC_FONT_HEADER = "\u0000\u0001\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000"
private const val ONE_TABLE_HEADER = "\u0000\u0001\u0000\u0000\u0000\u0001\u0000\u0000\u0000\u0000\u0000\u0000"
private const val VARIATIONS_TABLE = "fvar"
private const val TABLE_RECORD_SIZE = 16

/** The text of a stand-in font file: the header of a font with no tables, then [text], so that files differ. */
fun staticFontText(text: String): String = STATIC_FONT_HEADER + text

/** The bytes of a stand-in variable font file: a header and the record of its only table, which makes it variable. */
fun variableFontBytes(): ByteArray =
    ONE_TABLE_HEADER.encodeToByteArray() + VARIATIONS_TABLE.encodeToByteArray().copyOf(newSize = TABLE_RECORD_SIZE)
