package dev.tonholo.ssrcompose.compiler.producer

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.options.CompilerPluginOptions
import dev.tonholo.ssrcompose.compiler.testing.CompileTestSupport
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.catalog
import dev.tonholo.ssrcompose.compiler.testing.ProducerTestOptions.producerOptions
import dev.tonholo.ssrcompose.compiler.testing.TestCatalogs
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BridgeModuleOptionTest {
    @TestFactory
    fun `given a module name that cannot be used, when compiled, then it fails and says how to set another`() =
        REFUSED_NAMES.map { [case, name, shown] ->
            dynamicTest(case) {
                // Arrange
                val packages = listOf(BRIDGE_PACKAGE)

                // Act
                val result = compile(bridgePackages = packages, bridgeModule = name)

                // Assert
                assertRefused(result = result, expected = listOf(shown, HOW_TO_SET))
            }
        }

    @Test
    fun `given a module name of 64 characters, when compiled, then it compiles`() {
        // Arrange
        val name = "a".repeat(n = LONGEST_NAME)

        // Act
        val result = compile(bridgePackages = listOf(BRIDGE_PACKAGE), bridgeModule = name)

        // Assert
        assertEquals(expected = ExitCode.OK, actual = result.exitCode, message = result.messages)
    }

    @Test
    fun `given no option and a module name with a bad default, when compiled, then it says how to set one`() {
        // Arrange
        val moduleName = "2024"

        // Act
        val result = compile(bridgePackages = listOf(BRIDGE_PACKAGE), moduleName = moduleName)

        // Assert
        assertRefused(result = result, expected = listOf("'2024'", HOW_TO_SET))
    }

    @Test
    fun `given a catalog in the enum package of another, when compiled, then it fails and names both`() {
        // Arrange
        val packages = listOf("app.v2", "app.v2.server")

        // Act
        val result = compile(bridgePackages = packages, bridgeModule = "server")

        // Assert
        assertRefused(result = result, expected = listOf("'1'", "'2'", "'app.v2.server'"))
    }

    @Test
    fun `given an enum package that differs from a bridge package only in case, when compiled, then it fails`() {
        // Arrange
        val packages = listOf("app.v2.Server", "app.v2")

        // Act
        val result = compile(bridgePackages = packages, bridgeModule = "server")

        // Assert
        assertRefused(result = result, expected = listOf("'1'", "'2'", "'app.v2.Server'"))
    }

    @Test
    fun `given no option, when the plugin runs alone, then the segment comes from the compiler's module name`() {
        // Arrange
        val packages = listOf("app.v2", "app.v2.my_server")

        // Act
        val result = compile(bridgePackages = packages, moduleName = "My-Server")

        // Assert
        assertRefused(result = result, expected = listOf("'1'", "'2'", "'app.v2.my_server'"))
    }

    private fun assertRefused(result: JvmCompilationResult, expected: List<String>) {
        assertEquals(expected = ExitCode.COMPILATION_ERROR, actual = result.exitCode, message = result.messages)
        val missing = expected.filterNot { it in result.messages }
        assertTrue(actual = missing.isEmpty(), message = "missing $missing in ${result.messages}")
    }

    /** Compiles a module that holds one catalog for each of [bridgePackages], with versions counted from 1. */
    private fun compile(
        bridgePackages: List<String>,
        bridgeModule: String? = null,
        moduleName: String? = null,
    ): JvmCompilationResult {
        val held = bridgePackages.mapIndexed { index, bridgePackage ->
            val version = TestCatalogs.catalogOf(version = "${index + 1}", COMPONENT)
            catalog(catalog = version, bridgePackage = bridgePackage)
        }
        val moduleOption = listOfNotNull(bridgeModule?.let { CompilerPluginOptions.BRIDGE_MODULE to it })
        return CompileTestSupport().compileSource(
            fileName = "Anchor.kt",
            source = "package app",
            options = producerOptions(catalogs = held.toTypedArray()) + moduleOption,
            moduleName = moduleName,
        )
    }

    private companion object {
        const val BRIDGE_PACKAGE = "app.bridge.module"
        const val HOW_TO_SET = "producer { moduleName = \"...\" }"
        const val LONGEST_NAME = 64
        val COMPONENT = ComponentDescriptor(name = "Small", parameters = listOf(TestCatalogs.requiredTitle))
        val REFUSED_NAMES = listOf(
            Triple("starts with a digit", "2024", "'2024'"),
            Triple("is a keyword", "object", "'object'"),
            Triple("is a device name", "con", "'con'"),
            Triple("has 65 characters", "a".repeat(n = LONGEST_NAME + 1), "65 characters"),
            Triple("has a hyphen", "my-server", "'my-server'"),
            Triple("has an uppercase letter", "Server", "'Server'"),
        )
    }
}
