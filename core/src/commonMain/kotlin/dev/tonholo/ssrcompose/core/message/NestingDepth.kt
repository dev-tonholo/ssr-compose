package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/** The deepest nesting of JSON objects and arrays a frame may have. A list inside a list takes 2 levels, a slot 4. */
@InternalSsrComposeApi
public const val MAX_NESTING_DEPTH: Int = 128

private const val QUOTE = '"'.code.toByte()
private const val ESCAPE = '\\'.code.toByte()
private const val OBJECT_START = '{'.code.toByte()
private const val OBJECT_END = '}'.code.toByte()
private const val ARRAY_START = '['.code.toByte()
private const val ARRAY_END = ']'.code.toByte()

/** Whether a JSON frame nests objects and arrays deeper than [MAX_NESTING_DEPTH], so that decoding refuses it. */
@InternalSsrComposeApi
public fun isNestedTooDeeply(frame: ByteArray): Boolean {
    var depth = 0
    var index = 0
    while (index < frame.size) {
        when (frame[index]) {
            QUOTE -> index = frame.closingQuoteOf(openingQuote = index)
            OBJECT_START, ARRAY_START -> if (++depth > MAX_NESTING_DEPTH) return true
            OBJECT_END, ARRAY_END -> depth--
        }
        index++
    }
    return false
}

private fun ByteArray.closingQuoteOf(openingQuote: Int): Int {
    var index = openingQuote + 1
    while (index < size) {
        when (this[index]) {
            QUOTE -> return index
            ESCAPE -> index++
        }
        index++
    }
    return index
}
