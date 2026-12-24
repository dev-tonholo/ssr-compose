package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.tasks.CatalogBundleTask
import dev.tonholo.ssrcompose.gradle.tasks.CatalogPartTask
import dev.tonholo.ssrcompose.tooling.CatalogStepNames
import org.gradle.api.Project
import org.gradle.api.file.FileTree
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider

/** The part task of one compilation, and what the steps that read its part are named after. */
internal class CompilationPart(
    val task: TaskProvider<CatalogPartTask>,
    val nameSuffix: String,
    val folder: String,
)

/** Registers the steps that only the module which sets `catalogVersion` runs. */
internal object CatalogBundleTasks {
    private const val BUNDLE_FOLDER = "ssr/bundle"
    private const val PART_FILES = "*.json"
    private const val NOT_APP_REASON = "the module sets no catalogVersion in ssrCompose { consumer { } }"

    fun register(project: Project, extension: SsrComposeExtension, part: CompilationPart) {
        val version = extension.consumerSettings.catalogVersion
        val isApp = project.provider { extension.isConsumerConfigured() && version.isPresent }
        val bundleName = CatalogStepNames.BUNDLE + part.nameSuffix
        project.tasks.register(bundleName, CatalogBundleTask::class.java) { task ->
            task.group = SSR_GROUP
            task.description = "Writes the app's catalog bundle."
            task.onlyIf(NOT_APP_REASON) { isApp.get() }
            task.catalogVersion.set(version.orElse(""))
            task.partFiles.from(partFilesOf(part = part))
            task.bundleFolder.set(project.layout.buildDirectory.dir("$BUNDLE_FOLDER/${part.folder}"))
        }
    }

    private fun partFilesOf(part: CompilationPart): Provider<FileTree> =
        part.task.flatMap { it.partFolder }.map { folder ->
            folder.asFileTree.matching { it.include(PART_FILES) }
        }

    fun registerAggregates(project: Project) {
        project.tasks.register(CatalogStepNames.BUNDLE) { task ->
            task.group = SSR_GROUP
            task.description = "Writes the app's catalog bundle for every compilation."
            task.dependsOn(project.tasks.withType(CatalogBundleTask::class.java))
        }
    }
}
