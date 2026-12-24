package dev.tonholo.ssrcompose.conventions

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinSingleTargetExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinBasePlugin
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget

private const val REPORTS_OPTION = "plugin:androidx.compose.compiler.plugins.kotlin:reportsDestination"

/**
 * Applies the Kotlin Compose compiler plugin and writes the reports of main sources to `build/compose-reports`.
 *
 * Test sources get no reports: the compiler fails on a test name with a comma while it writes them.
 *
 * Suppressed unused: Gradle creates this plugin from the declaration in `build-logic/build.gradle.kts`.
 */
@Suppress("unused")
internal abstract class ComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply(libs.plugins.kotlin.compose.get().pluginId)
        plugins.withType<KotlinBasePlugin> {
            when (val kotlin = extensions.getByName("kotlin")) {
                is KotlinMultiplatformExtension -> kotlin.targets.configureEach { writeReports(target = this) }
                is KotlinSingleTargetExtension<*> -> writeReports(target = kotlin.target)
            }
        }
    }

    private fun Project.writeReports(target: KotlinTarget) {
        val destination = layout.buildDirectory.dir("compose-reports")
        target.compilations.matching { it.name == KotlinCompilation.MAIN_COMPILATION_NAME }.configureEach {
            compileTaskProvider.configure {
                compilerOptions.freeCompilerArgs.addAll(
                    "-P",
                    "$REPORTS_OPTION=${destination.get().asFile.absolutePath}",
                )
            }
        }
    }
}
