package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.PartName
import dev.tonholo.ssrcompose.catalog.testing.ParameterPalette
import dev.tonholo.ssrcompose.catalog.testing.SyntheticCatalog
import dev.tonholo.ssrcompose.catalog.testing.SyntheticCatalogShape
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CatalogBundleTest {
    @TempDir
    lateinit var root: File

    private fun partOf(name: String, component: String) = CatalogPart(
        name = PartName(value = name),
        choices = emptyList(),
        components = listOf(ComponentDescriptor(name = component, parameters = emptyList())),
    )

    private fun saved(part: CatalogPart, folder: String = "parts"): File {
        val file = root.resolve(folder).resolve("${part.name.value}.part.json")
        file.parentFile.mkdirs()
        file.writeBytes(array = CatalogBundleWriter.writePartFile(part = part))
        return file
    }

    private fun bundle(partFiles: List<File>, output: String = "bundle", version: String = VERSION): File {
        val folder = root.resolve(output)
        CatalogBundleStep.run(catalogVersion = version, partFiles = partFiles, outputFolder = folder)
        return folder
    }

    private fun read(folder: File): Catalog = CatalogBundleReader.read(
        manifest = folder.resolve(CatalogManifest.FILE_NAME).readBytes(),
        readPart = { fileName -> folder.resolve(fileName).readBytes() },
    )

    private fun filesOf(folder: File): Map<String, List<Byte>> = folder.walkTopDown()
        .filter { it.isFile }
        .associate { it.relativeTo(folder).invariantSeparatorsPath to it.readBytes().toList() }

    private fun failureMessage(partFiles: List<File>, version: String = VERSION): String =
        assertFailsWith<StepException> { bundle(partFiles = partFiles, version = version) }.message.orEmpty()

    @Test
    fun `given two parts with the same component, when the bundle is made, then it fails and names both parts`() {
        // Arrange
        val files = listOf(
            saved(part = partOf(name = "app", component = "Banner")),
            saved(part = partOf(name = "payment", component = "Banner")),
        )

        // Act
        val message = failureMessage(partFiles = files)

        // Assert
        assertContains(charSequence = message, other = "part app")
        assertContains(charSequence = message, other = "part payment")
        assertContains(charSequence = message, other = "Give one of them another name in one of the two modules.")
    }

    @Test
    fun `given two parts with a choice list that differs, when the bundle is made, then it says what to do`() {
        // Arrange
        val app = partOf(name = "app", component = "Banner")
            .copy(choices = listOf(ChoiceList(name = "Style", entries = listOf("Plain"))))
        val payment = partOf(name = "payment", component = "Card")
            .copy(choices = listOf(ChoiceList(name = "Style", entries = listOf("Bold"))))
        val files = listOf(saved(part = app), saved(part = payment))

        // Act
        val message = failureMessage(partFiles = files)

        // Assert
        val advice = "Give one of the two enums another name, or give both the same entries."
        assertContains(charSequence = message, other = advice)
    }

    @Test
    fun `given two clashing parts, when the files come in either order, then the message is the same`() {
        // Arrange
        val app = saved(part = partOf(name = "app", component = "Banner"))
        val payment = saved(part = partOf(name = "payment", component = "Banner"))

        // Act
        val first = failureMessage(partFiles = listOf(app, payment))
        val second = failureMessage(partFiles = listOf(payment, app))

        // Assert
        assertEquals(expected = first, actual = second)
    }

    @Test
    fun `given two files of one part name, when the bundle is made, then it fails and names both files`() {
        // Arrange
        val first = saved(part = partOf(name = "app", component = "Banner"), folder = "first")
        val second = saved(part = partOf(name = "app", component = "Card"), folder = "second")

        // Act
        val message = failureMessage(partFiles = listOf(first, second))

        // Assert
        assertContains(charSequence = message, other = first.path)
        assertContains(charSequence = message, other = second.path)
    }

    @Test
    fun `given no parts, when the bundle is made, then the manifest is valid and lists none`() {
        // Arrange
        val files = emptyList<File>()

        // Act
        val catalog = read(folder = bundle(partFiles = files))

        // Assert
        assertEquals(expected = Catalog(version = CatalogVersion(value = VERSION), parts = emptyList()), actual = catalog)
    }

    @Test
    fun `given the same parts in another order and folder, when the bundle is made, then the bytes are the same`() {
        // Arrange
        val app = partOf(name = "app", component = "Banner")
        val payment = partOf(name = "payment", component = "Card")
        val one = listOf(saved(part = app, folder = "one"), saved(part = payment, folder = "one"))
        val other = listOf(saved(part = payment, folder = "other"), saved(part = app, folder = "other"))

        // Act
        val first = bundle(partFiles = one, output = "first")
        val second = bundle(partFiles = other, output = "second")

        // Assert
        assertEquals(expected = listOf(app, payment), actual = read(folder = first).parts)
        assertEquals(expected = filesOf(folder = first), actual = filesOf(folder = second))
    }

    @Test
    fun `given an earlier bundle with another part, when bundled again, then only the new files are left`() {
        // Arrange
        bundle(partFiles = listOf(saved(part = partOf(name = "payment", component = "Card"))))
        val app = saved(part = partOf(name = "app", component = "Banner"))

        // Act
        val folder = bundle(partFiles = listOf(app))

        // Assert
        val expected = setOf(CatalogManifest.FILE_NAME, "app.part.json")
        assertEquals(expected = expected, actual = filesOf(folder = folder).keys)
    }

    @Test
    fun `given 20,000 components in one part, when the bundle is made, then it is not refused`() {
        // Arrange
        val shape = SyntheticCatalogShape(components = LARGE, parts = 1, seed = 1, palette = ParameterPalette.Full)
        val part = saved(part = SyntheticCatalog.generate(shape = shape).parts.single())

        // Act
        val folder = bundle(partFiles = listOf(part))

        // Assert
        assertEquals(expected = LARGE, actual = read(folder = folder).parts.single().components.size)
    }

    @Test
    fun `given a part file that cannot be read, when the bundle is made, then it fails and names the file`() {
        // Arrange
        val file = root.resolve("broken.part.json").apply { writeText("{") }

        // Act
        val message = failureMessage(partFiles = listOf(file))

        // Assert
        assertContains(charSequence = message, other = file.path)
    }

    @Test
    fun `given a catalog version that is not valid, when the bundle is made, then it fails and names it`() {
        // Arrange
        val version = "../1"

        // Act
        val message = failureMessage(partFiles = emptyList(), version = version)

        // Assert
        assertContains(charSequence = message, other = version)
    }

    private companion object {
        const val VERSION = "3"
        const val LARGE = 20_000
    }
}
