package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.catalog.bundle.CatalogFileException
import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.catalog.model.PartEntry
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.tooling.fetch.withoutSecrets
import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import dev.tonholo.ssrcompose.tooling.output.RelativePath
import dev.tonholo.ssrcompose.tooling.sync.ListedFileFetch
import dev.tonholo.ssrcompose.tooling.sync.PinnedBundle
import dev.tonholo.ssrcompose.tooling.sync.PinnedManifest
import java.io.ByteArrayInputStream
import java.io.File

/** A held catalog, as `ssrCatalogSync` saves and pins it in [savedRoot]. */
internal class PinnedCatalogBundle(
    catalog: HeldCatalog,
    private val savedRoot: File,
    private val sizeCap: SizeCap,
    private val report: (String) -> Unit,
) : PinnedBundle {
    override val version: String = catalogVersionOf(text = catalog.version).value
    override val location: String = catalog.location
    override val versionKind: String = "catalog version"
    override val manifestFileName: String = CatalogManifest.FILE_NAME
    override val manifestSizeCap: Long = sizeCap.bytes.toLong()
    override val syncStep: String = CatalogStepNames.SYNC

    override fun readManifest(bytes: ByteArray, subject: String): PinnedManifest {
        val manifest = checked(subject = subject) {
            CatalogBundleReader.readManifest(manifest = bytes, sizeCap = sizeCap)
        }
        return PinnedCatalogManifest(manifest = manifest, bytes = bytes)
    }

    private fun <T> checked(subject: String, read: () -> T): T = try {
        read()
    } catch (cause: CatalogFileException) {
        val message = "The $subject is not valid: ${cause.message}. Nothing of $versionName is saved."
        throw StepException(message = message, cause = cause)
    }

    private inner class PinnedCatalogManifest(
        private val manifest: CatalogManifest,
        private val bytes: ByteArray,
    ) : PinnedManifest {
        override val version: String = manifest.version.value

        override fun isSaved(folder: File): Boolean {
            val savedManifest = folder.resolve(CatalogManifest.FILE_NAME)
            return savedManifest.isFile &&
                savedManifest.length() == bytes.size.toLong() &&
                savedManifest.readBytes().contentEquals(bytes) &&
                manifest.parts.all { entry -> savedBytes(file = folder.resolve(entry.file), entry = entry) != null }
        }

        override fun stageFiles(staged: OutputFolder, pinned: Boolean, fetch: ListedFileFetch) {
            val entries = manifest.parts.associateBy { it.file }
            checked(subject = "catalog of $versionName at ${withoutSecrets(location = location)}") {
                CatalogBundleReader.read(
                    manifest = ByteArrayInputStream(bytes),
                    openPart = { fileName ->
                        val part = partBytes(entry = entries.getValue(fileName), pinned = pinned, fetch = fetch)
                        staged.write(path = RelativePath(value = fileName), bytes = part)
                        ByteArrayInputStream(part)
                    },
                    sizeCap = sizeCap,
                )
            }
        }

        private fun partBytes(entry: PartEntry, pinned: Boolean, fetch: ListedFileFetch): ByteArray {
            val saved = savedRoot.resolve(version).resolve(entry.file)
            savedBytes(file = saved, entry = entry)?.let { return it }
            val subject = "part file ${entry.file} of $versionName"
            if (pinned && saved.isFile) {
                report("The saved $subject does not match its fingerprint, so it is fetched again.")
            }
            return fetch.fetch(fileName = entry.file, sizeCap = sizeCap.bytes.toLong(), subject = subject)
        }

        private fun savedBytes(file: File, entry: PartEntry): ByteArray? = file
            .takeIf { it.isFile && it.length() <= sizeCap.bytes }
            ?.readBytes()
            ?.takeIf { Fingerprint.of(bytes = it) == entry.fingerprint }
    }
}
