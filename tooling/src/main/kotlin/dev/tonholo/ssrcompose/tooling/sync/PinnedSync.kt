package dev.tonholo.ssrcompose.tooling.sync

import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.tooling.StepException
import dev.tonholo.ssrcompose.tooling.fetch.LocationFetcher
import dev.tonholo.ssrcompose.tooling.fetch.UnreachableLocationException
import dev.tonholo.ssrcompose.tooling.fetch.withoutSecrets
import dev.tonholo.ssrcompose.tooling.lock.LockEntry
import dev.tonholo.ssrcompose.tooling.lock.LockFile
import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import dev.tonholo.ssrcompose.tooling.output.RelativePath
import java.io.File

private const val NO_SAVED_COPY = "No copy is saved."

private class Fetched(val manifest: PinnedManifest, val bytes: ByteArray)

/**
 * Syncs one held bundle into the folder of its version under [savedRoot], and pins its manifest in [lockFile].
 */
internal class PinnedSync(
    private val fetcher: LocationFetcher,
    private val savedRoot: File,
    private val lock: LockFile,
    private val lockFile: File,
    private val report: (String) -> Unit,
) {
    fun sync(bundle: PinnedBundle, update: Boolean) {
        val pin = lock.read(file = lockFile).firstOrNull { it.version == bundle.version }
        val savedFolder = savedRoot.resolve(bundle.version)
        val hasSavedCopy = pin != null && savedFolder.isDirectory
        val manifestBytes = fetchManifest(bundle = bundle, hasSavedCopy = hasSavedCopy) ?: return
        val manifest = readFetchedManifest(bytes = manifestBytes, bundle = bundle)
        val fetched = Fetched(manifest = manifest, bytes = manifestBytes)
        val matchesPin = pin?.fingerprint == Fingerprint.of(bytes = manifestBytes)
        when {
            update || pin == null -> save(bundle = bundle, fetched = fetched, pinned = matchesPin)
            matchesPin && hasSavedCopy && manifest.isSaved(folder = savedFolder) ->
                recordLocation(bundle = bundle, pin = pin)
            matchesPin -> save(bundle = bundle, fetched = fetched, pinned = matchesPin)
            hasSavedCopy -> report(changedMessage(bundle = bundle))
            else -> throw StepException(message = changedMessage(bundle = bundle, kept = NO_SAVED_COPY))
        }
    }

    private fun fetchManifest(bundle: PinnedBundle, hasSavedCopy: Boolean): ByteArray? = try {
        val subject = manifestSubject(bundle = bundle)
        fetcher.fetch(location = bundle.location, sizeCap = bundle.manifestSizeCap, subject = subject)
    } catch (cause: UnreachableLocationException) {
        if (!hasSavedCopy) {
            val message = "${cause.message}, and no copy is saved for ${bundle.versionName}"
            throw StepException(message = message, cause = cause)
        }
        report("${cause.message}. The saved copy of ${bundle.versionName} is kept.")
        null
    }

    private fun readFetchedManifest(bytes: ByteArray, bundle: PinnedBundle): PinnedManifest {
        val subject = manifestSubject(bundle = bundle)
        val manifest = bundle.readManifest(bytes = bytes, subject = subject)
        if (manifest.version != bundle.version) {
            val other = "${bundle.versionKind} ${manifest.version}"
            throw StepException(message = "The $subject is for $other, not the declared ${bundle.version}")
        }
        return manifest
    }

    private fun save(bundle: PinnedBundle, fetched: Fetched, pinned: Boolean) {
        val fingerprint = Fingerprint.of(bytes = fetched.bytes)
        val pin = LockEntry(version = bundle.version, location = bundle.location, fingerprint = fingerprint)
        OutputFolder.replace(target = savedRoot.resolve(bundle.version)) { staged ->
            fetched.manifest.stageFiles(staged = staged, pinned = pinned) { fileName, sizeCap, subject ->
                fetchListed(bundle = bundle, fileName = fileName, sizeCap = sizeCap, subject = subject)
            }
            staged.write(path = RelativePath(value = bundle.manifestFileName), bytes = fetched.bytes)
            pinInLock(entry = pin)
        }
    }

    private fun fetchListed(bundle: PinnedBundle, fileName: String, sizeCap: Long, subject: String): ByteArray = try {
        val location = fetcher.sibling(location = bundle.location, fileName = fileName)
        fetcher.fetch(location = location, sizeCap = sizeCap, subject = subject)
    } catch (cause: UnreachableLocationException) {
        val message = "${cause.message}. Nothing of ${bundle.versionName} is saved."
        throw StepException(message = message, cause = cause)
    }

    private fun recordLocation(bundle: PinnedBundle, pin: LockEntry) {
        if (pin.location == bundle.location) return
        pinInLock(entry = pin.copy(location = bundle.location))
    }

    private fun pinInLock(entry: LockEntry) {
        val others = lock.read(file = lockFile).filter { it.version != entry.version }
        lock.write(file = lockFile, entries = others + entry)
    }

    private fun manifestSubject(bundle: PinnedBundle) =
        "${bundle.manifestFileName} of ${bundle.versionName} at ${withoutSecrets(location = bundle.location)}"

    private fun changedMessage(bundle: PinnedBundle, kept: String = "The saved copy is kept.") =
        "The ${manifestSubject(bundle = bundle)} no longer matches ${lockFile.name}. $kept " +
            "Run ${bundle.syncStep} --update to replace it."
}
