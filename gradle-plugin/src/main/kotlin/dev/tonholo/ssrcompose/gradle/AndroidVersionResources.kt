package dev.tonholo.ssrcompose.gradle

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import com.android.build.api.variant.SourceDirectories
import dev.tonholo.ssrcompose.gradle.tasks.CatalogVersionTask
import dev.tonholo.ssrcompose.gradle.tasks.FontVersionTask
import dev.tonholo.ssrcompose.tooling.CatalogStepNames
import dev.tonholo.ssrcompose.tooling.font.FontStepNames
import org.gradle.api.Project

/**
 * Adds the catalog version and font version resources to each Android variant of the module that declares them
 * (ADR 0022). Every Android type of the plugin is in this file, reached only once an Android plugin is applied.
 */
internal class AndroidVersionResources(private val project: Project, private val extension: SsrComposeExtension) {
    fun registerWhenAndroid() {
        project.pluginManager.withPlugin(APPLICATION_PLUGIN) {
            val components = project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
            components.onVariants(components.selector().all()) { variant ->
                addVersions(variantName = variant.name, resources = variant.sources.resources)
            }
        }
        project.pluginManager.withPlugin(LIBRARY_PLUGIN) {
            val components = project.extensions.getByType(LibraryAndroidComponentsExtension::class.java)
            components.onVariants(components.selector().all()) { variant ->
                addVersions(variantName = variant.name, resources = variant.sources.resources)
            }
        }
        project.pluginManager.withPlugin(MULTIPLATFORM_LIBRARY_PLUGIN) {
            val components = project.extensions.getByType(KotlinMultiplatformAndroidComponentsExtension::class.java)
            components.onVariants(components.selector().all()) { variant ->
                addVersions(variantName = variant.name, resources = variant.sources.resources)
            }
        }
    }

    private fun addVersions(variantName: String, resources: SourceDirectories.Flat?) {
        if (!extension.isConsumerConfigured()) return
        val suffix = variantName.replaceFirstChar { it.uppercase() }
        addCatalogVersion(suffix = suffix, resources = resources)
        addFontVersion(suffix = suffix, resources = resources)
    }

    private fun addCatalogVersion(suffix: String, resources: SourceDirectories.Flat?) {
        val version = extension.consumerSettings.catalogVersion
        if (!version.isPresent) return
        val taskName = CatalogStepNames.VERSION + suffix
        val task = project.tasks.register(taskName, CatalogVersionTask::class.java) { task ->
            task.group = GROUP
            task.description = CATALOG_DESCRIPTION
            task.version.set(version)
        }
        resources?.addGeneratedSourceDirectory(task, CatalogVersionTask::resourceFolder)
    }

    private fun addFontVersion(suffix: String, resources: SourceDirectories.Flat?) {
        val settings = extension.fontSettings
        if (!settings.hasFonts) return
        val task = project.tasks.register(FontStepNames.VERSION + suffix, FontVersionTask::class.java) { task ->
            task.group = GROUP
            task.description = FONT_DESCRIPTION
            task.version.set(settings.version.orElse(""))
        }
        resources?.addGeneratedSourceDirectory(task, FontVersionTask::resourceFolder)
    }

    private companion object {
        const val APPLICATION_PLUGIN = "com.android.application"
        const val LIBRARY_PLUGIN = "com.android.library"
        const val MULTIPLATFORM_LIBRARY_PLUGIN = "com.android.kotlin.multiplatform.library"
        const val GROUP = "ssr"
        const val CATALOG_DESCRIPTION = "Writes the catalog version resource the consumer reads."
        const val FONT_DESCRIPTION = "Writes the font version resource the consumer reads."
    }
}
