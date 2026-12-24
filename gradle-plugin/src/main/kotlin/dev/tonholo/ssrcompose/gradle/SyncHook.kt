package dev.tonholo.ssrcompose.gradle

import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.plugins.ExtensionAware
import org.gradle.api.tasks.TaskProvider
import org.gradle.plugins.ide.idea.model.IdeaModel
import org.jetbrains.gradle.ext.IdeaExtPlugin
import org.jetbrains.gradle.ext.ProjectSettings
import org.jetbrains.gradle.ext.TaskTriggersConfig

internal object SyncHook {
    private const val SETTINGS_EXTENSION_NAME = "settings"
    private const val TASK_TRIGGERS_EXTENSION_NAME = "taskTriggers"
    private const val MISSING_TRIGGER_API_WARNING =
        "idea-ext was applied on the root project, but its taskTriggers API was not found; " +
            "IDE sync will not run ssrCatalogSync automatically."

    /** Runs [syncTasks] on IDE sync, in their order. */
    fun register(project: Project, syncTasks: List<TaskProvider<out Task>>) {
        val rootProject = project.rootProject
        rootProject.plugins.apply(IdeaExtPlugin::class.java)
        val taskTriggers = findTaskTriggers(rootProject)
        if (taskTriggers == null) {
            project.logger.warn(MISSING_TRIGGER_API_WARNING)
            return
        }
        taskTriggers.afterSync(*syncTasks.toTypedArray())
    }

    private fun findTaskTriggers(rootProject: Project): TaskTriggersConfig? =
        rootProject.extensions.findByType(IdeaModel::class.java)
            ?.let { ideaModel -> ideaModel.project as? ExtensionAware }
            ?.extensions?.findByName(SETTINGS_EXTENSION_NAME)
            ?.let { settings -> settings as? ProjectSettings }
            ?.let { settings -> settings as? ExtensionAware }
            ?.extensions?.findByName(TASK_TRIGGERS_EXTENSION_NAME) as? TaskTriggersConfig
}
