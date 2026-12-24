package dev.tonholo.ssrcompose.gradle.tasks

import dev.tonholo.ssrcompose.tooling.CatalogPartStep
import dev.tonholo.ssrcompose.tooling.PartNames
import dev.tonholo.ssrcompose.tooling.SourceNames
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** `ssrCatalogPart`: writes the module's part of the catalog from the fragments of one compilation. */
@CacheableTask
internal abstract class CatalogPartTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val fragmentsFolder: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    @get:Optional
    abstract val declaredPartName: Property<String>

    @get:Input
    abstract val modulePath: Property<String>

    @get:OutputDirectory
    abstract val partFolder: DirectoryProperty

    @TaskAction
    fun write() = runStep {
        val partName = PartNames.of(modulePath = modulePath.get(), partName = declaredPartName.orNull)
        val fragments = fragmentsFolder.get().asFile
        val sourceFiles = sources.files
        if (sourceFiles.isEmpty()) fragments.mkdirs()
        CatalogPartStep.run(
            partName = partName,
            fragmentsFolder = fragments,
            sources = SourceNames.of(sources = sourceFiles),
            outputFolder = partFolder.get().asFile,
        )
    }
}
