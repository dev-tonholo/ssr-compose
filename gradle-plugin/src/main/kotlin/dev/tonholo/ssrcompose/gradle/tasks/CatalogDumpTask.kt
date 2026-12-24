package dev.tonholo.ssrcompose.gradle.tasks

import dev.tonholo.ssrcompose.tooling.CatalogDump
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask

/** `ssrCatalogDump`: saves the catalog bundle of its version. Run on purpose, after raising the version. */
@UntrackedTask(because = "It writes the committed catalog folder.")
internal abstract class CatalogDumpTask : DefaultTask() {
    @get:Input
    abstract val catalogVersion: Property<String>

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val bundleFolder: DirectoryProperty

    @get:Internal
    abstract val savedRoot: DirectoryProperty

    @TaskAction
    fun dump() = runStep {
        CatalogDump.run(
            bundleFolder = bundleFolder.get().asFile,
            savedRoot = savedRoot.get().asFile,
            version = catalogVersion.get(),
        )
    }
}
