package dev.tonholo.ssrcompose.compiler.consumer

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.fragment.CatalogFragment
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.core.data.ValueKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

private const val FILE_NAME = "Callbacks.fixture.kt"
private const val UNSUPPORTED_TYPE = "its type is not a supported value, choice, list or composable slot"

class CallbackKindsTest {
    @TempDir
    lateinit var fragmentsDir: File

    private val support: CompileTestSupport = CompileTestSupport()

    @Test
    fun `given callbacks of none to four arguments, when compiled, then each is described with its kinds`() {
        // Arrange
        // language=kotlin
        val declarations = """
            typealias OnFour = (Int, Double, Boolean, List<String>) -> Unit

            @ConsumerComposable
            @Composable
            fun Card(
                none: () -> Unit,
                one: (String) -> Unit,
                two: (Long, Float) -> Unit,
                three: (String, Int, Boolean) -> Unit,
                four: OnFour,
            ) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        val expected = listOf(
            callback(name = "none"),
            callback(name = "one", ValueKind.Text),
            callback(name = "two", ValueKind.Whole, ValueKind.Decimal),
            callback(name = "three", ValueKind.Text, ValueKind.Whole, ValueKind.Flag),
            callback(
                name = "four",
                ValueKind.Whole,
                ValueKind.Decimal,
                ValueKind.Flag,
                ValueKind.ListOf(element = ValueKind.Text),
            ),
        )
        assertEquals(expected = expected, actual = parameters())
    }

    @Test
    fun `given a callback with a default, when compiled, then it is not required`() {
        // Arrange
        // language=kotlin
        val declarations = """
            @ConsumerComposable
            @Composable
            fun Card(onClose: () -> Unit = {}) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        val expected = listOf(Parameter.Callback(name = "onClose", required = false))
        assertEquals(expected = expected, actual = parameters())
    }

    @Test
    fun `given a callback with a byte array, when compiled, then the argument is bytes`() {
        // Arrange
        // language=kotlin
        val declarations = """
            @ConsumerComposable
            @Composable
            fun Card(onSign: (ByteArray) -> Unit) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        assertEquals(expected = listOf(callback(name = "onSign", ValueKind.Bytes)), actual = parameters())
    }

    @Test
    fun `given callbacks with choices, when compiled, then the fragment holds each choice list`() {
        // Arrange
        // language=kotlin
        val declarations = """
            enum class Style { a, b }
            enum class Size { small, large }
            enum class Mood { happy }

            @ConsumerComposable
            @Composable
            fun Card(onPick: (Style, List<Size>) -> Unit, onFeel: (Mood) -> Unit) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        val expected = setOf(
            ChoiceList(name = "Style", entries = listOf("a", "b")),
            ChoiceList(name = "Size", entries = listOf("small", "large")),
            ChoiceList(name = "Mood", entries = listOf("happy")),
        )
        assertEquals(expected = expected, actual = fragment().choices.toSet())
    }

    @Test
    fun `given two enums of one name in callback arguments, when compiled, then it fails`() {
        // Arrange
        // language=kotlin
        val declarations = """
            object First { enum class Style { a, b } }
            object Second { enum class Style { a, c } }

            @ConsumerComposable
            @Composable
            fun Card(
                first: First.Style,
                onPick: (Second.Style) -> Unit,
            ) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertFailsAt(
            result = result,
            location = "13:5",
            message = "The parameter onPick of the marked composable Card cannot be described in the catalog: " +
                "the choice list Style differs from another enum with the same name",
        )
    }

    @Test
    fun `given a callback with five arguments, when compiled, then it fails at the parameter`() {
        // Arrange
        // language=kotlin
        val declarations = """
            @ConsumerComposable
            @Composable
            fun Card(
                onAll: (Int, Int, Int, Int, Int) -> Unit,
            ) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertFailsAt(result = result, location = "9:5", message = "a callback has at most 4 arguments")
    }

    @Test
    fun `given a callback that returns a value, when compiled, then it fails at the parameter`() {
        // Arrange
        // language=kotlin
        val declarations = """
            @ConsumerComposable
            @Composable
            fun Card(
                onAsk: () -> Boolean,
            ) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertFailsAt(result = result, location = "9:5", message = "a callback must return Unit")
    }

    @Test
    fun `given a callback with a nullable argument, when compiled, then it fails at the parameter`() {
        // Arrange
        // language=kotlin
        val declarations = """
            @ConsumerComposable
            @Composable
            fun Card(
                onPick: (Int, String?) -> Unit,
            ) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertFailsAt(
            result = result,
            location = "9:5",
            message = "its callback argument 2 is not text, a whole number, a decimal number, a flag, a choice, " +
                "a list or a byte array, or is nullable",
        )
    }

    @Test
    fun `given nullable, suspend, receiver and composable function types, when compiled, then each fails`() {
        // Arrange
        // language=kotlin
        val declarations = """
            @ConsumerComposable
            @Composable
            fun Card(
                nullable: (() -> Unit)?,
                suspending: suspend () -> Unit,
                receiving: String.() -> Unit,
                contextual: context(String) () -> Unit,
                composed: @Composable () -> String,
            ) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val refused = result.errorLines().filter { it.contains(other = UNSUPPORTED_TYPE) }
        val expected = listOf("nullable", "suspending", "receiving", "contextual", "composed")
        val actual = expected.filter { name -> refused.any { it.contains(other = "The parameter $name of") } }
        assertEquals(expected = expected, actual = actual, message = result.messages)
    }

    @Test
    fun `given a byte array as a value parameter, when compiled, then it fails at the parameter`() {
        // Arrange
        // language=kotlin
        val declarations = """
            @ConsumerComposable
            @Composable
            fun Card(
                signature: ByteArray,
            ) {
            }
        """.trimIndent()

        // Act
        val result = compile(declarations = declarations)

        // Assert
        assertFailsAt(result = result, location = "9:5", message = UNSUPPORTED_TYPE)
    }

    private fun compile(declarations: String): JvmCompilationResult =
        support.compileSource(
            fileName = FILE_NAME,
            source = HEADER + declarations,
            options = FragmentsFolder(directory = fragmentsDir).options(),
        )

    private fun assertFailsAt(result: JvmCompilationResult, location: String, message: String) {
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val line = result.errorLines().single()
        assertTrue(actual = line.contains(other = "$FILE_NAME:$location"), message = result.messages)
        assertTrue(actual = line.contains(other = message), message = result.messages)
        assertEquals(expected = emptyList(), actual = FragmentsFolder(directory = fragmentsDir).read())
    }

    private fun fragment(): CatalogFragment = FragmentsFolder(directory = fragmentsDir).read().single()

    private fun parameters(): List<Parameter> = fragment().components.single().parameters

    private fun callback(name: String, vararg arguments: ValueKind): Parameter.Callback =
        Parameter.Callback(name = name, arguments = arguments.toList(), required = true)

    private companion object {
        val HEADER = """
            package fixtures.consumer

            import androidx.compose.runtime.Composable
            import dev.tonholo.ssrcompose.core.annotation.ConsumerComposable
        """.trimIndent() + "\n\n"
    }
}
