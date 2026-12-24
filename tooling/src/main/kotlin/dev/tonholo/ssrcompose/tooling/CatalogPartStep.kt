package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.bundle.CatalogFileException
import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.catalog.fragment.CatalogFragment
import dev.tonholo.ssrcompose.catalog.fragment.io.CatalogFragmentReader
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.catalog.model.ChoiceList
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.PartEntry
import dev.tonholo.ssrcompose.catalog.model.PartName
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import dev.tonholo.ssrcompose.tooling.output.RelativePath
import java.io.File

/** `ssrCatalogPart`: merges the fragments of one compilation of a module into the module's part. */
public object CatalogPartStep {
    private const val FRAGMENT_SUFFIX = ".fragment.json"

    /**
     * Writes `<partName>.part.json` into [outputFolder], emptied first. A module with no marked composable gets no
     * file. The bytes depend only on the fragments that are kept and on [partName].
     *
     * @param sources every source file of the module, each named by the folders of its package and its file name,
     * with `/` between them, such as `app/home/Banner.kt`, as [CatalogFragment.source] does. A fragment whose
     * source is not in it is left out, since its file was deleted or renamed.
     * @throws StepException when [fragmentsFolder] is missing or a file in it is not a valid fragment, a component
     * name is used twice, two choice lists with one name have other entries, or the part would be over the size
     * cap the reader allows.
     */
    public fun run(partName: PartName, fragmentsFolder: File, sources: Set<String>, outputFolder: File) {
        val output = OutputFolder(root = outputFolder).apply { clear() }
        val merge = PartMerge()
        fragmentFilesIn(folder = fragmentsFolder).forEach { file ->
            val fragment = readFragment(file = file)
            if (fragment.source in sources) merge.add(fragment = fragment)
        }
        val part = merge.toPart(name = partName) ?: return
        val bytes = bytesOf(part = part)
        val entry = PartEntry(name = partName, fingerprint = Fingerprint.of(bytes = bytes))
        output.write(path = RelativePath(value = entry.file), bytes = bytes)
    }

    private fun fragmentFilesIn(folder: File): List<File> {
        val files = folder.listFiles() ?: throw StepException(
            message = "The fragments folder is missing or cannot be read at $folder. " +
                "Compile the module again in full, so the compiler plugin writes its fragments",
        )
        return files.filter { it.isFile && it.name.endsWith(FRAGMENT_SUFFIX) }.sortedBy { it.name }
    }

    private fun readFragment(file: File): CatalogFragment {
        val subject = "fragment ${file.name}"
        return try {
            val bytes = file.inputStream().use { SizeCap.DEFAULT.read(stream = it, subject = subject) }
            CatalogFragmentReader.read(bytes = bytes, subject = subject)
        } catch (cause: CatalogFileException) {
            throw StepException(message = "${cause.message}. Compile the module again in full", cause = cause)
        }
    }

    private fun bytesOf(part: CatalogPart): ByteArray = try {
        CatalogBundleWriter.writePartFile(part = part)
    } catch (cause: CatalogFileException) {
        throw StepException(
            message = "${cause.message}. Move some of the marked composables into another module",
            cause = cause,
        )
    }
}

private class Declared<T>(val value: T, val source: String)

private class PartMerge {
    private val components = HashMap<String, Declared<ComponentDescriptor>>()
    private val choices = HashMap<String, Declared<ChoiceList>>()

    fun add(fragment: CatalogFragment) {
        fragment.components.forEach { add(component = it, source = fragment.source) }
        fragment.choices.forEach { add(choice = it, source = fragment.source) }
    }

    fun toPart(name: PartName): CatalogPart? {
        if (components.isEmpty()) return null
        return CatalogPart(
            name = name,
            choices = choices.values.map { it.value },
            components = components.values.map { it.value },
        )
    }

    private fun add(component: ComponentDescriptor, source: String) {
        val first = components.putIfAbsent(component.name, Declared(value = component, source = source)) ?: return
        val places = if (first.source == source) "twice in $source" else "in ${first.source} and in $source"
        throw StepException(message = "The component ${component.name} is $places. Give one of them another name")
    }

    private fun add(choice: ChoiceList, source: String) {
        val first = choices.putIfAbsent(choice.name, Declared(value = choice, source = source)) ?: return
        if (first.value == choice) return
        throw StepException(
            message = "The choice list ${choice.name} has other entries in ${first.source} than in $source. " +
                "Give one of the enum classes another name, or the same entries",
        )
    }
}
