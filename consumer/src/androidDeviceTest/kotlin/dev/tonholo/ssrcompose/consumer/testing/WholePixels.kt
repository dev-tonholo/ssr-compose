package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** The size in dp that a report holds for [dp] on a screen of this density. */
fun Density.wholePixels(dp: Float): Float = dp.dp.roundToPx().toDp().value
