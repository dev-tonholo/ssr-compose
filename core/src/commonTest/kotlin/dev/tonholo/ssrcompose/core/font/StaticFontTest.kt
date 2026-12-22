package dev.tonholo.ssrcompose.core.font

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

private const val TRUE_TYPE = "\u0000\u0001\u0000\u0000"
private const val VARIATIONS_TABLE = "fvar"
private const val CUT_SHORT = "too short"
private const val HEADER_SIZE = 12
private const val RECORD_SIZE = 16
private const val MOST_TABLES = 65_535
private const val MANY_TABLES = 40

class StaticFontTest {
    @Test
    fun `given a font with an fvar table, when checked, then it is refused`() {
        // Arrange
        val font = fontOf(tags = listOf("cmap", VARIATIONS_TABLE, "glyf"))

        // Act
        val failure = assertFailsWith<FontBundleException> { FontBundleReader.requireStaticFont(bytes = font) }

        // Assert
        val message = failure.message.orEmpty()
        assertContains(charSequence = message, other = "variable font")
        assertContains(charSequence = message, other = "one static TTF or OTF file per weight")
    }

    @Test
    fun `given fvar as the last of 40 tables, when checked, then it is refused`() {
        // Arrange
        val font = fontOf(tags = List(size = MANY_TABLES - 1) { "glyf" } + VARIATIONS_TABLE)

        // Act
        val failure = assertFailsWith<FontBundleException> { FontBundleReader.requireStaticFont(bytes = font) }

        // Assert
        assertContains(charSequence = failure.message.orEmpty(), other = "variable font")
    }

    @Test
    fun `given a font whose table data holds the letters fvar, when checked, then it passes`() {
        // Arrange
        val font = fontOf(tags = listOf("name")) + VARIATIONS_TABLE.encodeToByteArray()

        // Act
        FontBundleReader.requireStaticFont(bytes = font)

        // Assert
    }

    @Test
    fun `given a font that starts with OTTO or true, when checked, then it passes`() {
        // Arrange
        val fonts = listOf("OTTO", "true").map { start -> fontOf(tags = listOf("cmap"), start = start) }

        // Act
        fonts.forEach { font -> FontBundleReader.requireStaticFont(bytes = font) }

        // Assert
    }

    @Test
    fun `given a font collection, when checked, then it is refused`() {
        // Arrange
        val collection = fontOf(tags = listOf("cmap"), start = "ttcf")

        // Act
        val failure = assertFailsWith<FontBundleException> { FontBundleReader.requireStaticFont(bytes = collection) }

        // Assert
        assertContains(charSequence = failure.message.orEmpty(), other = "font collection")
    }

    @Test
    fun `given a file that starts as no font does, when checked, then it is refused as not a TTF or OTF`() {
        // Arrange
        val webFont = fontOf(tags = listOf("cmap"), start = "wOFF")

        // Act
        val failure = assertFailsWith<FontBundleException> { FontBundleReader.requireStaticFont(bytes = webFont) }

        // Assert
        assertContains(charSequence = failure.message.orEmpty(), other = "not a TTF or OTF font")
    }

    @Test
    fun `given a table count larger than the file, when checked, then it is refused`() {
        // Arrange
        val font = fontOf(tags = listOf("cmap"), count = MOST_TABLES)

        // Act
        val actual = runCatching { FontBundleReader.requireStaticFont(bytes = font) }.exceptionOrNull()

        // Assert
        assertContains(charSequence = refusalOf(failure = actual), other = CUT_SHORT)
    }

    @Test
    fun `given bytes shorter than the table list they announce, when checked, then they are refused`() {
        // Arrange
        val font = fontOf(tags = listOf("cmap", "glyf", "head")).copyOf(newSize = HEADER_SIZE + 2 * RECORD_SIZE)

        // Act
        val actual = runCatching { FontBundleReader.requireStaticFont(bytes = font) }.exceptionOrNull()

        // Assert
        assertContains(charSequence = refusalOf(failure = actual), other = CUT_SHORT)
    }

    @Test
    fun `given no bytes, 4 bytes and 12 bytes with a count of 1, when checked, then each is refused`() {
        // Arrange
        val files = listOf(
            ByteArray(size = 0),
            TRUE_TYPE.encodeToByteArray(),
            fontOf(tags = emptyList(), count = 1),
        )

        // Act
        val actual = files.map { file ->
            runCatching { FontBundleReader.requireStaticFont(bytes = file) }.exceptionOrNull()
        }

        // Assert
        actual.forEach { failure -> refusalOf(failure = failure) }
    }

    private fun refusalOf(failure: Throwable?): String {
        assertIs<FontBundleException>(value = failure)
        return failure.message.orEmpty()
    }

    private fun fontOf(tags: List<String>, start: String = TRUE_TYPE, count: Int = tags.size): ByteArray {
        val countBytes = byteArrayOf((count shr Byte.SIZE_BITS).toByte(), count.toByte())
        val header = (start.encodeToByteArray() + countBytes).copyOf(newSize = HEADER_SIZE)
        return tags.fold(initial = header) { font, tag -> font + tag.encodeToByteArray().copyOf(newSize = RECORD_SIZE) }
    }
}
