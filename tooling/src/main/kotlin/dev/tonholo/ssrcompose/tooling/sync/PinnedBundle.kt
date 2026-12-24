package dev.tonholo.ssrcompose.tooling.sync

import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import java.io.File

/** One held bundle of a kind, such as fonts: what names it, and how its manifest is read. */
internal interface PinnedBundle {
    val version: String
    val location: String

    /** What the version is of, such as `font version`. */
    val versionKind: String

    /** The version with its kind, such as `font version 1`. */
    val versionName: String get() = "$versionKind $version"
    val manifestFileName: String
    val manifestSizeCap: Long
    val syncStep: String

    /**
     * @param subject what the manifest is. A failure names it.
     * @throws dev.tonholo.ssrcompose.tooling.StepException when [bytes] are not a valid manifest.
     */
    fun readManifest(bytes: ByteArray, subject: String): PinnedManifest
}

/** A manifest that was read and checked. */
internal interface PinnedManifest {
    val version: String

    /** Whether [folder] still holds everything this manifest lists, so nothing has to be saved again. */
    fun isSaved(folder: File): Boolean

    /**
     * Writes every file the manifest lists into [staged], and checks them. The manifest itself is not written.
     *
     * @param pinned whether the lock already pinned this manifest.
     * @param fetch gets a file found next to the manifest.
     */
    fun stageFiles(staged: OutputFolder, pinned: Boolean, fetch: ListedFileFetch)
}

/** Fetches a file the manifest lists. */
internal fun interface ListedFileFetch {
    fun fetch(fileName: String, sizeCap: Long, subject: String): ByteArray
}
