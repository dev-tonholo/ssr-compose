package dev.tonholo.ssrcompose.compiler.producer

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.catalog
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.producerOptions
import dev.tonholo.ssrcompose.compiler.testing.TestCatalogs
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.data.ValueKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BridgeValueKindsTest {
    private val compiled: JvmCompilationResult by lazy {
        val result = CompileTestSupport().compile(
            fixtures = listOf(RUNNER_FIXTURE, SCENE_FIXTURE, TEXT_ENGINE_FIXTURE),
            options = producerOptions(catalog(catalog = KINDS, bridgePackage = BRIDGE_PACKAGE)),
            friendPaths = listOf(producerClasses()),
        )
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        result
    }

    @Test
    fun `given required scalar parameters, when placed, then each value has its kind and content`() {
        // Arrange
        val expected = listOf(
            "title" to DataValue.Text(value = "Order"),
            "count" to DataValue.WholeNumber(value = 42L),
            "ratio" to DataValue.DecimalNumber(value = 1.5),
            "enabled" to DataValue.Flag(value = true),
        )

        // Act
        val actual = run(function = "requiredScalars")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a required parameter that can be null, when null is passed, then it is sent as nothing`() {
        // Arrange
        val expected = SCALAR_NAMES.map { name -> name to DataValue.None }

        // Act
        val actual = run(function = "nullScalars")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a required parameter that can be null, when a value is passed, then the value arrives`() {
        // Arrange
        val expected = PASSED_SCALARS

        // Act
        val actual = run(function = "passedNullableScalars")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an optional parameter of each kind, when it is not passed, then it is absent`() {
        // Arrange
        val expected = emptyList<Pair<String, DataValue>>()

        // Act
        val actual = run(function = "leftOutScalars")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an optional scalar, when it is passed, then its value arrives`() {
        // Arrange
        val expected = PASSED_SCALARS

        // Act
        val actual = run(function = "passedOptionalScalars")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a text where a number is needed, when compiled, then it fails at that line of the caller`() {
        // Arrange
        val call = """Scalars(title = "Order", count = "many", ratio = 1.5, enabled = true)"""

        // Act
        val result = compileCall(call = call)

        // Assert
        assertFailsAtTheCall(result = result, reason = "Argument type mismatch")
    }

    @Test
    fun `given a missing or a misnamed parameter, when compiled, then each fails at the caller's line`() {
        // Arrange
        val missing = """Scalars(title = "Order", ratio = 1.5, enabled = true)"""
        val misnamed = """Scalars(title = "Order", amount = 1L, ratio = 1.5, enabled = true)"""

        // Act
        val missingResult = compileCall(call = missing)
        val misnamedResult = compileCall(call = misnamed)

        // Assert
        assertFailsAtTheCall(result = missingResult, reason = "No value passed for parameter 'count'")
        assertFailsAtTheCall(result = misnamedResult, reason = "No parameter with name 'amount'")
    }

    private fun compileCall(call: String): JvmCompilationResult {
        // language=kotlin
        val source = """
            package app.screens

            import androidx.compose.runtime.Composable
            import app.bridge.kinds.Scalars

            @Composable
            fun Screen() {
                $call
            }
        """.trimIndent()
        return CompileTestSupport().compileSource(
            fileName = CALLER_FILE,
            source = source,
            options = producerOptions(catalog(catalog = KINDS, bridgePackage = BRIDGE_PACKAGE)),
        )
    }

    private fun assertFailsAtTheCall(result: JvmCompilationResult, reason: String) {
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val reported = result.messages.lines()
            .any { line -> "$CALLER_FILE:$CALL_LINE:" in line && reason in line }
        assertTrue(actual = reported, message = result.messages)
    }

    private fun run(function: String): Any? =
        compiled.classLoader.loadClass(RUNNER_CLASS).getMethod(function).invoke(null)

    private fun producerClasses(): File =
        File(Class.forName(PRODUCER_CLASS).protectionDomain.codeSource.location.toURI())

    private companion object {
        const val RUNNER_FIXTURE = "ValueKindsRunner"
        const val SCENE_FIXTURE = "HoleCallScene"
        const val TEXT_ENGINE_FIXTURE = "FixtureTextEngine"
        const val RUNNER_CLASS = "app.caller.ValueKindsRunner"
        const val PRODUCER_CLASS = "dev.tonholo.ssrcompose.producer.ConsumerComponentKt"
        const val BRIDGE_PACKAGE = "app.bridge.kinds"
        const val CALLER_FILE = "Caller.kt"
        const val CALL_LINE = 8

        val SCALAR_KINDS = listOf(
            "title" to ValueKind.Text,
            "count" to ValueKind.Whole,
            "ratio" to ValueKind.Decimal,
            "enabled" to ValueKind.Flag,
        )
        val SCALAR_NAMES = SCALAR_KINDS.map { [name, _] -> name }
        val PASSED_SCALARS = listOf(
            "title" to DataValue.Text(value = "Order"),
            "count" to DataValue.WholeNumber(value = 7L),
            "ratio" to DataValue.DecimalNumber(value = 2.5),
            "enabled" to DataValue.Flag(value = false),
        )

        val KINDS = TestCatalogs.catalogOf(
            version = "5",
            component(name = "Scalars", kinds = SCALAR_KINDS, required = true, nullable = false),
            component(name = "NullableScalars", kinds = SCALAR_KINDS, required = true, nullable = true),
            component(name = "OptionalScalars", kinds = SCALAR_KINDS, required = false, nullable = false),
        )

        fun component(
            name: String,
            kinds: List<Pair<String, ValueKind>>,
            required: Boolean,
            nullable: Boolean,
        ): ComponentDescriptor =
            ComponentDescriptor(
                name = name,
                parameters = kinds.map { [parameterName, kind] ->
                    Parameter.Value(name = parameterName, kind = kind, required = required, nullable = nullable)
                },
            )
    }
}
