package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.TextStyleSpec

/** Draws the string of [node] in its style, or nothing when [fonts] has no family of the name it names. */
@Composable
internal fun DocumentText(node: DocumentNode.Text, fonts: DocumentFonts, modifier: Modifier = Modifier) {
    val family = fonts.familyOf(name = node.style.family) ?: return
    BasicText(
        text = node.text,
        modifier = modifier,
        style = node.style.toTextStyle(family = family),
        overflow = node.overflow.toTextOverflow(),
        maxLines = node.maxLines ?: Int.MAX_VALUE,
    )
}

private fun TextStyleSpec.toTextStyle(family: FontFamily) = TextStyle(
    color = color.toColor(),
    fontSize = size.sp,
    fontWeight = FontWeight(weight = weight),
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    fontSynthesis = FontSynthesis.None,
    fontFamily = family,
    textAlign = align.toTextAlign(),
    lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,
)

private fun TextStyleSpec.Align.toTextAlign(): TextAlign = when (this) {
    TextStyleSpec.Align.Start -> TextAlign.Start
    TextStyleSpec.Align.Center -> TextAlign.Center
    TextStyleSpec.Align.End -> TextAlign.End
    TextStyleSpec.Align.Justify -> TextAlign.Justify
}

private fun DocumentNode.Text.Overflow.toTextOverflow(): TextOverflow = when (this) {
    DocumentNode.Text.Overflow.Clip -> TextOverflow.Clip
    DocumentNode.Text.Overflow.Ellipsis -> TextOverflow.Ellipsis
}
