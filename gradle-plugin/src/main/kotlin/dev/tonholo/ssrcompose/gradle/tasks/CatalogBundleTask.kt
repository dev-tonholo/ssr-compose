package dev.tonholo.ssrcompose.gradle.tasks

import dev.tonholo.ssrcompose.tooling.CatalogBundleStep
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** `ssrCatalogBundle`: writes the catalog bundle of the app, the manifest and one file per part. */
@CacheableTask
internal abstract class CatalogBundleTask : DefaultTask() {
    @get:Input
    abstract val catalogVersion: Property<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val partFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val bundleFolder: DirectoryProperty

    @TaskAction
    fun bundle() = runStep {
        CatalogBundleStep.run(
            catalogVersion = catalogVersion.get(),
            partFiles = partFiles.files.toList(),
            outputFolder = bundleFolder.get().asFile,
        )
    }
}
