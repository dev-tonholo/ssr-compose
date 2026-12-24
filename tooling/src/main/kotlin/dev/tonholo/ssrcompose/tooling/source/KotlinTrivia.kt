package dev.tonholo.ssrcompose.tooling.source

private const val BYTE_ORDER_MARK = '\uFEFF'
private const val LINE_COMMENT = "//"
private const val COMMENT_START = "/*"
private const val COMMENT_END = "*/"

/** Skips blank space, semicolons and comments. */
internal fun CharCursor.skipTrivia() {
    while (true) {
        val char = peek() ?: return
        when {
            char.isWhitespace() || char == ';' || char == BYTE_ORDER_MARK -> next()
            startsWith(text = LINE_COMMENT) -> skipLine()
            startsWith(text = COMMENT_START) -> skipBlockComment()
            else -> return
        }
    }
}

internal fun CharCursor.skipLine() {
    while (true) {
        val char = next() ?: return
        if (char == '\n') return
    }
}

/** Block comments nest in Kotlin. */
private fun CharCursor.skipBlockComment() {
    var depth = 0
    do {
        when {
            eat(text = COMMENT_START) -> depth++
            eat(text = COMMENT_END) -> depth--
            else -> next() ?: return
        }
    } while (depth > 0)
}
