package dev.tonholo.ssrcompose.tooling.source

private const val RAW_QUOTE = "\"\"\""
private const val QUOTE = "\""
private const val OPENING = "([{<"
private const val CLOSING = ")]}>"

/** Skips from an opening bracket to the bracket that closes it, over any comment and literal in between. */
internal fun CharCursor.skipBalanced() {
    var depth = 0
    do {
        skipTrivia()
        val char = peek() ?: return
        when {
            char == '"' || char == '$' -> skipString()
            char == '\'' -> skipQuoted(quote = '\'')
            char == '`' -> skipQuoted(quote = '`')
            else -> {
                if (char in OPENING) depth++
                if (char in CLOSING) depth--
                next()
            }
        }
    } while (depth > 0)
}

private fun CharCursor.skipQuoted(quote: Char) {
    next()
    while (true) {
        val char = next() ?: return
        if (char == quote) return
        if (char == '\\') next()
    }
}

private fun CharCursor.countDollars(): Int {
    var count = 0
    while (eat(text = "$")) count++
    return count
}

/** A string with dollars before it, such as `$$"..."`, needs that many to open a template. */
private fun CharCursor.skipString() {
    val templateDollars = countDollars().coerceAtLeast(minimumValue = 1)
    val isRaw = eat(text = RAW_QUOTE)
    if (!isRaw && !eat(text = QUOTE)) return
    val end = if (isRaw) RAW_QUOTE else QUOTE
    while (!eat(text = end)) {
        when (peek() ?: return) {
            '$' -> skipTemplate(templateDollars = templateDollars)
            '\\' -> repeat(times = if (isRaw) 1 else 2) { next() }
            else -> next()
        }
    }
    while (isRaw && eat(text = QUOTE)) Unit
}

private fun CharCursor.skipTemplate(templateDollars: Int) {
    if (countDollars() >= templateDollars && peek() == '{') skipBalanced()
}
