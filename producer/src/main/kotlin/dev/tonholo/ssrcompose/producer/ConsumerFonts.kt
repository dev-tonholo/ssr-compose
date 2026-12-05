package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily

/**
 * Font families available to the open producer screen.
 *
 * [default] is the bundled Roboto family. Named families from a font bundle will be resolved by [family] once bundle
 * loading is added.
 */
@Immutable
public class ConsumerFonts internal constructor(
    public val default: FontFamily = bundledRobotoFamily(),
) {
    /**
     * Returns the font family named [name] from the session's font bundle.
     */
    public fun family(name: String): FontFamily {
        error("Font family '$name' is not available because no font bundle is held")
    }
}
