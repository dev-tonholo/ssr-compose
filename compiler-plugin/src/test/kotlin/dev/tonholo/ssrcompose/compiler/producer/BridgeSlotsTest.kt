package dev.tonholo.ssrcompose.compiler.producer

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.catalog.model.SlotAccepts
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.catalog
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.producerOptions
import dev.tonholo.ssrcompose.compiler.testing.TestCatalogs
import dev.tonholo.ssrcompose.core.data.ValueKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BridgeSlotsTest {
    private val producerContentSlot = TestCatalogs.catalogOf(
        version = "1",
        ComponentDescriptor(
            name = "Panel",
            parameters = listOf(
                Parameter.Slot(name = "content", accepts = SlotAccepts.Producer, required = true),
            ),
        ),
    )

    private val optionalSlotsWithValues = TestCatalogs.catalogOf(
        version = "1",
        ComponentDescriptor(
            name = "Sheet",
            parameters = listOf(
                TestCatalogs.requiredTitle,
                Parameter.Slot(name = "header", arguments = listOf(ValueKind.Text), required = false),
                Parameter.Slot(name = "footer", arguments = listOf(TONE_CHOICE), required = false),
                Parameter.Slot(name = "content", required = false),
            ),
        ),
        choices = listOf(TONE),
    )

    @Test
    fun `given an optional slot that passes values, when a screen places the component, then it compiles`() {
        // Arrange
        val held = optionalSlotsWithValues

        // Act
        val result = compileScreen(held = held, call = """Sheet(title = "a")""")

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    @Test
    fun `given an optional slot that passes values, when a screen names it, then there is no such parameter`() {
        // Arrange
        val held = optionalSlotsWithValues

        // Act
        val result = compileScreen(held = held, call = """Sheet(title = "a", header = {})""")

        // Assert
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        assertTrue(actual = result.messages.contains(NO_HEADER_PARAMETER), message = result.messages)
    }

    @Test
    fun `given a component whose optional slot was left out, when it runs, then the server sends no slot for it`() {
        // Arrange
        val compiled = CompileTestSupport().compile(
            fixtures = listOf("OptionalSlotRunner", "HoleCallScene", "FixtureScene", "FixtureTextEngine"),
            options = producerOptions(catalog(catalog = optionalSlotsWithValues, bridgePackage = BRIDGE_PACKAGE)),
            friendPaths = listOf(producerClasses()),
        )
        assertEquals(expected = ExitCode.OK, actual = compiled.exitCode, message = compiled.messages)

        // Act
        val actual = compiled.classLoader.loadClass("app.caller.OptionalSlotRunner")
            .getMethod("sentSlotNames")
            .invoke(null)

        // Assert
        assertEquals(expected = "[content]", actual = actual)
    }

    @Test
    fun `given many optional slots that pass values, when compiled, then they do not count for the parameter limit`() {
        // Arrange
        val slots = List(size = MORE_THAN_A_BRIDGE_TAKES) { index ->
            Parameter.Slot(name = "slot$index", arguments = listOf(ValueKind.Text), required = false)
        }
        val held = TestCatalogs.catalogOf(
            version = "1",
            ComponentDescriptor(name = "Sheet", parameters = listOf(TestCatalogs.requiredTitle) + slots),
        )

        // Act
        val result = compileScreen(held = held, call = """Sheet(title = "a")""")

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    @Test
    fun `given a required slot for producer content, when a screen fills it, then it compiles`() {
        // Arrange
        val options = producerOptions(catalog(catalog = producerContentSlot, bridgePackage = BRIDGE_PACKAGE))
        // language=kotlin
        val source = """
            package app

            import androidx.compose.runtime.Composable
            import app.bridge.slots.Panel

            @Composable
            fun Screen() {
                Panel(content = { Panel(content = {}) })
            }
        """.trimIndent()

        // Act
        val result = CompileTestSupport().compileSource(fileName = "Screen.kt", source = source, options = options)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    private fun compileScreen(held: Catalog, call: String): JvmCompilationResult =
        CompileTestSupport().compileSource(
            fileName = "Screen.kt",
            source = """
                package app

                import androidx.compose.runtime.Composable
                import app.bridge.slots.Sheet

                @Composable
                fun Screen() {
                    $call
                }
            """.trimIndent(),
            options = producerOptions(catalog(catalog = held, bridgePackage = BRIDGE_PACKAGE)),
        )

    private fun producerClasses(): File =
        File(Class.forName(PRODUCER_CLASS).protectionDomain.codeSource.location.toURI())

    private companion object {
        const val BRIDGE_PACKAGE = "app.bridge.slots"
        const val PRODUCER_CLASS = "dev.tonholo.ssrcompose.producer.ConsumerComponentKt"
        const val NO_HEADER_PARAMETER = "No parameter with name 'header' found"
        const val MORE_THAN_A_BRIDGE_TAKES = 200
        val TONE_CHOICE = ValueKind.Choice(listName = "Tone")
        val TONE = ChoiceList(name = "Tone", entries = listOf("Warm"))
    }
}
