package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.tooling.source.CharCursor
import dev.tonholo.ssrcompose.tooling.source.readPackageSegments
import java.io.File

private const val KOTLIN_EXTENSION = "kt"
private const val PATH_SEPARATOR = "/"

/** Names source files the way the compiler plugin names them in its fragments. */
public object SourceNames {
    /**
     * The name of each `.kt` file of [sources]: the folders of its package and its file name, with `/` between
     * them, such as `app/home/Banner.kt`. Other files are left out. Each file is read only up to its package.
     */
    public fun of(sources: Collection<File>): Set<String> =
        sources.filter { it.extension == KOTLIN_EXTENSION }.mapTo(HashSet()) { file -> nameOf(file = file) }

    private fun nameOf(file: File): String {
        val packageFolders = file.bufferedReader().use { CharCursor(reader = it).readPackageSegments() }
        return (packageFolders + file.name).joinToString(separator = PATH_SEPARATOR)
    }
}
