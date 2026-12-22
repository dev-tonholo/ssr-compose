package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import kotlinx.collections.immutable.ImmutableMap

private const val RESERVED_FAMILY = "default"

/**
 * The app's own fonts: the [version] of its font bundle and its [families], by the name server text uses.
 *
 * @throws IllegalArgumentException when a family is called `default`, which the font bundle format reserves.
 */
@Immutable
public class AppFonts(
    public val version: FontBundleVersion,
    public val families: ImmutableMap<String, FontFamily>,
) {
    init {
        require(RESERVED_FAMILY !in families) { "A font family cannot be called $RESERVED_FAMILY" }
    }
}
