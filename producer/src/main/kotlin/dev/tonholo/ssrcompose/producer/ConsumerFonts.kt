package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily

/**
 * Font families available to the open producer screen.
 *
 * [default] is the bundled Roboto family. [family] gives the families of the session's font bundle. A producer does not
 * accept an app that names a font version yet, so no session holds a bundle.
 */
@Immutable
public class ConsumerFonts internal constructor(
    public val default: FontFamily = bundledRobotoFamily(),
    internal val version: FontBundleVersion? = null,
    private val families: Map<String, FontFamily> = emptyMap(),
) {
    private val names: Map<FontFamily, String> = buildMap {
        families.forEach { (name, family) -> getOrPut(key = family) { name } }
    }

    /**
     * Returns the font family named [name] from the session's font bundle.
     *
     * @throws IllegalStateException if the bundle has no family of that name, or the app declares no font.
     */
    public fun family(name: String): FontFamily = checkNotNull(families[name]) { missing(name = name) }

    /** The name of [family] in the bundle. Of several names with the same files, the first in the bundle's order. */
    internal fun nameOf(family: FontFamily): String? = names[family]

    private fun missing(name: String): String {
        val held = version
            ?: return "Font family '$name' is not available because the app declares no font"
        return "Font family '$name' is not in font version ${held.value}, which has: ${families.keys.joinToString()}"
    }
}
