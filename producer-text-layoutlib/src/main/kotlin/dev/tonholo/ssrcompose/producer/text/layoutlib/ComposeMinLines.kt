/*
 * Copyright 2023 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
// Modified for ssr-compose from Compose 1.13.0 foundation,
// androidx/compose/foundation/text/modifiers/MinLinesConstrainer.kt: only the height of minLines lines of one style
// is kept, measured by the text engine, and the caller applies any maximum height.

package dev.tonholo.ssrcompose.producer.text.layoutlib

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

private const val REFERENCE_CHARACTERS = "HHHHHHHHHH"
private const val TWO_REFERENCE_LINES = "$REFERENCE_CHARACTERS\n$REFERENCE_CHARACTERS"
private const val TWO_LINES = 2

/**
 * The height Compose gives [minLines] lines of [request]'s style, before any maximum height caps it. Only the style of
 * [request] counts, not its text, width, line limit or overflow.
 *
 * @throws IllegalArgumentException when [minLines] is less than 1.
 */
@InternalSsrComposeApi
public fun TextEngine.minLinesHeightPx(request: TextRequest, minLines: Int): Int {
    require(value = minLines >= 1) { "minLines must be 1 or more, not $minLines" }
    val oneLineHeightPx = measureReference(request = request, text = REFERENCE_CHARACTERS, maxLines = 1)
    val twoLinesHeightPx = measureReference(request = request, text = TWO_REFERENCE_LINES, maxLines = TWO_LINES)
    val lineHeightPx = (twoLinesHeightPx - oneLineHeightPx).toFloat()
    return Math.round(oneLineHeightPx.toFloat() + lineHeightPx * (minLines - 1)).coerceAtLeast(minimumValue = 0)
}

private fun TextEngine.measureReference(request: TextRequest, text: String, maxLines: Int): Int =
    measure(
        request = request.copy(text = text, widthPx = Int.MAX_VALUE, maxLines = maxLines, overflow = TextOverflow.Clip),
    ).heightPx
