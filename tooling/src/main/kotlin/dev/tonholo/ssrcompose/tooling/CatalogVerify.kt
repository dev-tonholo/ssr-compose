package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleReader
import dev.tonholo.ssrcompose.catalog.bundle.CatalogFileException
import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.tooling.saved.SavedBundleCheck
import dev.tonholo.ssrcompose.tooling.saved.SavedBundleKind
import dev.tonholo.ssrcompose.tooling.saved.SavedFile
import dev.tonholo.ssrcompose.tooling.saved.SavedManifest
import java.io.File

/** `ssrCatalogVerify`: checks the saved catalogs against `ssr/catalogs.lock` and their own manifests. */
public object CatalogVerify {
    /**
     * @param versions the declared catalog versions.
     * @param savedRoot the folder of the saved catalogs, `ssr/catalogs`, which holds one folder per version.
     * @param sizeCap the most bytes the manifest and each part of a saved catalog may have.
     * @throws StepException naming every problem found: a declared version with no saved copy or no entry in the
     * lock, a manifest that is not valid, does not match the lock or is for another version than its folder, a
     * symbolic link in a saved folder, and a file that is missing, over the size cap, does not match its
     * fingerprint, or is not listed.
     */
    public fun run(versions: List<String>, savedRoot: File, lockFile: File, sizeCap: SizeCap = SizeCap.DEFAULT) {
        val pins = catalogLock.read(file = lockFile).associateBy { it.version }
        val kind = savedCatalog(sizeCap = sizeCap)
        val problems = versions.map { catalogVersionOf(text = it).value }.flatMap { version ->
            SavedBundleCheck(
                kind = kind,
                version = version,
                saved = savedRoot.resolve(version),
                pin = pins[version],
                reportUnlistedFiles = true,
            ).problems()
        }
        if (problems.isNotEmpty()) {
            throw StepException(
                message = "The saved catalogs do not match ${lockFile.name}:\n" +
                    problems.joinToString(separator = "\n") { "- $it" } +
                    "\nRun ${CatalogStepNames.SYNC} --update to fetch them again.",
            )
        }
    }

    private fun savedCatalog(sizeCap: SizeCap) = SavedBundleKind(
        versionNoun = "catalog version",
        fileNoun = "part",
        manifestName = CatalogManifest.FILE_NAME,
        manifestSizeCap = sizeCap.bytes.toLong(),
        fileSizeCap = sizeCap.bytes.toLong(),
        readManifest = { bytes, subject -> savedManifest(bytes = bytes, subject = subject, sizeCap = sizeCap) },
    )

    private fun savedManifest(bytes: ByteArray, subject: String, sizeCap: SizeCap): SavedManifest = try {
        val manifest = CatalogBundleReader.readManifest(manifest = bytes, sizeCap = sizeCap)
        SavedManifest(
            version = manifest.version.value,
            files = manifest.parts.map { SavedFile(path = it.file, fingerprint = it.fingerprint) },
        )
    } catch (cause: CatalogFileException) {
        throw StepException(message = "The $subject is not valid: ${cause.message}", cause = cause)
    }
}
