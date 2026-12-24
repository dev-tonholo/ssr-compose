package dev.tonholo.ssrcompose.tooling.font

import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.tooling.StepException
import dev.tonholo.ssrcompose.tooling.lock.LockFile
import dev.tonholo.ssrcompose.tooling.saved.SavedBundleKind
import dev.tonholo.ssrcompose.tooling.saved.SavedFile
import dev.tonholo.ssrcompose.tooling.saved.SavedManifest

/** `ssr/fonts.lock`: the same shape as `ssr/catalogs.lock`, under `fonts`. */
internal val fontLock = LockFile(section = "fonts")

internal val savedFontBundle = SavedBundleKind(
    versionNoun = "font version",
    fileNoun = "font file",
    manifestName = FontBundleManifest.FILE_NAME,
    manifestSizeCap = FontBundleReader.MANIFEST_SIZE_CAP.toLong(),
    fileSizeCap = FontBundleReader.FONT_FILE_SIZE_CAP.toLong(),
    readManifest = { bytes, subject ->
        val manifest = readFontManifest(bytes = bytes, subject = subject)
        SavedManifest(
            version = manifest.version.value,
            files = manifest.fonts.map { SavedFile(path = it.file, fingerprint = it.fingerprint) },
        )
    },
)

internal fun readFontManifest(bytes: ByteArray, subject: String): FontBundleManifest = try {
    FontBundleReader.read(bytes = bytes)
} catch (cause: FontBundleException) {
    throw StepException(message = "The $subject is not valid: ${cause.message}", cause = cause)
}
