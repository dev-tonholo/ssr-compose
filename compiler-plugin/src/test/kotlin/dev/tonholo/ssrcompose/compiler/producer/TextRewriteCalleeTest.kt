package dev.tonholo.ssrcompose.compiler.producer

import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.producerOptions
import kotlin.test.Test
import kotlin.test.assertEquals

class TextRewriteCalleeTest {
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

            $SIGNATURE_IMPORTS

            fun screenTitle(): String {
                fun BasicText($BASIC_TEXT_PARAMETERS): String = text
                return BasicText("Orders")
            }
        """.trimIndent()

        // Act
        val actual = screenTitleOf(source = source)

        // Assert
        assertEquals(expected = "Orders", actual = actual)
    }

    @Test
    fun `given the server's own top-level BasicText, when called in producer mode, then the call is left alone`() {
        // Arrange
        val source = """
            package app.local

            $SIGNATURE_IMPORTS

            fun BasicText($BASIC_TEXT_PARAMETERS): String = text

            fun screenTitle(): String = BasicText("Orders")
        """.trimIndent()

        // Act
        val actual = screenTitleOf(source = source)

        // Assert
        assertEquals(expected = "Orders", actual = actual)
    }

    @Test
    fun `given a BasicText member whose object is named like the package, when called, then it is left alone`() {
        // Arrange
        val source = """
            package $FOUNDATION_PACKAGE

            object text {
                fun BasicText(title: String): String = title
            }

            fun screenTitle(): String = text.BasicText("Orders")
        """.trimIndent()

        // Act
        val actual = screenTitleOf(source = source, packageName = FOUNDATION_PACKAGE)

        // Assert
        assertEquals(expected = "Orders", actual = actual)
    }

    private fun screenTitleOf(source: String, packageName: String = APP_PACKAGE): String {
        val result = CompileTestSupport().compileSource(
            fileName = SOURCE_FILE,
            source = source,
            options = producerOptions(),
        )
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        return result.classLoader.loadClass("$packageName.$SOURCE_CLASS").getMethod(FUNCTION).invoke(null) as String
    }

    private companion object {
        const val SOURCE_FILE = "ScreenTitle.kt"
        const val SOURCE_CLASS = "ScreenTitleKt"
        const val APP_PACKAGE = "app.local"
        const val FOUNDATION_PACKAGE = "androidx.compose.foundation"
        const val FUNCTION = "screenTitle"
        val SIGNATURE_IMPORTS = listOf(
            "androidx.compose.foundation.text.TextAutoSize",
            "androidx.compose.ui.Modifier",
            "androidx.compose.ui.graphics.ColorProducer",
            "androidx.compose.ui.text.TextLayoutResult",
            "androidx.compose.ui.text.TextStyle",
            "androidx.compose.ui.text.style.TextOverflow",
        ).joinToString(separator = "\n") { name -> "import $name" }
        val BASIC_TEXT_PARAMETERS = listOf(
            "text: String",
            "modifier: Modifier = Modifier",
            "style: TextStyle = TextStyle.Default",
            "onTextLayout: ((TextLayoutResult) -> Unit)? = null",
            "overflow: TextOverflow = TextOverflow.Clip",
            "softWrap: Boolean = true",
            "maxLines: Int = Int.MAX_VALUE",
            "minLines: Int = 1",
            "color: ColorProducer? = null",
            "autoSize: TextAutoSize? = null",
        ).joinToString()
    }
}
