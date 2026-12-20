package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.LocalConsumer

internal val Regular = FontWeight.Normal
internal val Medium = FontWeight.Medium
internal val Bold = FontWeight.Bold

/** Server text in the bundled Roboto family. */
@Composable
internal fun ShowcaseText(
    text: String,
    size: TextUnit,
    weight: FontWeight,
    color: Color,
    modifier: Modifier = Modifier,
    lineHeight: TextUnit = (size.value * LINE_HEIGHT_RATIO).sp,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontFamily = LocalConsumer.current.fonts.default,
            fontSize = size,
            fontWeight = weight,
            lineHeight = lineHeight,
        ),
    )
}

private const val LINE_HEIGHT_RATIO = 1.35f
