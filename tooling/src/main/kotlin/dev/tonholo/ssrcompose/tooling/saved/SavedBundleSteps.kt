package dev.tonholo.ssrcompose.tooling.saved

import dev.tonholo.ssrcompose.tooling.StepException
import dev.tonholo.ssrcompose.tooling.compare.FolderComparison
import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import dev.tonholo.ssrcompose.tooling.output.RelativePath
import java.io.File

/**
 * A kind of bundle that is saved in one folder per version, with the names its check and dump steps use.
 *
 * The `version` of [check] and [dump] must already be validated.
 */
internal class SavedBundleSteps(
    private val noun: String,
    private val changedThing: String,
    private val manifestFile: String,
    private val bundleStep: String,
    private val dumpStep: String,
) {
    fun check(bundleFolder: File, savedRoot: File, version: String) {
        val saved = savedRoot.resolve(version)
        if (!saved.resolve(manifestFile).isFile) {
            throw StepException(
                message = "No $noun bundle is saved for the $noun version $version in $saved. " +
                    "Run $dumpStep to save it.",
            )
        }
        requireBuilt(bundleFolder = bundleFolder)
        val differing = FolderComparison.differingFiles(expected = bundleFolder, actual = saved)
        if (differing.isNotEmpty()) {
            throw StepException(
                message = "The $noun bundle differs from the one saved for the $noun version $version in $saved: " +
                    "${differing.joinToString()}. A changed $changedThing needs a new $noun version: raise it, " +
                    "then run $dumpStep.",
            )
        }
    }

    fun dump(bundleFolder: File, savedRoot: File, version: String) {
        requireBuilt(bundleFolder = bundleFolder)
        OutputFolder.replace(target = savedRoot.resolve(version)) { staged ->
            bundleFolder.walkTopDown().filter { it.isFile }.forEach { file ->
                val path = RelativePath(value = file.relativeTo(bundleFolder).invariantSeparatorsPath)
                staged.copy(path = path, from = file)
            }
        }
    }

    private fun requireBuilt(bundleFolder: File) {
        if (!bundleFolder.resolve(manifestFile).isFile) {
            throw StepException(message = "No $noun bundle is built in $bundleFolder. Run $bundleStep to build it.")
        }
    }
}
