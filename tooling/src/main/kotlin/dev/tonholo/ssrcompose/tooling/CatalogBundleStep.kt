package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleFiles
import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.bundle.CatalogFileException
import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import dev.tonholo.ssrcompose.tooling.output.RelativePath
import java.io.File

/** `ssrCatalogBundle`: writes the catalog bundle of an app from the parts of its modules. */
public object CatalogBundleStep {
    private val MANIFEST_PATH = RelativePath(value = CatalogManifest.FILE_NAME)

    /**
     * Writes `manifest.json` and one file for each part into [outputFolder], emptied first. No part files give a
     * manifest with no parts. The bytes depend only on [catalogVersion] and on what the parts hold, never on where
     * [partFiles] are or in which order they are given.
     *
     * @throws StepException when [catalogVersion] is not valid, a part file is missing or not valid, two files are
     * for one part name, a component name is used in two parts, a choice list differs between two parts, or a part
     * would be over the size cap the reader allows.
     */
    public fun run(catalogVersion: String, partFiles: List<File>, outputFolder: File) {
        val version = catalogVersionOf(text = catalogVersion)
        val output = OutputFolder(root = outputFolder).apply { clear() }
        val files = bundleFilesOf(version = version, parts = readParts(files = partFiles))
        files.parts.forEach { (fileName, bytes) -> output.write(path = RelativePath(value = fileName), bytes = bytes) }
        output.write(path = MANIFEST_PATH, bytes = files.manifest)
    }

    private fun readParts(files: List<File>): List<CatalogPart> {
        val owners = HashMap<String, File>()
        return files.sortedBy { it.path }.map { file ->
            val part = readPart(file = file)
            val first = owners.putIfAbsent(part.name.value, file)
            if (first != null) {
                throw StepException(
                    message = "The part name ${part.name.value} is used by $first and by $file. " +
                        "Set another partName in one of the two modules",
                )
            }
            part
        }
    }

    private fun readPart(file: File): CatalogPart {
        if (!file.isFile) throw StepException(message = "The part file $file is not found. Build its module again")
        val subject = "part file $file"
        return try {
            val bytes = file.inputStream().use { SizeCap.DEFAULT.read(stream = it, subject = subject) }
            CatalogBundleReader.readPartFile(bytes = bytes, subject = subject)
        } catch (cause: CatalogFileException) {
            throw StepException(message = "${cause.message}. Build its module again", cause = cause)
        }
    }

    private fun bundleFilesOf(version: CatalogVersion, parts: List<CatalogPart>): CatalogBundleFiles = try {
        CatalogBundleWriter.write(catalog = Catalog(version = version, parts = parts))
    } catch (cause: IllegalArgumentException) {
        throw notBundled(cause = cause)
    } catch (cause: CatalogFileException) {
        throw notBundled(cause = cause)
    }

    private fun notBundled(cause: Exception): StepException =
        StepException(message = "The catalog cannot be bundled: ${cause.message}", cause = cause)
}
