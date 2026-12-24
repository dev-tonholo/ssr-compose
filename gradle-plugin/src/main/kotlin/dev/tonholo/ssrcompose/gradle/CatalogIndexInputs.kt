package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.tasks.CatalogIndexTask
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.tasks.PathSensitivity

/** Makes the indexes of the held catalogs inputs of a task that runs the compiler plugin. */
internal class CatalogIndexInputs(
    private val project: Project,
    private val extension: SsrComposeExtension,
) {
    fun declareOn(task: Task) {
        task.inputs.files(project.provider { indexFiles() })
            .withPropertyName(INPUT_NAME)
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }

    private fun indexFiles() = extension.producerSettings.heldCatalogs
        .filter { extension.isProducerConfigured() }
        .map { held ->
            val name = CatalogServerTasks.indexTaskName(version = held.version)
            project.tasks.named(name, CatalogIndexTask::class.java).flatMap { task -> task.indexFile }
        }

    private companion object {
        const val INPUT_NAME = "ssrCatalogIndexes"
    }
}
