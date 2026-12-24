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
            fixtures = listOf(RUNNER_FIXTURE, HOLE_CALL_FIXTURE, SCENE_FIXTURE, TEXT_ENGINE_FIXTURE),
            options = producerOptions(catalog(catalog = KINDS, bridgePackage = BRIDGE_PACKAGE)),
            friendPaths = listOf(producerClasses()),
        )
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        result
    }

    @Test
    fun `given every kind required, when placed, then each value has its kind and content`() {
        // Arrange
        val expected = listOf(
            "title" to DataValue.Text(value = "Order"),
            "count" to DataValue.WholeNumber(value = 42L),
            "ratio" to DataValue.DecimalNumber(value = 1.5),
            "enabled" to DataValue.Flag(value = true),
            "names" to listOfValues(DataValue.Text(value = "first"), DataValue.Text(value = "second")),
            "counts" to listOfValues(DataValue.WholeNumber(value = 2L), DataValue.WholeNumber(value = 1L)),
            "ratios" to listOfValues(DataValue.DecimalNumber(value = 0.5), DataValue.DecimalNumber(value = 0.25)),
            "flags" to listOfValues(DataValue.Flag(value = true), DataValue.Flag(value = false)),
        )

        // Act
        val actual = run(function = "requiredKinds")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a required parameter that can be null, when null is passed, then it is sent as nothing`() {
        // Arrange
        val expected = KIND_NAMES.map { name -> name to DataValue.None }

        // Act
        val actual = run(function = "nullKinds")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a required parameter that can be null, when a value is passed, then the value arrives`() {
        // Arrange
        val expected = PASSED_KINDS

        // Act
        val actual = run(function = "passedNullableKinds")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an optional parameter of each kind, when it is not passed, then it is absent`() {
        // Arrange
        val expected = emptyList<Pair<String, DataValue>>()

        // Act
        val actual = run(function = "leftOutKinds")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an optional parameter, when it is passed, then its value arrives`() {
        // Arrange
        val expected = PASSED_KINDS

        // Act
        val actual = run(function = "passedOptionalKinds")

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an empty list and a list of a thousand, when passed, then both arrive in order`() {
        // Arrange
        val longCounts = List(size = LONG_LIST_SIZE) { index -> DataValue.WholeNumber(value = index.toLong()) }
        val longFlags = List(size = LONG_LIST_SIZE) { index -> DataValue.Flag(value = index % 2 == 0) }
        val expected = listOf(
            "names" to listOfValues(),
            "counts" to DataValue.ListValue(items = longCounts),
            "ratios" to listOfValues(),
            "flags" to DataValue.ListValue(items = longFlags),
        )

        // Act
        val actual = run(function = "emptyAndLongLists")

        // Assert
        assertEquals(expected = expected, actual = actual.filter { [name, _] -> name in LIST_NAMES })
    }

    @Test
    fun `given 118 optional Long parameters, when compiled and loaded, then it runs and every value arrives`() {
        // Arrange
        val names = List(size = MAX_PARAMETERS) { index -> "p$index" }
        val wide = component(
            name = "Wide",
            kinds = names.map { name -> name to ValueKind.Whole },
            required = false,
            nullable = false,
        )
        val arguments = names.mapIndexed { index, name -> "$name = ${index}L" }.joinToString()
        // language=kotlin
        val source = """
            @file:JvmName("WideRunner")

            package app.caller

            import app.bridge.wide.Wide

            fun wide() = composedValues { Wide($arguments) }
        """.trimIndent()
        val expected = names.mapIndexed { index, name -> name to DataValue.WholeNumber(value = index.toLong()) }

        // Act
        val result = CompileTestSupport().compileSource(
            fileName = CALLER_FILE,
            source = source,
            options = producerOptions(
                catalog(catalog = TestCatalogs.catalogOf(version = "6", wide), bridgePackage = "app.bridge.wide"),
            ),
            friendPaths = listOf(producerClasses()),
            fixtures = listOf(HOLE_CALL_FIXTURE, SCENE_FIXTURE, TEXT_ENGINE_FIXTURE),
        )

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
        val actual = result.classLoader.loadClass("app.caller.WideRunner").getMethod("wide").invoke(null)
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a text where a number is needed, when compiled, then it fails at that line of the caller`() {
        // Arrange
        val call = """EveryKind(title = "Order", count = "many", $OTHER_ARGUMENTS)"""

        // Act
        val result = compileCall(call = call)

        // Assert
        assertFailsAtTheCall(result = result, reason = "Argument type mismatch")
    }

    @Test
    fun `given a missing or a misnamed parameter, when compiled, then each fails at the caller's line`() {
        // Arrange
        val missing = """EveryKind(title = "Order", $OTHER_ARGUMENTS)"""
        val misnamed = """EveryKind(title = "Order", amount = 1L, $OTHER_ARGUMENTS)"""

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
            import app.bridge.kinds.EveryKind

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

    private fun run(function: String): List<Pair<*, *>> {
        val values = compiled.classLoader.loadClass(RUNNER_CLASS).getMethod(function).invoke(null) as List<*>
        return values.filterIsInstance<Pair<*, *>>()
    }

    private fun producerClasses(): File =
        File(Class.forName(PRODUCER_CLASS).protectionDomain.codeSource.location.toURI())

    private companion object {
        const val RUNNER_FIXTURE = "ValueKindsRunner"
        const val HOLE_CALL_FIXTURE = "HoleCallScene"
        const val SCENE_FIXTURE = "FixtureScene"
        const val TEXT_ENGINE_FIXTURE = "FixtureTextEngine"
        const val RUNNER_CLASS = "app.caller.ValueKindsRunner"
        const val PRODUCER_CLASS = "dev.tonholo.ssrcompose.producer.ConsumerComponentKt"
        const val BRIDGE_PACKAGE = "app.bridge.kinds"
        const val CALLER_FILE = "Caller.kt"
        const val CALL_LINE = 8
        const val MAX_PARAMETERS = 118
        const val LONG_LIST_SIZE = 1_000
        const val OTHER_ARGUMENTS = "ratio = 1.5, enabled = true, names = emptyList(), " +
            "counts = emptyList(), ratios = emptyList(), flags = emptyList()"

        fun listOfValues(vararg items: DataValue): DataValue.ListValue = DataValue.ListValue(items = items.toList())

        val EVERY_KIND = listOf(
            "title" to ValueKind.Text,
            "count" to ValueKind.Whole,
            "ratio" to ValueKind.Decimal,
            "enabled" to ValueKind.Flag,
            "names" to ValueKind.ListOf(element = ValueKind.Text),
            "counts" to ValueKind.ListOf(element = ValueKind.Whole),
            "ratios" to ValueKind.ListOf(element = ValueKind.Decimal),
            "flags" to ValueKind.ListOf(element = ValueKind.Flag),
        )
        val KIND_NAMES = EVERY_KIND.map { [name, _] -> name }
        val LIST_NAMES = setOf("names", "counts", "ratios", "flags")
        val PASSED_KINDS = listOf(
            "title" to DataValue.Text(value = "Order"),
            "count" to DataValue.WholeNumber(value = 7L),
            "ratio" to DataValue.DecimalNumber(value = 2.5),
            "enabled" to DataValue.Flag(value = false),
            "names" to listOfValues(DataValue.Text(value = "first")),
            "counts" to listOfValues(DataValue.WholeNumber(value = 3L)),
            "ratios" to listOfValues(DataValue.DecimalNumber(value = 0.5)),
            "flags" to listOfValues(DataValue.Flag(value = true)),
        )

        val KINDS = TestCatalogs.catalogOf(
            version = "5",
            component(name = "EveryKind", kinds = EVERY_KIND, required = true, nullable = false),
            component(name = "NullableKinds", kinds = EVERY_KIND, required = true, nullable = true),
            component(name = "OptionalKinds", kinds = EVERY_KIND, required = false, nullable = false),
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
