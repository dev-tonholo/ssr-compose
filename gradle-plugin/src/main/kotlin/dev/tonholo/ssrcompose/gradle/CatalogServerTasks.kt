package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.tasks.CatalogSyncTask
import dev.tonholo.ssrcompose.tooling.CatalogStepNames
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.tasks.TaskProvider

/** Registers the server's catalog steps. With no held catalog, they are skipped. */
internal object CatalogServerTasks {
    private const val GROUP = "ssr"
    private const val SAVED_FOLDER = "ssr/catalogs"
    private const val LOCK_FILE = "ssr/catalogs.lock"
    private const val NO_CATALOG_REASON = "no catalog is declared in ssrCompose { producer { } }"

    /** @return `ssrCatalogSync`, which runs on IDE sync next to `ssrFontSync`. */
    fun register(project: Project, extension: SsrComposeExtension): TaskProvider<CatalogSyncTask> {
        val held = extension.producerSettings.heldCatalogs.toList()
        val hasCatalogs = held.isNotEmpty()
        return project.tasks.register(CatalogStepNames.SYNC, CatalogSyncTask::class.java) { task ->
            task.describe(text = "Fetches, checks and pins the held catalogs.", hasCatalogs = hasCatalogs)
            task.catalogs.set(held.associate { catalog -> catalog.version to catalog.location.get() })
            task.fileSizeLimit.set(extension.catalogFileSizeLimit)
            task.baseFolder.set(project.layout.projectDirectory)
            task.savedRoot.set(project.layout.projectDirectory.dir(SAVED_FOLDER))
            task.lockFile.set(project.layout.projectDirectory.file(LOCK_FILE))
        }
    }

    private fun Task.describe(text: String, hasCatalogs: Boolean) {
        group = GROUP
        description = text
        onlyIf(NO_CATALOG_REASON) { hasCatalogs }
    }
}
