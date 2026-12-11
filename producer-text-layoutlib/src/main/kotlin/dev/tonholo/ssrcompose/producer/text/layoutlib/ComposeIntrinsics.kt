/*
 * Copyright 2019 The Android Open Source Project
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
// Modified for ssr-compose from Compose 1.13.0 ui-text-android,
// androidx/compose/ui/text/android/LayoutIntrinsics.android.kt: only the min and max intrinsic widths of a text with
// no letter spacing or character style spans are kept, ceiled to whole pixels as Compose's paragraph does.

package dev.tonholo.ssrcompose.producer.text.layoutlib

import android.text.Layout
import android.text.TextPaint
import java.text.BreakIterator
import java.text.StringCharacterIterator
import java.util.PriorityQueue
import kotlin.math.ceil

private const val LONGEST_WORD_CANDIDATES = 10

private val byLength = Comparator<IntRange> { left, right -> left.length() - right.length() }

private fun IntRange.length(): Int = last - first

/** The width Compose gives [text] on one line. Pass [boringWidthPx] when the text is boring, or null when it is not. */
internal fun composeMaxIntrinsicWidthPx(text: String, paint: TextPaint, boringWidthPx: Int?): Int =
    boringWidthPx ?: ceil(Layout.getDesiredWidth(text, paint)).toInt()

/**
 * The width of the widest of the ten longest pieces of [text] by character count between line break
 * opportunities, as Compose does.
 */
internal fun composeMinIntrinsicWidthPx(text: String, paint: TextPaint): Int {
    val longestPieces = text.longestPieces(paint = paint)
    val widest = longestPieces.maxOfOrNull { Layout.getDesiredWidth(text, it.first, it.last, paint) } ?: 0f
    return ceil(widest).toInt()
}

private fun String.longestPieces(paint: TextPaint): PriorityQueue<IntRange> {
    val iterator = BreakIterator.getLineInstance(paint.textLocale)
    iterator.text = StringCharacterIterator(this)
    val longest = PriorityQueue(LONGEST_WORD_CANDIDATES, byLength)
    var start = 0
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        longest.keepIfLong(piece = IntRange(start = start, endInclusive = end))
        start = end
        end = iterator.next()
    }
    return longest
}

private fun PriorityQueue<IntRange>.keepIfLong(piece: IntRange) {
    val shortest = peek()
    when {
        size < LONGEST_WORD_CANDIDATES -> add(piece)
        shortest != null && shortest.length() < piece.length() -> {
            poll()
            add(piece)
        }
    }
}
