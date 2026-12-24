package dev.tonholo.ssrcompose.gradle.tasks

import dev.tonholo.ssrcompose.gradle.CatalogSizeCaps
import dev.tonholo.ssrcompose.tooling.CatalogVerify
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask

/** `ssrCatalogVerify`: checks the saved catalogs against `ssr/catalogs.lock`. */
@UntrackedTask(because = "It checks the committed ssr/catalogs folder and writes nothing.")
internal abstract class CatalogVerifyTask : DefaultTask() {
    @get:Input
    abstract val versions: ListProperty<String>

    @get:Input
    abstract val fileSizeLimit: Property<Long>

    @get:Internal
    abstract val savedRoot: DirectoryProperty

    @get:Internal
    abstract val lockFile: RegularFileProperty

    @TaskAction
    fun verify() = runStep {
        CatalogVerify.run(
            versions = versions.get(),
            savedRoot = savedRoot.get().asFile,
            lockFile = lockFile.get().asFile,
            sizeCap = CatalogSizeCaps.of(limit = fileSizeLimit.get()),
        )
    }
}
