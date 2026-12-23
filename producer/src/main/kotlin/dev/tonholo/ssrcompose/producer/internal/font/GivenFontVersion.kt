package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontEntry

/** A font version given to the producer builder: its [manifest], and its [files] in the order of the manifest. */
internal class GivenFontVersion(val manifest: FontBundleManifest, files: List<GivenFontFile>) {
    val files: List<GivenFontFile> = files.associateBy { it.entry.file }
        .let { byName -> manifest.fonts.map { entry -> byName.getValue(key = entry.file) } }
}

internal class GivenFontFile(val entry: FontEntry, val bytes: ByteArray)
