package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextColor
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextMaxLines
import dev.tonholo.ssrcompose.producer.internal.text.textLayoutCallbackMark
import kotlin.math.abs

private const val TEXT_SEPARATOR = ""
private const val BUNDLED_FAMILY_NAME = "Roboto"
private const val SIZE_TOLERANCE_DP = 0.01f
private val SENT_OVERFLOWS = mapOf(
    TextOverflow.Clip to DocumentNode.Text.Overflow.Clip,
    TextOverflow.Ellipsis to DocumentNode.Text.Overflow.Ellipsis,
)

/**
 * Reads a text node at [placement]. The text must carry the mark of `ScaledBasicText` and be laid out at the size
 * [fontScaleCurve] gives for it at the scene's [density]. The bundled Roboto of [fonts] is written as no family, which
 * the consumer draws with its own Roboto. A family of the session's font bundle is written by its name.
 *
 * @throws NotSendableException for several styles, inline content, an unscaled text, no font family,
 * `FontFamily.Default`, a family that is neither the bundled Roboto nor in [fonts], a weight or italic the family has
 * no file for, a font size that is not in sp, font features, its own locale, a style or a value the document cannot
 * hold.
 */
internal fun SemanticsNode.readText(
    placement: Placement,
    fontScaleCurve: FontScaleCurve,
    density: Density,
    fonts: ConsumerFonts,
): DocumentNode.Text {
    val texts = config[SemanticsProperties.Text]
    if (textLayoutCallbackMark in config) refuse(reason = NotSendableReason.TextLayoutCallback)
    val mark = config.getOrNull(scaledTextMark) ?: refuse(reason = NotSendableReason.UnscaledText)
    when {
        mark.hasSeveralStyles -> refuse(reason = NotSendableReason.SeveralStyles)
        mark.style.fontSize.isEm -> refuse(reason = NotSendableReason.RelativeFontSize)
        mark.style.lineHeight.isEm -> refuse(reason = NotSendableReason.RelativeLineHeight)
        !isOnCurve(mark = mark, curve = fontScaleCurve, sceneDensity = density) ->
            refuse(reason = NotSendableReason.UnscaledText)
        !mark.softWrap || mark.style.hasUnsentDrawing() -> refuse(reason = NotSendableReason.UnsupportedTextStyle)
        mark.style.hasUnsentParagraphStyle() -> refuse(reason = NotSendableReason.UnsupportedTextStyle)
    }
    val color = config.getOrNull(scaledTextColor)
    val style = mark.style.toSpec(
        alignment = mark.style.textAlign.toAlign(direction = layoutInfo.layoutDirection),
        mark = mark,
        fonts = fonts,
        overrideColor = color?.invoke() ?: Color.Unspecified,
    )
    val overflow = mark.overflow.toOverflow()
    val maxLines = config.getOrNull(scaledTextMaxLines)?.invoke() ?: mark.maxLines
    val semantics = readSemantics()
    val text = documentValue {
        DocumentNode.Text(
            id = id,
            x = placement.x,
            y = placement.y,
            width = placement.width,
            height = placement.height,
            text = texts.joinToString(separator = TEXT_SEPARATOR) { it.text },
            style = style,
            maxLines = maxLines.takeUnless { it == Int.MAX_VALUE },
            overflow = overflow,
            semantics = semantics,
        )
    }
    mark.style.refuseDroppedFields()
    return text
}

private fun SemanticsNode.isOnCurve(
    mark: ScaledTextMark,
    curve: FontScaleCurve,
    sceneDensity: Density,
): Boolean {
    if (!(mark.sizeSp > 0f)) return false
    val nodeDensity = layoutInfo.density
    val laidOutPx = nodeDensity.density * nodeDensity.fontScale * mark.sizeSp
    val expectedPx = sceneDensity.density * curve.spToDp(sp = mark.sizeSp)
    return abs(laidOutPx - expectedPx) <= SIZE_TOLERANCE_DP * sceneDensity.density
}

private fun TextStyle.toSpec(
    alignment: TextStyleSpec.Align,
    mark: ScaledTextMark,
    fonts: ConsumerFonts,
    overrideColor: Color,
): TextStyleSpec {
    val family = toSentFamily(fonts = fonts)
    val textColor = overrideColor.takeOrElse { color }.takeOrElse { Color.Black }.toDocumentColor()
    return documentValue {
        TextStyleSpec(
            family = family,
            size = mark.sizeSp,
            weight = (fontWeight ?: FontWeight.Normal).weight,
            italic = fontStyle == FontStyle.Italic,
            color = textColor,
            lineHeight = mark.lineHeightSp,
            align = alignment,
        )
    }
}

private fun TextStyle.toSentFamily(fonts: ConsumerFonts): String? {
    val family = fontFamily
    if (family == null || family == FontFamily.Default) refuse(reason = NotSendableReason.NoFontFamily)
    val name = if (family == fonts.default) {
        null
    } else {
        fonts.nameOf(family = family) ?: refuse(reason = NotSendableReason.UnknownFontFamily)
    }
    refuseUnavailableFace(family = family, familyName = name ?: BUNDLED_FAMILY_NAME)
    return name
}

private fun TextStyle.refuseUnavailableFace(family: FontFamily, familyName: String) {
    val weight = fontWeight ?: FontWeight.Normal
    val style = fontStyle ?: FontStyle.Normal
    val faces = (family as? FontListFontFamily)?.fonts.orEmpty()
    if (faces.none { it.weight == weight && it.style == style }) {
        val italic = if (style == FontStyle.Italic) " italic" else ""
        refuse(
            reason = NotSendableReason.UnavailableFontFace,
            detail = "$familyName, weight ${weight.weight}$italic",
        )
    }
}

private fun TextOverflow.toOverflow(): DocumentNode.Text.Overflow =
    SENT_OVERFLOWS[this] ?: refuse(reason = NotSendableReason.UnsupportedTextStyle)

private fun TextStyle.hasUnsentParagraphStyle(): Boolean =
    textDirection != TextDirection.Unspecified ||
        (lineHeightStyle != null && lineHeightStyle != LineHeightStyle.Default) ||
        (lineBreak != LineBreak.Unspecified && lineBreak != LineBreak.Simple) ||
        (hyphens != Hyphens.Unspecified && hyphens != Hyphens.None)

private fun TextStyle.refuseDroppedFields() {
    val field = when {
        !fontFeatureSettings.isNullOrEmpty() -> "fontFeatureSettings"
        !localeList.isNullOrEmpty() -> "localeList"
        else -> return
    }
    refuse(reason = NotSendableReason.UnsupportedTextStyle, detail = field)
}

private fun TextStyle.hasUnsentDrawing(): Boolean = listOf(
    letterSpacing != TextUnit.Unspecified,
    textDecoration !in setOf(null, TextDecoration.None),
    brush != null,
    shadow !in setOf(null, Shadow.None),
    baselineShift !in setOf(null, BaselineShift.None),
    textIndent !in setOf(null, TextIndent.None),
    background != Color.Unspecified,
    textGeometricTransform !in setOf(null, TextGeometricTransform()),
    drawStyle !in setOf(null, Fill),
).any { it }

private fun Color.takeOrElse(fallback: () -> Color): Color = if (this == Color.Unspecified) fallback() else this
