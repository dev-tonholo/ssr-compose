package dev.tonholo.ssrcompose.producer.internal.text

import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint

/**
 * The sp a text size of [dp] maps to on this curve, inverting [FontScaleCurve.spToDp].
 */
internal fun FontScaleCurve.dpToSp(dp: Float): Float {
    val first = points.first()
    val last = points.last()
    return when {
        dp <= first.dp -> dp * first.inverseRatio
        dp >= last.dp -> dp * last.inverseRatio
        else -> interpolateSp(dp = dp)
    }
}

private fun FontScaleCurve.interpolateSp(dp: Float): Float {
    val upperIndex = points.indexOfFirst { point -> point.dp >= dp }
    val lower = points[upperIndex - 1]
    val upper = points[upperIndex]
    val dpSpan = upper.dp - lower.dp
    if (dpSpan == 0f) return lower.sp
    val fraction = (dp - lower.dp) / dpSpan
    return lower.sp + fraction * (upper.sp - lower.sp)
}

private val FontScalePoint.inverseRatio: Float get() = sp / dp
