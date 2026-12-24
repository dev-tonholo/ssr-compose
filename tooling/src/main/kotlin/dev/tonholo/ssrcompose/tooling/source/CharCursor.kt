package dev.tonholo.ssrcompose.tooling.source

import java.io.Reader

private const val END_OF_STREAM = -1

/** Reads characters one at a time, with as much lookahead as a caller asks for. */
internal class CharCursor(private val reader: Reader) {
    private val ahead = ArrayDeque<Char>()

    fun peek(offset: Int = 0): Char? {
        while (ahead.size <= offset) {
            val read = reader.read()
            if (read == END_OF_STREAM) return null
            ahead.addLast(read.toChar())
        }
        return ahead[offset]
    }

    fun next(): Char? = peek()?.also { ahead.removeFirst() }

    fun startsWith(text: String): Boolean = text.indices.all { peek(offset = it) == text[it] }

    fun eat(text: String): Boolean {
        val found = startsWith(text = text)
        if (found) repeat(times = text.length) { next() }
        return found
    }
}
