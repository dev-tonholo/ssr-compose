package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.tasks.CatalogSyncTask
import dev.tonholo.ssrcompose.gradle.tasks.CatalogVerifyTask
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
        val savedRoot = project.layout.projectDirectory.dir(SAVED_FOLDER)
        val lockFile = project.layout.projectDirectory.file(LOCK_FILE)
        val sync = project.tasks.register(CatalogStepNames.SYNC, CatalogSyncTask::class.java) { task ->
            task.describe(text = "Fetches, checks and pins the held catalogs.", hasCatalogs = hasCatalogs)
            task.catalogs.set(held.associate { catalog -> catalog.version to catalog.location.get() })
            task.fileSizeLimit.set(extension.catalogFileSizeLimit)
            task.baseFolder.set(project.layout.projectDirectory)
            task.savedRoot.set(savedRoot)
            task.lockFile.set(lockFile)
        }
        val verify = project.tasks.register(CatalogStepNames.VERIFY, CatalogVerifyTask::class.java) { task ->
            task.describe(text = "Checks the saved catalogs against $LOCK_FILE.", hasCatalogs = hasCatalogs)
            task.versions.set(held.map { it.version })
            task.fileSizeLimit.set(extension.catalogFileSizeLimit)
            task.savedRoot.set(savedRoot)
            task.lockFile.set(lockFile)
        }
        project.addToCheck(task = verify)
        return sync
    }

    private fun Task.describe(text: String, hasCatalogs: Boolean) {
        group = GROUP
        description = text
        onlyIf(NO_CATALOG_REASON) { hasCatalogs }
    }
}
