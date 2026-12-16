package dev.tonholo.ssrcompose.producer

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.producer.internal.text.LocalScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.LocalServerTextLayout
import dev.tonholo.ssrcompose.producer.internal.text.MinLinesCache
import dev.tonholo.ssrcompose.producer.internal.text.ScaledText
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextMeasurePolicy
import dev.tonholo.ssrcompose.producer.internal.text.scaledOn
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextColor
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.scaledTextMaxLines
import dev.tonholo.ssrcompose.producer.internal.text.validateMinMaxLines

private const val INLINE_CONTENT_TAG = "androidx.compose.foundation.text.inlineContent"

/**
 * A copy of foundation's `BasicText` for a [String] that lays the text out at the size the device draws it, from the
 * device's font scale curve, and marks it so the producer can send it. The compiler plugin puts it in place of each
 * call to `BasicText` in server code. Server code never calls it. Outside a producer screen it is `BasicText`.
 *
 * The parameters are those of `BasicText`.
 */
@InternalSsrComposeApi
@Composable
public fun ScaledBasicText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    color: ColorProducer? = null,
    autoSize: TextAutoSize? = null,
) {
    validateMinMaxLines(minLines = minLines, maxLines = maxLines)
    val mark = ScaledTextMark(style = style, maxLines = maxLines, overflow = overflow, softWrap = softWrap)
    val scene = LocalScaledTextScene.current
    val textLayout = LocalServerTextLayout.current
    if (autoSize == null && onTextLayout == null && hasEngineContext(scene = scene, textLayout = textLayout)) {
        EngineMeasuredText(
            annotatedText = AnnotatedString(text = text),
            modifier = modifier,
            mark = mark,
            minLines = minLines,
            color = color,
            scene = checkNotNull(scene),
            textLayout = checkNotNull(textLayout),
        )
    } else {
        ScaledText(
            mark = mark,
            modifier = modifier,
            scaled = autoSize == null,
            color = color,
            hasTextLayoutCallback = onTextLayout != null,
        ) { scaledModifier, scaledStyle ->
            BasicText(
                text = text,
                modifier = scaledModifier,
                style = scaledStyle,
                onTextLayout = onTextLayout,
                overflow = overflow,
                softWrap = softWrap,
                maxLines = maxLines,
                minLines = minLines,
                color = color,
                autoSize = autoSize,
            )
        }
    }
}

/**
 * A copy of foundation's `BasicText` for an [AnnotatedString], like the one for a [String].
 *
 * The parameters are those of `BasicText`.
 */
@InternalSsrComposeApi
@Composable
public fun ScaledBasicText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    inlineContent: Map<String, InlineTextContent> = mapOf(),
    color: ColorProducer? = null,
    autoSize: TextAutoSize? = null,
) {
    validateMinMaxLines(minLines = minLines, maxLines = maxLines)
    val mark = ScaledTextMark(
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
        hasSeveralStyles = text.hasSeveralStyles(inlineContent = inlineContent),
    )
    val scene = LocalScaledTextScene.current
    val textLayout = LocalServerTextLayout.current
    if (autoSize == null && onTextLayout == null && hasEngineContext(scene = scene, textLayout = textLayout)) {
        EngineMeasuredText(
            annotatedText = text,
            modifier = modifier,
            mark = mark,
            minLines = minLines,
            color = color,
            scene = checkNotNull(scene),
            textLayout = checkNotNull(textLayout),
        )
    } else {
        ScaledText(
            mark = mark,
            modifier = modifier,
            scaled = autoSize == null,
            color = color,
            hasTextLayoutCallback = onTextLayout != null,
        ) { scaledModifier, scaledStyle ->
            BasicText(
                text = text,
                modifier = scaledModifier,
                style = scaledStyle,
                onTextLayout = onTextLayout,
                overflow = overflow,
                softWrap = softWrap,
                maxLines = maxLines,
                minLines = minLines,
                inlineContent = inlineContent,
                color = color,
                autoSize = autoSize,
            )
        }
    }
}

private fun hasEngineContext(scene: ScaledTextScene?, textLayout: ServerTextLayout?): Boolean =
    scene != null && textLayout != null

@Composable
private fun EngineMeasuredText(
    annotatedText: AnnotatedString,
    modifier: Modifier,
    mark: ScaledTextMark,
    minLines: Int,
    color: ColorProducer?,
    scene: ScaledTextScene,
    textLayout: ServerTextLayout,
) {
    val ambient = LocalDensity.current
    val scaling = remember(scene, mark, ambient) {
        mark.style.scaledOn(scene = scene, ambient = ambient, mark = mark)
    }
    val minLinesCache = remember(textLayout) { MinLinesCache() }
    val measurePolicy = remember(textLayout, scene, mark, annotatedText.text, minLines, minLinesCache) {
        ServerTextMeasurePolicy(
            text = annotatedText.text,
            mark = mark,
            minLines = minLines,
            scene = scene,
            layout = textLayout,
            minLinesCache = minLinesCache,
        )
    }
    val textModifier = modifier.semantics {
        this.text = annotatedText
        this[scaledTextMark] = mark
        this[scaledTextMaxLines] = { measurePolicy.effectiveMaxLines }
        color?.let { this[scaledTextColor] = it }
    }
    val density = scaling?.density ?: ambient
    CompositionLocalProvider(LocalDensity provides density) {
        Layout(
            modifier = textModifier,
            measurePolicy = measurePolicy,
        )
    }
}

private fun AnnotatedString.hasSeveralStyles(inlineContent: Map<String, InlineTextContent>): Boolean =
    spanStyles.isNotEmpty() || paragraphStyles.isNotEmpty() ||
        (inlineContent.isNotEmpty() && getStringAnnotations(tag = INLINE_CONTENT_TAG, start = 0, end = length)
            .any { it.item in inlineContent })
