package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.gradle.tasks.CatalogPartTask
import dev.tonholo.ssrcompose.tooling.CatalogStepNames
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.tasks.KotlinCompileTool

/** Registers the app's catalog steps: one per compilation that is not a test, and an aggregate over them. */
internal object CatalogAppTasks {
    private const val PART_FOLDER = "ssr/part"
    private const val NOT_CONSUMER_REASON = "the module has no consumer { } block in ssrCompose"
    private val TEST_NAMES = setOf("test", "testFixtures")
    private val TEST_SUFFIXES = listOf("Test", "TestFixtures")

    fun register(compilation: KotlinCompilation<*>, extension: SsrComposeExtension) {
        if (compilation.platformType == KotlinPlatformType.common || isTest(name = compilation.name)) return
        val project = compilation.project
        val isConsumer = project.provider { extension.isConsumerConfigured() }
        val compileTasks = project.provider {
            if (isConsumer.get()) listOf(compilation.compileTaskProvider.get()) else emptyList()
        }
        val targetName = compilation.target.targetName
        val suffix = capitalized(word = targetName) + capitalized(word = compilation.name)
        val folder = "$targetName/${compilation.name}"
        val name = CatalogStepNames.PART + suffix
        val part = project.tasks.register(name, CatalogPartTask::class.java) { task ->
            task.group = SSR_GROUP
            task.description = "Writes the module's part of the catalog from the ${compilation.name} compilation."
            task.onlyIf(NOT_CONSUMER_REASON) { isConsumer.get() }
            task.dependsOn(compileTasks)
            task.sources.from(
                compileTasks.map { tasks -> tasks.filterIsInstance<KotlinCompileTool>().map { it.sources } },
            )
            task.fragmentsFolder.set(fragmentsFolderOf(compilation = compilation))
            task.declaredPartName.set(extension.consumerSettings.partName)
            task.modulePath.set(project.path)
            task.partFolder.set(project.layout.buildDirectory.dir("$PART_FOLDER/$folder"))
        }
        CatalogBundleTasks.register(
            project = project,
            extension = extension,
            part = CompilationPart(task = part, nameSuffix = suffix, folder = folder),
        )
    }

    fun registerAggregates(project: Project) {
        project.tasks.register(CatalogStepNames.PART) { task ->
            task.group = SSR_GROUP
            task.description = "Writes the module's part of the catalog for every compilation."
            task.dependsOn(project.tasks.withType(CatalogPartTask::class.java))
        }
        CatalogBundleTasks.registerAggregates(project = project)
    }

    private fun isTest(name: String): Boolean = name in TEST_NAMES || TEST_SUFFIXES.any { name.endsWith(it) }

    private fun capitalized(word: String): String = word.replaceFirstChar { it.uppercase() }
}
