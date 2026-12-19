package dev.tonholo.ssrcompose.contracttests.textgate

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * What a case hands to both measurements, the query's and the fixed box's, as Compose types.
 */
fun TextMeasureCase.styleWith(loadedFont: LoadedFont): TextStyle = TextStyle(
    fontFamily = loadedFont.family,
    fontWeight = FontWeight(font.weight),
    fontStyle = if (font.isItalic) FontStyle.Italic else FontStyle.Normal,
    fontSize = sizeInSp.sp,
    lineHeight = lineHeightInSp?.sp ?: TextUnit.Unspecified,
)

fun TextMeasureCase.densityAt(deviceDensity: Float): Density = Density(density = deviceDensity, fontScale = fontScale)

val TextMeasureCase.overflow: TextOverflow
    get() = if (limit.isEllipsis) TextOverflow.Ellipsis else TextOverflow.Clip

fun TextQuery.toConstraints(): Constraints = Constraints(
    minWidth = minWidthInPx,
    maxWidth = maxWidthInPx ?: Constraints.Infinity,
    minHeight = 0,
    maxHeight = maxHeightInPx ?: Constraints.Infinity,
)
