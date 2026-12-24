package dev.tonholo.ssrcompose.gradle

import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation

private const val FRAGMENTS_FOLDER = "ssr/fragments"

/** The folder the compiler plugin writes the fragments of [compilation] into. */
internal fun fragmentsFolderOf(compilation: KotlinCompilation<*>): Provider<Directory> =
    compilation.project.layout.buildDirectory
        .dir("$FRAGMENTS_FOLDER/${compilation.target.targetName}/${compilation.name}")
