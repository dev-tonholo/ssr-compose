package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

internal const val TEXT_ROW_SIDE = 20f
private const val FIRST_TEXT_ROW_ID = 100

internal fun textRowLabel(index: Int) = "text-$index"

internal fun textRowId(index: Int) = FIRST_TEXT_ROW_ID + index

/** A scroll of [rows] texts, each [TEXT_ROW_SIDE] high, where the rows named in [changed] say something else. */
internal fun textRowsDocument(rows: Int, changed: Map<Int, String> = emptyMap()): ScreenDocument = scrollOf(
    children = List(size = rows) { index ->
        DocumentNode.Text(
            id = textRowId(index = index),
            x = 0f,
            y = index * TEXT_ROW_SIDE,
            width = VIEWPORT_SIDE,
            height = TEXT_ROW_SIDE,
            text = changed[index] ?: textRowLabel(index = index),
            style = plainStyle(),
        )
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = rows * TEXT_ROW_SIDE,
)
