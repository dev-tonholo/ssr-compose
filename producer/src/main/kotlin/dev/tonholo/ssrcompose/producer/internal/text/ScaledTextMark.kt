package dev.tonholo.ssrcompose.producer.internal.text

import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/** The server's text inputs, before any scaling done for layout. */
internal data class ScaledTextMark(
    val style: TextStyle,
    val maxLines: Int = Int.MAX_VALUE,
    val overflow: TextOverflow = TextOverflow.Clip,
    val softWrap: Boolean = true,
    val hasSeveralStyles: Boolean = false,
) {
    val sizeSp: Float get() = if (style.fontSize.isSp) style.fontSize.value else DEFAULT_FONT_SIZE_SP
    val lineHeightSp: Float? get() = style.lineHeight.takeIf { it.isSp }?.value
}

internal val scaledTextMark: SemanticsPropertyKey<ScaledTextMark> =
    SemanticsPropertyKey(name = "ScaledTextMark")

internal val scaledTextColor: SemanticsPropertyKey<ColorProducer> =
    SemanticsPropertyKey(name = "ScaledTextColor")

internal val scaledTextMaxLines: SemanticsPropertyKey<() -> Int> =
    SemanticsPropertyKey(name = "ScaledTextMaxLines")

internal val textLayoutCallbackMark: SemanticsPropertyKey<Unit> =
    SemanticsPropertyKey(name = "TextLayoutCallbackMark")
