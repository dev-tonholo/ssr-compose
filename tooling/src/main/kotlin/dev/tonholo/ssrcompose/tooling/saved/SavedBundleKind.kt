package dev.tonholo.ssrcompose.tooling.saved

/**
 * One kind of saved bundle: a folder per version, with a manifest that lists the other files.
 *
 * @property versionNoun what a problem calls one version, such as `font version`.
 * @property fileNoun what a problem calls one listed file, such as `font file`.
 * @property readManifest reads the manifest, and throws a `StepException` that names its subject when the bytes
 * are not valid.
 */
internal class SavedBundleKind(
    val versionNoun: String,
    val fileNoun: String,
    val manifestName: String,
    val manifestSizeCap: Long,
    val fileSizeCap: Long,
    val readManifest: (bytes: ByteArray, subject: String) -> SavedManifest,
)

internal class SavedManifest(val version: String, val files: List<SavedFile>)

internal class SavedFile(val path: String, val fingerprint: String)
