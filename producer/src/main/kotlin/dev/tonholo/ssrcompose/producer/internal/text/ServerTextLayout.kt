package dev.tonholo.ssrcompose.producer.internal.text

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isUnspecified
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextLayoutDirection
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextLineHeight
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextOverflow as EngineTextOverflow
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import dev.tonholo.ssrcompose.producer.text.layoutlib.minLinesHeightPx

/**
 * Measures server text through [engine] using fonts from [fonts].
 */
internal class ServerTextLayout(
    private val engine: TextEngine,
    private val fonts: EngineFonts,
) {
    /** A layout on the same engine that also measures with [fonts], keyed by identity. */
    fun withFonts(fonts: Map<String, TextFont>): ServerTextLayout =
        ServerTextLayout(engine = engine, fonts = this.fonts + fonts)

    /** Builds a [TextRequest] for the given text inputs, or null when the font or font size cannot be measured. */
    fun requestFor(
        text: String,
        mark: ScaledTextMark,
        scene: ScaledTextScene,
        density: Float,
        layoutDirection: LayoutDirection,
        constraints: Constraints,
    ): TextRequest? {
        val style = mark.style
        val font = fonts.fontFor(
            family = style.fontFamily,
            weight = style.fontWeight ?: FontWeight.Normal,
            style = style.fontStyle ?: FontStyle.Normal,
        )
        val sizePx = resolvedSizePx(fontSize = style.fontSize, density = density, curve = scene.curve)
        if (font == null || sizePx == null) return null
        val widthPx = if ((mark.softWrap || mark.overflow == TextOverflow.Ellipsis) && constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            Constraints.Infinity
        }
        val finalMaxLines = if (!mark.softWrap && mark.overflow == TextOverflow.Ellipsis) 1 else mark.maxLines
        return TextRequest(
            text = text,
            font = font,
            sizePx = sizePx,
            widthPx = widthPx,
            locale = scene.locale,
            lineHeight = buildLineHeight(
                lineHeight = style.lineHeight,
                sizePx = sizePx,
                density = density,
                scene = scene,
            ),
            maxLines = finalMaxLines,
            overflow = mark.overflow.toEngineOverflow(),
            layoutDirection = layoutDirection.toEngineDirection(),
        )
    }

    fun measure(request: TextRequest): TextMeasurement = engine.measure(request = request)

    fun intrinsics(request: TextRequest): TextIntrinsics = engine.intrinsics(request = request)

    fun minLinesHeightPx(request: TextRequest, minLines: Int): Int =
        engine.minLinesHeightPx(request = request, minLines = minLines)
}

private fun resolvedSizePx(fontSize: TextUnit, density: Float, curve: FontScaleCurve): Float? {
    val sizeSp = when {
        fontSize.isUnspecified -> DEFAULT_FONT_SIZE_SP
        fontSize.isSp && fontSize.value > 0f -> fontSize.value
        else -> return null
    }
    return (density * curve.spToDp(sp = sizeSp)).takeIf { it.isFinite() && it >= 0f }
}

private fun buildLineHeight(
    lineHeight: TextUnit,
    sizePx: Float,
    density: Float,
    scene: ScaledTextScene,
): TextLineHeight? {
    val lineHeightSp = lineHeight.value.takeIf { lineHeight.isSp && it.isFinite() && it >= 0f } ?: return null
    val px = density * scene.curve.spToDp(sp = lineHeightSp)
    val sizePxAsSp = scene.curve.dpToSp(dp = sizePx / density)
    return TextLineHeight(
        sp = lineHeightSp,
        px = px,
        sizePxAsSp = sizePxAsSp,
        fontScale = scene.fontScale,
    )
}

private fun TextOverflow.toEngineOverflow(): EngineTextOverflow = when (this) {
    TextOverflow.Ellipsis -> EngineTextOverflow.Ellipsis
    else -> EngineTextOverflow.Clip
}

private fun LayoutDirection.toEngineDirection(): TextLayoutDirection = when (this) {
    LayoutDirection.Ltr -> TextLayoutDirection.Ltr
    LayoutDirection.Rtl -> TextLayoutDirection.Rtl
}
