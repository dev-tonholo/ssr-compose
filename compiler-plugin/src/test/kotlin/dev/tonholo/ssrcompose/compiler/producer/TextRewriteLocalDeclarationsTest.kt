package dev.tonholo.ssrcompose.compiler.producer

import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.producerOptions
import kotlin.test.Test
import kotlin.test.assertEquals

class TextRewriteLocalDeclarationsTest {
    @Test
    fun `given a method of a local class, when called in producer mode, then it compiles and runs`() {
        // Arrange
        val source = """
            package app.local

            fun screenTitle(): String {
                class Title {
                    fun text(): String = "Orders"
                }
                return Title().text()
            }
        """.trimIndent()

        // Act
        val actual = screenTitleOf(source = source)

        // Assert
        assertEquals(expected = "Orders", actual = actual)
    }

    @Test
    fun `given a local function named BasicText, when called in producer mode, then the call is left alone`() {
        // Arrange
        val source = """
            package app.local

            import androidx.compose.foundation.text.TextAutoSize
            import androidx.compose.ui.Modifier
            import androidx.compose.ui.graphics.ColorProducer
            import androidx.compose.ui.text.TextLayoutResult
            import androidx.compose.ui.text.TextStyle
            import androidx.compose.ui.text.style.TextOverflow

            fun screenTitle(): String {
                fun BasicText(
                    text: String,
                    modifier: Modifier = Modifier,
                    style: TextStyle = TextStyle.Default,
                    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
                    overflow: TextOverflow = TextOverflow.Clip,
                    softWrap: Boolean = true,
                    maxLines: Int = Int.MAX_VALUE,
                    minLines: Int = 1,
                    color: ColorProducer? = null,
                    autoSize: TextAutoSize? = null,
                ): String = text
                return BasicText("Orders")
            }
        """.trimIndent()

        // Act
        val actual = screenTitleOf(source = source)

        // Assert
        assertEquals(expected = "Orders", actual = actual)
    }

    private fun screenTitleOf(source: String): String {
        val result = CompileTestSupport().compileSource(
            fileName = SOURCE_FILE,
            source = source,
            options = producerOptions(),
        )
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        return result.classLoader.loadClass(SOURCE_CLASS).getMethod(FUNCTION).invoke(null) as String
    }

    private companion object {
        const val SOURCE_FILE = "ScreenTitle.kt"
        const val SOURCE_CLASS = "app.local.ScreenTitleKt"
        const val FUNCTION = "screenTitle"
    }
}
