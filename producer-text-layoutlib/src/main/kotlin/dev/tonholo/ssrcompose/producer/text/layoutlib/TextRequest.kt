package dev.tonholo.ssrcompose.producer.text.layoutlib

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import java.util.Locale

/**
 * One text to measure: [sizePx] is the font size, [widthPx] the width the text may use, [locale] the locale of the
 * device that shows it, [lineHeight] the height of each line or null for the font's own, and [layoutDirection]
 * the direction of the layout containing the text.
 *
 * @throws IllegalArgumentException when [sizePx] is negative or not finite, or [maxLines] is less than 1.
 */
@InternalSsrComposeApi
public data class TextRequest(
    public val text: String,
    public val font: TextFont,
    public val sizePx: Float,
    public val widthPx: Int,
    public val locale: Locale,
    public val lineHeight: TextLineHeight? = null,
    public val maxLines: Int = Int.MAX_VALUE,
    public val overflow: TextOverflow = TextOverflow.Clip,
    public val layoutDirection: TextLayoutDirection = TextLayoutDirection.Ltr,
) {
    init {
        require(sizePx.isFinite() && sizePx >= 0f) { "sizePx must be 0 or more, not $sizePx" }
        require(maxLines >= 1) { "maxLines must be 1 or more, not $maxLines" }
    }
}

/** The direction of the layout containing a [TextRequest]. */
@InternalSsrComposeApi
public enum class TextLayoutDirection {
    Ltr,
    Rtl,
}
