package dev.tonholo.ssrcompose.tooling.source

private const val BYTE_ORDER_MARK = "\uFEFF"
private const val SHEBANG = "#!"
private const val PACKAGE_KEYWORD = "package"
private const val FILE_TARGET = "file"

/** The segments of the package of a Kotlin file, read from its start. A file with no package gives none. */
internal fun CharCursor.readPackageSegments(): List<String> {
    eat(text = BYTE_ORDER_MARK)
    if (startsWith(text = SHEBANG)) skipLine()
    skipTrivia()
    while (eat(text = "@")) {
        if (!skipFileAnnotation()) return emptyList()
        skipTrivia()
    }
    return if (readName() == PACKAGE_KEYWORD) readDottedName() else emptyList()
}

/** Returns false for an annotation that is not for the file, which only a file with no package starts with. */
private fun CharCursor.skipFileAnnotation(): Boolean {
    skipTrivia()
    val isForFile = readName() == FILE_TARGET
    skipTrivia()
    if (!isForFile || !eat(text = ":")) return false
    skipTrivia()
    if (peek() != '[') {
        readDottedName()
        if (peek() == '<') skipBalanced()
        skipTrivia()
    }
    if (peek() == '[' || peek() == '(') skipBalanced()
    return true
}

private fun CharCursor.readDottedName(): List<String> {
    val names = mutableListOf<String>()
    do {
        skipTrivia()
        names += readName()
        skipTrivia()
    } while (eat(text = "."))
    return names
}

/** A plain or backticked name, without its backticks. */
private fun CharCursor.readName(): String {
    val isQuoted = eat(text = "`")
    val name = StringBuilder()
    var char = peek()
    while (char != null && if (isQuoted) char != '`' else char.isLetterOrDigit() || char == '_') {
        name.append(char)
        next()
        char = peek()
    }
    if (isQuoted) eat(text = "`")
    return name.toString()
}
