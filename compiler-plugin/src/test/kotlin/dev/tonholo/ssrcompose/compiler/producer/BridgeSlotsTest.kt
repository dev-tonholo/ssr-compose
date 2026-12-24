package dev.tonholo.ssrcompose.compiler.producer

import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.Parameter
import dev.tonholo.ssrcompose.catalog.model.SlotAccepts
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.catalog
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.producerOptions
import dev.tonholo.ssrcompose.compiler.testing.TestCatalogs
import kotlin.test.Test
import kotlin.test.assertEquals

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

    private companion object {
        const val BRIDGE_PACKAGE = "app.bridge.slots"
    }
}
