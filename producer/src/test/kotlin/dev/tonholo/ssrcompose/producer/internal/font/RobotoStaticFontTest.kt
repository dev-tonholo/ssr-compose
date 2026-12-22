package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.font.FontBundleReader
import kotlin.test.Test

class RobotoStaticFontTest {
    @Test
    fun `given the bundled Roboto files, when checked, then they pass`() {
        // Arrange
        val fonts = listOf("Regular", "Medium", "Bold", "Italic").map { face ->
            val name = "fonts/ttf/Roboto/Roboto-$face.ttf"
            val stream = javaClass.classLoader.getResourceAsStream(name)
            checkNotNull(value = stream) { "Missing test font $name" }.use { it.readBytes() }
        }

        // Act
        fonts.forEach { font -> FontBundleReader.requireStaticFont(bytes = font) }

        // Assert
    }
}
