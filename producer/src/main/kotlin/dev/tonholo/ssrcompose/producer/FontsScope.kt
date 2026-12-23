package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.internal.font.GivenFontFile
import dev.tonholo.ssrcompose.producer.internal.font.GivenFontVersion

/**
 * Registers the font families of a single font version inside [ProducerBuilder.fonts].
 */
@ProducerDsl
public class FontsScope internal constructor(private val version: FontBundleVersion) {
    private val families = mutableSetOf<String>()

    private val files = mutableListOf<GivenFontFile>()

    /**
     * Registers the family [name], with the faces that [fonts] gives.
     *
     * @throws IllegalArgumentException if [name] is not a family name a font bundle may use or was already
     * registered, if [fonts] gives no font, or if it gives a weight out of range or one face twice.
     */
    public fun family(name: String, fonts: FontFamilyScope.() -> Unit) {
        val family = FontFamilyScope(family = name).apply(fonts).build()
        require(value = family.isNotEmpty()) { "Font family '$name' has no font." }
        require(value = name !in families) { "Font family '$name' is already registered in this font version." }
        manifestOf(files = files + family)
        families += name
        files += family
    }

    internal fun build(): GivenFontVersion {
        require(value = files.isNotEmpty()) { "Font version '${version.value}' has no family." }
        return GivenFontVersion(manifest = manifestOf(files = files), files = files)
    }

    private fun manifestOf(files: List<GivenFontFile>): FontBundleManifest =
        FontBundleManifest.sortedOf(version = version, fonts = files.map { it.entry })
}
