package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val CHILD = 1
private const val CHANGED_TEXT = "changed"
private const val SECOND_REVISION = 2L
private const val INSERTED_INDEX = 5_000
private const val INSERTED_AT = 3
private const val REMOVED_AT = 5
private const val SWAPPED_AT = 7
private const val VISIBLE_ROWS = 10
private const val OLD_TAG = "old-"
private const val NEW_TAG = "new-"
private const val ROWS_HEIGHT = THOUSAND_ROWS * TEXT_ROW_SIDE

class ChildStateKeptTest {
    @Test
    fun `given a shown screen, when a revision changes a text, then the text shows by the time it is handled`() {
        // Arrange
        val shown = mutableStateOf(
            value = shownFrame(revision = FIRST_SHOWN_REVISION, document = textRowsDocument(rows = THOUSAND_ROWS)),
        )
        val handled = mutableListOf<Long>()
        val components = RowsProbe().components

        withDesktopScene { scene ->
            val showing = mutableListOf<Boolean>()
            val reports = ScreenReports(
                onHandled = { revision, _ ->
                    handled += revision
                    showing += scene.hasText(text = CHANGED_TEXT)
                },
            )
            scene.setContent {
                ScreenContent(
                    shown = shown.value,
                    pending = null,
                    components = components,
                    reports = reports,
                )
            }
            scene.settle()
            val shownBefore = scene.hasText(text = CHANGED_TEXT)

            // Act
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = textRowsDocument(rows = THOUSAND_ROWS, changed = mapOf(CHILD to CHANGED_TEXT)),
                held = shown.value.applied,
            )
            scene.settle()

            // Assert
            assertEquals(expected = listOf(FIRST_SHOWN_REVISION, SECOND_REVISION), actual = handled)
            assertFalse(actual = shownBefore)
            assertEquals(expected = listOf(false, true), actual = showing)
        }
    }

    @Test
    fun `given a shown screen, when a revision inserts a row and changes another, then both show when it is handled`() {
        // Arrange
        val shown = mutableStateOf(
            value = shownFrame(revision = FIRST_SHOWN_REVISION, document = textRowsDocument(rows = THOUSAND_ROWS)),
        )
        val withInsertedAndChanged = textRowsWithInsertedAndChanged()
        val components = RowsProbe().components

        withDesktopScene { scene ->
            val showing = mutableListOf<List<Boolean>>()
            val reports = ScreenReports(
                onHandled = { _, _ ->
                    showing += listOf(CHANGED_TEXT, textRowLabel(index = INSERTED_INDEX)).map { text ->
                        scene.hasText(text = text)
                    }
                },
            )
            scene.setContent {
                ScreenContent(
                    shown = shown.value,
                    pending = null,
                    components = components,
                    reports = reports,
                )
            }
            scene.settle()

            // Act
            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = withInsertedAndChanged,
                held = shown.value.applied,
            )
            scene.settle()

            // Assert
            assertEquals(expected = listOf(listOf(false, false), listOf(true, true)), actual = showing)
        }
    }

    @Test
    fun `given a thousand rows, when rows are inserted, removed and swapped, then each keeps its box and state`() {
        // Arrange
        val counters = mutableMapOf<String, RowCounter>()
        val components = countingRows(counters = counters)
        val original = (0 until THOUSAND_ROWS).toList()
        val inserted = original.toMutableList().apply { add(index = INSERTED_AT, element = INSERTED_INDEX) }
        val removed = inserted.toMutableList().apply { removeAt(index = REMOVED_AT) }
        val removedLabel = rowLabel(index = inserted[REMOVED_AT])
        val swapped = removed.toMutableList().apply { Collections.swap(this, SWAPPED_AT, SWAPPED_AT + 1) }
        val shown = mutableStateOf(
            value = shownFrame(revision = FIRST_SHOWN_REVISION, document = rowsInOrder(order = original)),
        )

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(
                    shown = shown.value,
                    pending = null,
                    components = components,
                    reports = ScreenReports(),
                )
            }
            scene.settle()
            counters.forEach { (label, counter) -> counter.value = counterOf(label = label) }

            // Act
            listOf(inserted, removed, swapped).forEachIndexed { index, order ->
                shown.value = shownFrame(
                    revision = SECOND_REVISION + index,
                    document = rowsInOrder(order = order),
                    held = shown.value.applied,
                )
                scene.settle()
            }

            // Assert
            val rows = scene.rows()
            val visible = rows.filter { row -> row.isPlaced }.sortedBy { row -> row.y }.take(n = VISIBLE_ROWS)
            val expectedLabels = swapped.take(n = VISIBLE_ROWS).map { index -> rowLabel(index = index) }
            assertEquals(expected = expectedLabels, actual = visible.map { row -> row.label })
            assertEquals(expected = List(size = VISIBLE_ROWS) { it * ROW_SIDE }, actual = visible.map { it.y })
            assertFalse(actual = rows.any { row -> row.label == removedLabel })
            assertEquals(expected = 0, actual = counters.getValue(key = rowLabel(index = INSERTED_INDEX)).value)
            original.filter { index -> rowLabel(index = index) != removedLabel }.forEach { index ->
                val label = rowLabel(index = index)
                val actual = counters.getValue(key = label).value
                assertEquals(expected = counterOf(label = label), actual = actual, message = label)
            }
        }
    }

    @Test
    fun `given a shown screen, when the drawing changes and no node does, then every child is drawn by the new one`() {
        // Arrange
        val old = CountingDrawing(tag = OLD_TAG)
        val new = CountingDrawing(tag = NEW_TAG)
        val drawing = mutableStateOf<NodeDrawing>(value = old)
        val nodes = textNodes(count = THOUSAND_ROWS)

        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(nodes = nodes, width = VIEWPORT_SIDE, height = ROWS_HEIGHT, drawing = drawing.value)
            }
            scene.settle()

            // Act
            drawing.value = new
            scene.settle()

            // Assert
            assertEquals(expected = nodes.map { node -> node.id }, actual = new.drawn)
            assertTrue(actual = scene.hasText(text = NEW_TAG + textRowLabel(index = 0)))
        }
    }
}

private fun textRowsWithInsertedAndChanged(): ScreenDocument {
    val order = List(size = THOUSAND_ROWS) { it }.toMutableList()
    order.add(index = INSERTED_AT, element = INSERTED_INDEX)
    return scrollOf(
        children = order.mapIndexed { position, index ->
            textNode(
                index = index,
                y = position * TEXT_ROW_SIDE,
                text = CHANGED_TEXT.takeIf { index == CHILD },
            )
        },
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        content = order.size * TEXT_ROW_SIDE,
    )
}

private fun rowsInOrder(order: List<Int>) = scrollOf(
    children = order.mapIndexed { position, index ->
        rowNode(index = index, x = 0f, y = position * ROW_SIDE, width = VIEWPORT_SIDE, height = ROW_SIDE)
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = order.size * ROW_SIDE,
)

/** A number the test writes into a row's state, to read it back from whichever row ends up holding that state. */
private class RowCounter(var value: Int = 0)

private fun counterOf(label: String) = label.removePrefix(prefix = "row-").toInt() + 1

private fun countingRows(counters: MutableMap<String, RowCounter>) = AppComponents(
    fonts = DocumentFonts { null },
    bindings = ComponentBindings {
        bind(name = ROW) { scope ->
            val label = scope.text(name = LABEL)
            counters[label] = remember { RowCounter() }
            Box(modifier = Modifier.fillMaxSize().semantics { contentDescription = label })
        }
    },
)
