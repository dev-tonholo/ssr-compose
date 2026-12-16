package dev.tonholo.ssrcompose.producer.text.layoutlib

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/**
 * The intrinsic widths of a text, in whole px as Compose ceils them: [minWidthPx] is the widest of the ten
 * longest pieces by character count between line break opportunities, and [maxWidthPx] the width of the text on
 * one line.
 */
@InternalSsrComposeApi
public data class TextIntrinsics(public val minWidthPx: Int, public val maxWidthPx: Int)
