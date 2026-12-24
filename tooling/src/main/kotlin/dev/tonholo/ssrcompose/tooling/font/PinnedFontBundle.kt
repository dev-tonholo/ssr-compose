package dev.tonholo.ssrcompose.tooling.font

import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.tooling.fingerprint.FingerprintCheck
import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import dev.tonholo.ssrcompose.tooling.output.RelativePath
import dev.tonholo.ssrcompose.tooling.sync.ListedFileFetch
import dev.tonholo.ssrcompose.tooling.sync.PinnedBundle
import dev.tonholo.ssrcompose.tooling.sync.PinnedManifest
import java.io.File

/** A held font bundle, as `ssrFontSync` saves and pins it. */
internal class PinnedFontBundle(bundle: HeldFontBundle) : PinnedBundle {
    override val version: String = fontVersionOf(text = bundle.version).value
    override val location: String = bundle.location
    override val versionKind: String = "font version"
    override val manifestFileName: String = FontBundleManifest.FILE_NAME
    override val manifestSizeCap: Long = FontBundleReader.MANIFEST_SIZE_CAP.toLong()
    override val syncStep: String = FontStepNames.SYNC

    override fun readManifest(bytes: ByteArray, subject: String): PinnedManifest =
        PinnedFontManifest(manifest = readFontManifest(bytes = bytes, subject = subject), versionName = versionName)
}

private class PinnedFontManifest(
    private val manifest: FontBundleManifest,
    private val versionName: String,
) : PinnedManifest {
    override val version: String = manifest.version.value

    override fun isSaved(folder: File): Boolean = true

    override fun stageFiles(staged: OutputFolder, pinned: Boolean, fetch: ListedFileFetch) {
        manifest.fonts.forEach { entry ->
            val subject = "font file ${entry.file} of $versionName"
            val sizeCap = FontBundleReader.FONT_FILE_SIZE_CAP
            val bytes = fetch.fetch(fileName = entry.file, sizeCap = sizeCap, subject = subject)
            FingerprintCheck.require(bytes = bytes, fingerprint = entry.fingerprint, subject = subject)
            staged.write(path = RelativePath(value = entry.file), bytes = bytes)
        }
    }
}
