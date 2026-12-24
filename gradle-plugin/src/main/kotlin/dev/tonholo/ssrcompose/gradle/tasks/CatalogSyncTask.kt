package dev.tonholo.ssrcompose.gradle.tasks

import dev.tonholo.ssrcompose.gradle.CatalogSizeCaps
import dev.tonholo.ssrcompose.tooling.CatalogSync
import dev.tonholo.ssrcompose.tooling.HeldCatalog
import dev.tonholo.ssrcompose.tooling.fetch.LocationFetcher
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.api.tasks.options.Option

/** `ssrCatalogSync`: fetches, checks and pins the catalogs the server holds. */
@UntrackedTask(because = "It fetches from the declared locations and writes the committed ssr/catalogs folder.")
internal abstract class CatalogSyncTask : DefaultTask() {
    /** Each held catalog version and the location of its manifest. */
    @get:Input
    abstract val catalogs: MapProperty<String, String>

    @get:Input
    @get:Option(option = "update", description = UPDATE_DESCRIPTION)
    abstract val update: Property<Boolean>

    @get:Input
    abstract val fileSizeLimit: Property<Long>

    @get:Internal
    abstract val baseFolder: DirectoryProperty

    @get:Internal
    abstract val savedRoot: DirectoryProperty

    @get:Internal
    abstract val lockFile: RegularFileProperty

    init {
        update.convention(false)
    }

    private companion object {
        const val UPDATE_DESCRIPTION = "Replaces a saved catalog whose manifest no longer matches the lock."
    }

    @TaskAction
    fun sync() = runStep {
        CatalogSync(
            fetcher = LocationFetcher(baseFolder = baseFolder.get().asFile),
            savedRoot = savedRoot.get().asFile,
            lockFile = lockFile.get().asFile,
            report = { message -> logger.warn(message) },
            sizeCap = CatalogSizeCaps.of(limit = fileSizeLimit.get()),
        ).run(
            held = catalogs.get().map { [version, location] -> HeldCatalog(version = version, location = location) },
            update = update.get(),
        )
    }
}
