package dev.tonholo.ssrcompose.consumer

import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.collections.immutable.persistentMapOf

class AppFontsTest {
    @Test
    fun `given app fonts with a family called default, when created, then it is refused`() {
        // Arrange
        val families = persistentMapOf<String, FontFamily>("default" to FontFamily.Serif)

        // Act
        val create = { AppFonts(version = FontBundleVersion(value = "1"), families = families) }

        // Assert
        assertFailsWith<IllegalArgumentException> { create() }
    }
}
