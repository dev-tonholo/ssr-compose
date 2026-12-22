package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/**
 * The font families the consumer draws document text with, by the family name a text style names.
 */
internal fun interface DocumentFonts {
    /**
     * The family called [name], or the bundled Roboto when [name] is null.
     * Returns null when the app has no family of that name; such a text is not drawn.
     */
    fun familyOf(name: String?): FontFamily?
}

/** The fonts the library carries itself: the bundled Roboto, for text that names no family. */
@Composable
internal expect fun rememberBundledFonts(): DocumentFonts

/** Resolves the bundled family for text whose style has no family name. */
internal fun bundledRobotoFonts(family: FontFamily) = DocumentFonts { name -> family.takeIf { name == null } }

/** The [bundled] family for text whose style has no family name, else the app's family of that name. */
internal fun appFonts(bundled: DocumentFonts, families: Map<String, FontFamily>) = DocumentFonts { name ->
    if (name == null) bundled.familyOf(name = null) else families[name]
}
