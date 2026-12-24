package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.tasks.CatalogBundleTask
import dev.tonholo.ssrcompose.gradle.tasks.CatalogCheckTask
import dev.tonholo.ssrcompose.gradle.tasks.CatalogDumpTask
import dev.tonholo.ssrcompose.gradle.tasks.CatalogPartTask
import dev.tonholo.ssrcompose.tooling.CatalogStepNames
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.FileTree
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider

/** The part task of one compilation, and what the steps that read its part are named after. */
internal class CompilationPart(
    val task: TaskProvider<CatalogPartTask>,
    val nameSuffix: String,
    val folder: String,
)

private class SavedBundleInputs(
    val bundleFolder: Provider<Directory>,
    val catalogVersion: Provider<String>,
    val savedRoot: Provider<Directory>,
)

/** Registers the steps that only the module which sets `catalogVersion` runs. */
internal object CatalogBundleTasks {
    private const val BUNDLE_FOLDER = "ssr/bundle"
    private const val PART_FILES = "*.json"
    private const val NOT_APP_REASON = "the module sets no catalogVersion in ssrCompose { consumer { } }"

    fun register(project: Project, extension: SsrComposeExtension, part: CompilationPart) {
        val version = extension.consumerSettings.catalogVersion
        val isApp = project.provider { extension.isConsumerConfigured() && version.isPresent }
        val bundle = registerBundle(project = project, version = version, part = part, isApp = isApp)
        val saved = SavedBundleInputs(
            bundleFolder = bundle.flatMap { it.bundleFolder },
            catalogVersion = version.orElse(""),
            savedRoot = extension.consumerSettings.catalogDir,
        )
        registerCheck(project = project, name = CatalogStepNames.CHECK + part.nameSuffix, inputs = saved, isApp = isApp)
        registerDump(project = project, name = CatalogStepNames.DUMP + part.nameSuffix, inputs = saved, isApp = isApp)
    }

    private fun registerBundle(
        project: Project,
        version: Provider<String>,
        part: CompilationPart,
        isApp: Provider<Boolean>,
    ): TaskProvider<CatalogBundleTask> =
        project.tasks.register(CatalogStepNames.BUNDLE + part.nameSuffix, CatalogBundleTask::class.java) { task ->
            task.describe(text = "Writes the app's catalog bundle.", isApp = isApp)
            task.catalogVersion.set(version.orElse(""))
            task.partFiles.from(partFilesOf(part = part))
            task.bundleFolder.set(project.layout.buildDirectory.dir("$BUNDLE_FOLDER/${part.folder}"))
        }

    private fun registerCheck(project: Project, name: String, inputs: SavedBundleInputs, isApp: Provider<Boolean>) {
        project.tasks.register(name, CatalogCheckTask::class.java) { task ->
            task.describe(text = "Compares the catalog bundle with the saved one of its version.", isApp = isApp)
            task.catalogVersion.set(inputs.catalogVersion)
            task.bundleFolder.set(inputs.bundleFolder)
            task.savedRoot.set(inputs.savedRoot)
            task.mustRunAfter(project.tasks.withType(CatalogDumpTask::class.java))
        }
    }

    private fun registerDump(project: Project, name: String, inputs: SavedBundleInputs, isApp: Provider<Boolean>) {
        val lock = CatalogDumpLock.of(project = project)
        project.tasks.register(name, CatalogDumpTask::class.java) { task ->
            task.describe(text = "Saves the catalog bundle as the saved one of its version.", isApp = isApp)
            task.usesService(lock)
            task.catalogVersion.set(inputs.catalogVersion)
            task.bundleFolder.set(inputs.bundleFolder)
            task.savedRoot.set(inputs.savedRoot)
        }
    }

    private fun Task.describe(text: String, isApp: Provider<Boolean>) {
        group = SSR_GROUP
        description = text
        onlyIf(NOT_APP_REASON) { isApp.get() }
    }

    private fun partFilesOf(part: CompilationPart): Provider<FileTree> =
        part.task.flatMap { it.partFolder }.map { folder ->
            folder.asFileTree.matching { it.include(PART_FILES) }
        }

    fun registerAggregates(project: Project) {
        registerAggregate(
            project = project,
            name = CatalogStepNames.BUNDLE,
            text = "Writes the app's catalog bundle for every compilation.",
            type = CatalogBundleTask::class.java,
        )
        val check = registerAggregate(
            project = project,
            name = CatalogStepNames.CHECK,
            text = "Compares the bundle of every compilation with the saved bundle of the version.",
            type = CatalogCheckTask::class.java,
        )
        registerAggregate(
            project = project,
            name = CatalogStepNames.DUMP,
            text = "Saves the bundle of each compilation in turn as the saved bundle of the version.",
            type = CatalogDumpTask::class.java,
        )
        project.addToCheck(task = check)
    }

    private fun registerAggregate(
        project: Project,
        name: String,
        text: String,
        type: Class<out Task>,
    ): TaskProvider<Task> =
        project.tasks.register(name) { task ->
            task.group = SSR_GROUP
            task.description = text
            task.dependsOn(project.tasks.withType(type))
        }
}
