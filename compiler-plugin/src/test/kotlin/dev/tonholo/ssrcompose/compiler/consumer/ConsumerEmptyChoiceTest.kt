package dev.tonholo.ssrcompose.compiler.consumer

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.options.CompilerPluginMode
import dev.tonholo.ssrcompose.catalog.options.CompilerPluginOptions
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConsumerEmptyChoiceTest {
    private val support: CompileTestSupport = CompileTestSupport()
    private val consumerOptions: List<Pair<String, String>> = listOf(
        CompilerPluginOptions.MODE to CompilerPluginMode.Consumer.optionValue,
    )

    @Test
    fun `given a choice read on an enum with no entries, when compiled, then it fails at the call naming the enum`() {
        // Arrange
        val caller = "EmptyEnumChoiceCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertFailsAt(result = result, location = "$caller.fixture.kt:8:5", call = "choice<EmptyLevel>()")
    }

    @Test
    fun `given a choiceOrNull read on an enum with no entries, when compiled, then it fails at the call naming the enum`() {
        // Arrange
        val caller = "EmptyEnumChoiceOrNullCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertFailsAt(result = result, location = "$caller.fixture.kt:9:5", call = "choiceOrNull<EmptyLevel>()")
    }

    @Test
    fun `given reads on an enum with one entry, when compiled, then it compiles`() {
        // Arrange
        val caller = "SingleEntryEnumChoiceCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    @Test
    fun `given a choice read whose enum is inferred from the expected type, when compiled, then it fails at the call`() {
        // Arrange
        val caller = "InferredEmptyEnumChoiceCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertFailsAt(result = result, location = "$caller.fixture.kt:8:29", call = "choice<EmptyLevel>()")
    }

    @Test
    fun `given a choice read on a typealias of an empty enum, when compiled, then it fails at the call`() {
        // Arrange
        val caller = "AliasedEmptyEnumChoiceCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertFailsAt(result = result, location = "$caller.fixture.kt:10:5", call = "choice<EmptyLevel>()")
    }

    @Test
    fun `given a choice read through a type parameter, when compiled, then it compiles`() {
        // Arrange
        val caller = "TypeParameterChoiceCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    @Test
    fun `given an unrelated choiceOrNull function, when compiled, then it compiles`() {
        // Arrange
        val caller = "UnrelatedChoiceOrNullCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    @Test
    fun `given a same receiver choice overload with an enum parameter, when compiled, then it compiles`() {
        // Arrange
        val caller = "ChoiceOverloadCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    @Test
    fun `given a same receiver choiceOrNull overload with an enum parameter, when compiled, then it compiles`() {
        // Arrange
        val caller = "ChoiceOrNullOverloadCaller"

        // Act
        val result = compileWithStandIn(caller = caller)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    private fun compileWithStandIn(caller: String): JvmCompilationResult =
        support.compile(fixtures = listOf(STAND_IN_FIXTURE, caller), options = consumerOptions)

    private fun assertFailsAt(result: JvmCompilationResult, location: String, call: String) {
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val line = result.errorLines().single()
        assertTrue(actual = line.contains(other = location), message = result.messages)
        assertTrue(actual = line.contains(other = call), message = result.messages)
        assertTrue(actual = line.contains(other = EMPTY_ENUM_REASON), message = result.messages)
    }

    private companion object {
        const val STAND_IN_FIXTURE = "PlacedComponentScopeStandIn"
        const val EMPTY_ENUM_REASON = "has no entries to supply a choice entry"
    }
}
