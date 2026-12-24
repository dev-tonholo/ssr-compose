package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.catalog.fragment.CatalogFragment
import dev.tonholo.ssrcompose.catalog.fragment.io.CatalogFragmentWriter
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.PartName
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class CatalogPartTest {
    @TempDir
    lateinit var root: File

    private val fragments: File
        get() = root.resolve("fragments")

    private val output: File
        get() = root.resolve("part")

    private val partFile: File
        get() = output.resolve("app.part.json")

    private fun write(vararg written: CatalogFragment) {
        fragments.mkdirs()
        written.forEach { fragment ->
            fragments.resolve(fragment.fileName).writeBytes(array = CatalogFragmentWriter.write(fragment = fragment))
        }
    }

    private fun fragmentOf(source: String, vararg components: String) = CatalogFragment(
        source = source,
        components = components.map { name -> ComponentDescriptor(name = name, parameters = emptyList()) },
    )

    private fun run(sources: Set<String> = setOf(BANNER, CARD)) {
        CatalogPartStep.run(
            partName = PartName(value = "app"),
            fragmentsFolder = fragments,
            sources = sources,
            outputFolder = output,
        )
    }

    private fun readPart(): CatalogPart = CatalogBundleReader.readPartFile(bytes = partFile.readBytes())

    private fun failureMessage(): String = assertFailsWith<StepException> { run() }.message.orEmpty()

    @Test
    fun `given two fragments, when the part is made, then it holds every component sorted by name`() {
        // Arrange
        write(fragmentOf(source = BANNER, "Zebra", "Banner"), fragmentOf(source = CARD, "Card"))

        // Act
        run()

        // Assert
        val names = readPart().components.map { it.name }
        assertEquals(expected = listOf("Banner", "Card", "Zebra"), actual = names)
    }

    @Test
    fun `given a fragment whose source is gone, when the part is made, then its components are not in it`() {
        // Arrange
        write(fragmentOf(source = BANNER, "Banner"), fragmentOf(source = CARD, "Card"))

        // Act
        run(sources = setOf(BANNER))

        // Assert
        assertEquals(expected = listOf("Banner"), actual = readPart().components.map { it.name })
    }

    @Test
    fun `given one choice list in two fragments, when the part is made, then it is in the part once`() {
        // Arrange
        val style = ChoiceList(name = "Style", entries = listOf("Plain", "Bold"))
        write(
            fragmentOf(source = BANNER, "Banner").copy(choices = listOf(style)),
            fragmentOf(source = CARD, "Card").copy(choices = listOf(style)),
        )

        // Act
        run()

        // Assert
        assertEquals(expected = listOf(style), actual = readPart().choices)
    }

    @Test
    fun `given one name in two source files, when the part is made, then it fails and names both files`() {
        // Arrange
        write(fragmentOf(source = BANNER, "Banner"), fragmentOf(source = CARD, "Banner"))

        // Act
        val message = failureMessage()

        // Assert
        assertContains(charSequence = message, other = BANNER)
        assertContains(charSequence = message, other = CARD)
    }

    @Test
    fun `given one choice list with other entries in a second file, when the part is made, then it names both`() {
        // Arrange
        write(
            fragmentOf(source = BANNER, "Banner")
                .copy(choices = listOf(ChoiceList(name = "Style", entries = listOf("Plain")))),
            fragmentOf(source = CARD, "Card")
                .copy(choices = listOf(ChoiceList(name = "Style", entries = listOf("Bold")))),
        )

        // Act
        val message = failureMessage()

        // Assert
        assertContains(charSequence = message, other = BANNER)
        assertContains(charSequence = message, other = CARD)
    }

    @Test
    fun `given a missing fragments folder, when the part is made, then it fails and says to compile again`() {
        // Arrange
        fragments.deleteRecursively()

        // Act
        val message = failureMessage()

        // Assert
        assertContains(charSequence = message, other = "Compile the module again")
    }

    @Test
    fun `given a module with no fragments, when the part is made, then an older part file is gone`() {
        // Arrange
        write(fragmentOf(source = BANNER, "Banner"))
        run()
        fragments.listFiles()?.forEach { it.delete() }

        // Act
        run()

        // Assert
        assertFalse(actual = partFile.exists())
    }

    @Test
    fun `given a fragment that cannot be read, when the part is made, then it fails and names the file`() {
        // Arrange
        fragments.mkdirs()
        fragments.resolve("broken.fragment.json").writeText("{")

        // Act
        val message = failureMessage()

        // Assert
        assertContains(charSequence = message, other = "broken.fragment.json")
    }

    @Test
    fun `given a stray file and folder beside a fragment, when the part is made, then they change nothing`() {
        // Arrange
        write(fragmentOf(source = BANNER, "Banner"))
        run()
        val alone = partFile.readBytes().toList()
        fragments.resolve(".DS_Store").writeText("Bud1")
        fragments.resolve("folder.fragment.json").mkdirs()

        // Act
        run()

        // Assert
        assertEquals(expected = alone, actual = partFile.readBytes().toList())
    }

    @Test
    fun `given one name twice in one source file, when the part is made, then it says twice in that file`() {
        // Arrange
        write(fragmentOf(source = CARD, "Card", "Card"))

        // Act
        val message = failureMessage()

        // Assert
        assertContains(charSequence = message, other = "The component Card is twice in $CARD")
    }

    private companion object {
        const val BANNER = "app/home/Banner.kt"
        const val CARD = "app/home/Card.kt"
    }
}
