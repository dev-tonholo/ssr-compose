package dev.tonholo.ssrcompose.gradle

import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters

/** Lets one dump of a project write at a time, because all of them replace the same saved folder. */
internal abstract class CatalogDumpLock : BuildService<BuildServiceParameters.None> {
    companion object {
        private const val SERVICE_NAME_PREFIX = "ssrCatalogDump"

        fun of(project: Project): Provider<CatalogDumpLock> =
            project.gradle.sharedServices.registerIfAbsent(
                SERVICE_NAME_PREFIX + project.path,
                CatalogDumpLock::class.java,
            ) { it.maxParallelUsages.set(1) }
    }
}
