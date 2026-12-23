package dev.tonholo.ssrcompose.producer.internal.font

import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont

/**
 * The font bundles a producer holds: the families of each version by their name, in the order of its `fonts.json`, and
 * the [engineFonts] of their files by identity.
 */
internal class HeldFonts(
    private val familiesByVersion: Map<FontBundleVersion, Map<String, FontFamily>>,
    val engineFonts: Map<String, TextFont>,
) {
    /** These fonts and the versions of [families], with [engineFonts] for the files of both. */
    fun plus(families: Map<FontBundleVersion, Map<String, FontFamily>>, engineFonts: Map<String, TextFont>): HeldFonts =
        HeldFonts(familiesByVersion = familiesByVersion + families, engineFonts = engineFonts)

    val versions: Set<FontBundleVersion> get() = familiesByVersion.keys

    fun familiesOf(version: FontBundleVersion): Map<String, FontFamily>? = familiesByVersion[version]

    companion object {
        val Empty: HeldFonts = HeldFonts(familiesByVersion = emptyMap(), engineFonts = emptyMap())
    }
}
