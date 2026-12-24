package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.catalog.options.CompilerPluginOptions
import dev.tonholo.ssrcompose.gradle.testing.FixtureIndexes
import dev.tonholo.ssrcompose.gradle.testing.FixtureProject
import dev.tonholo.ssrcompose.gradle.testing.FixtureSources
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class SsrComposeModuleNameInputsTest {
    @TempDir
    lateinit var projectDir: File

    @Test
    fun `given a set module name, when main and test compile, then both get it`() {
        // Arrange
        val producerBlock = FixtureSources.producerBlock(moduleName = SET_MODULE_NAME)
        val fixture = FixtureProject(directory = projectDir).configure(ssrComposeBlock = producerBlock)

        // Act
        val names = listOf("compileKotlin", "compileTestKotlin").map { compileTask ->
            fixture.readCompilerSetup(compileTask = compileTask)
                .optionValues(optionName = CompilerPluginOptions.BRIDGE_MODULE)
        }

        // Assert
        assertEquals(expected = List(size = 2) { listOf(SET_MODULE_NAME) }, actual = names)
    }

    @Test
    fun `given no set name, when two builds run in two folders, then the option is the same`() {
        // Arrange
        val fixtures = listOf("first", "second").map { folder ->
            FixtureProject(projectDir.resolve(folder)).configure(ssrComposeBlock = FixtureSources.producerBlock())
        }

        // Act
        val names = fixtures.map { fixture ->
            fixture.readCompilerSetup().optionValues(optionName = CompilerPluginOptions.BRIDGE_MODULE)
        }

        // Assert
        assertEquals(expected = List(size = 2) { listOf(ROOT_MODULE_NAME) }, actual = names)
    }

    @Test
    fun `given a module name with a comma, when the module is built, then the error names the option and the value`() {
        // Arrange
        val producerBlock = FixtureSources.producerBlock(moduleName = COMMA_MODULE_NAME)
        val fixture = FixtureProject(directory = projectDir)
            .configure(ssrComposeBlock = producerBlock)
            .addFile(relativePath = FixtureSources.MARKED_SOURCE_PATH, text = FixtureSources.MARKED_SOURCE)
            .addFile(relativePath = FixtureSources.indexPath(), bytes = emptyIndex())

        // Act
        val result = fixture.runAndFail(task = "compileKotlin")

        // Assert
        assertContains(charSequence = result.output, other = "The module name '$COMMA_MODULE_NAME' cannot be used.")
        assertContains(charSequence = result.output, other = "producer { moduleName = \"...\" }")
    }

    private fun emptyIndex(): ByteArray = FixtureIndexes.withoutComponents(marker = "Content")

    private companion object {
        const val SET_MODULE_NAME = "server"
        const val COMMA_MODULE_NAME = "a,b"
        const val ROOT_MODULE_NAME = "root"
    }
}
