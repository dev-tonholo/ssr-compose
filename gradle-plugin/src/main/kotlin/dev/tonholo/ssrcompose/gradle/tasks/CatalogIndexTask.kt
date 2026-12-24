package dev.tonholo.ssrcompose.gradle.tasks

import dev.tonholo.ssrcompose.catalog.bundle.CatalogFileException
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.gradle.CatalogSizeCaps
import dev.tonholo.ssrcompose.tooling.CatalogIndexStep
import dev.tonholo.ssrcompose.tooling.CatalogStepNames
import dev.tonholo.ssrcompose.tooling.IndexNotWrittenException
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.io.IOException

/** `ssrCatalogIndex<version>`: makes the index the compiler plugin reads from a saved catalog. */
@CacheableTask
internal abstract class CatalogIndexTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalogFiles: ConfigurableFileCollection

    @get:Input
    abstract val fileSizeLimit: Property<Long>

    @get:OutputFile
    abstract val indexFile: RegularFileProperty

    @get:Internal("As an input, a missing folder would fail without naming the step that saves the catalog.")
    abstract val catalogFolder: DirectoryProperty

    @get:Internal
    abstract val version: Property<String>

    @TaskAction
    fun index() {
        val folder = catalogFolder.get().asFile
        if (!folder.resolve(CatalogManifest.FILE_NAME).isFile) {
            throw GradleException(
                "No saved catalog of version ${version.get()} in $folder. Run ${CatalogStepNames.SYNC}.",
            )
        }
        writeIndex(folder = folder)
    }

    private fun writeIndex(folder: File) {
        try {
            CatalogIndexStep.run(
                catalogFolder = folder,
                indexFile = indexFile.get().asFile,
                sizeCap = CatalogSizeCaps.of(limit = fileSizeLimit.get()),
            )
        } catch (failure: CatalogFileException) {
            throw notIndexed(cause = failure)
        } catch (failure: IOException) {
            throw notIndexed(cause = failure)
        }
    }

    private fun notIndexed(cause: Exception): GradleException = when {
        cause is IndexNotWrittenException -> notWritten(cause = cause)
        cause is CatalogFileException && isOverSizeLimit() -> overSizeLimit(cause = cause)
        else -> notValid(cause = cause)
    }

    private fun isOverSizeLimit(): Boolean = catalogFiles.any { it.length() > fileSizeLimit.get() }

    private fun overSizeLimit(cause: Exception): GradleException = GradleException(
        "The saved catalog of version ${version.get()} cannot be indexed: ${cause.message}. " +
            "Raise ssrCompose.catalogFileSizeLimit.",
        cause,
    )

    private fun notWritten(cause: Exception): GradleException =
        GradleException("The index of catalog version ${version.get()} cannot be written: ${cause.message}", cause)

    private fun notValid(cause: Exception): GradleException = GradleException(
        "The saved catalog of version ${version.get()} is not valid: ${cause.message}. " +
            "Run ${CatalogStepNames.SYNC} --update.",
        cause,
    )
}
