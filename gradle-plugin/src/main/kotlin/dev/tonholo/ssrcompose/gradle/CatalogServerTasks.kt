package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.gradle.tasks.CatalogIndexTask
import dev.tonholo.ssrcompose.gradle.tasks.CatalogSyncTask
import dev.tonholo.ssrcompose.gradle.tasks.CatalogVerifyTask
import dev.tonholo.ssrcompose.tooling.CatalogStepNames
import org.gradle.api.GradleException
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
        requireDistinctValidVersions(versions = held.map { it.version })
        val hasCatalogs = held.isNotEmpty()
        val savedRoot = project.layout.projectDirectory.dir(SAVED_FOLDER)
        val lockFile = project.layout.projectDirectory.file(LOCK_FILE)
        val sync = project.tasks.register(CatalogStepNames.SYNC, CatalogSyncTask::class.java) { task ->
            task.describe(text = "Fetches, checks and pins the held catalogs.", hasCatalogs = hasCatalogs)
            held.forEach { task.catalogs.put(it.version, it.location) }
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
        verify.configure { it.mustRunAfter(sync) }
        project.addToCheck(task = verify)
        held.forEach { catalog ->
            registerIndex(project = project, extension = extension, version = catalog.version, sync = sync)
        }
        return sync
    }

    fun indexTaskName(version: String): String = "${CatalogStepNames.INDEX}$version"

    private fun registerIndex(
        project: Project,
        extension: SsrComposeExtension,
        version: String,
        sync: TaskProvider<CatalogSyncTask>,
    ) {
        val folder = project.layout.projectDirectory.dir("$SAVED_FOLDER/$version")
        project.tasks.register(indexTaskName(version = version), CatalogIndexTask::class.java) { task ->
            task.group = GROUP
            task.description = "Makes the index of catalog version $version from its saved copy."
            task.version.set(version)
            task.catalogFolder.set(folder)
            task.catalogFiles.from(project.fileTree(folder))
            task.fileSizeLimit.set(extension.catalogFileSizeLimit)
            task.indexFile.set(CatalogIndexes.fileOf(project = project, version = version))
            task.mustRunAfter(sync)
        }
    }

    private fun requireDistinctValidVersions(versions: List<String>) {
        val seen = mutableSetOf<String>()
        versions.forEach { version ->
            requireValidVersion(version = version)
            if (!seen.add(version)) {
                throw GradleException("Catalog version $version is declared twice in ssrCompose { producer { } }.")
            }
        }
    }

    private fun requireValidVersion(version: String) {
        try {
            CatalogVersion(value = version)
        } catch (failure: IllegalArgumentException) {
            throw GradleException("\"$version\" is not a catalog version: ${failure.message}", failure)
        }
    }

    private fun Task.describe(text: String, hasCatalogs: Boolean) {
        group = GROUP
        description = text
        onlyIf(NO_CATALOG_REASON) { hasCatalogs }
    }
}
