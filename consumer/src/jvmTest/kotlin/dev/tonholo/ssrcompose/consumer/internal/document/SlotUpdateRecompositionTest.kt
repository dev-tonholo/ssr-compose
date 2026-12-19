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
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

private const val PANEL = "panel"
private const val CONTENT = "content"
private const val PANEL_ID = 2
private const val MOVED_ROWS = 3
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L

class SlotUpdateRecompositionTest {
    @Test
    fun `given rows in a slot, when they change places, then each keeps its state`() {
        // Arrange
        val rows = rowsOf(count = MOVED_ROWS)
        val swapped = rows.reversed().mapIndexed { index, row -> row.copy(y = index * ROW_SIDE) }

        // Act
        val result = updateSlot(first = rows, second = swapped)

        // Assert
        assertEquals(expected = rows.indices.reversed().map { rowLabel(index = it) }, actual = result.topToBottom)
        rows.indices.forEach { index ->
            val label = rowLabel(index = index)
            assertSame(expected = result.before.getValue(label), actual = result.after.getValue(label))
        }
    }
}

/** What an update of a slot did: the rows it then shows, and the state each row remembered before and after it. */
private class SlotUpdate(
    val topToBottom: List<String>,
    val before: Map<String, Any>,
    val after: Map<String, Any>,
)

private fun panelWithSlot(rows: List<DocumentNode>): ScreenDocument = documentOf(
    componentNode(id = PANEL_ID, name = PANEL).copy(
        slots = mapOf(
            CONTENT to SlotContent(width = VIEWPORT_SIDE, height = rows.size * ROW_SIDE, nodes = rows),
        ),
    ),
)

private fun updateSlot(first: List<DocumentNode>, second: List<DocumentNode>): SlotUpdate {
    val states = mutableMapOf<String, Any>()
    val components = AppComponents(
        fonts = DocumentFonts { null },
        bindings = ComponentBindings {
            bind(name = ROW) { scope ->
                val label = scope.text(name = LABEL)
                states[label] = remember { Any() }
                Box(modifier = Modifier.fillMaxSize().semantics { contentDescription = label })
            }
            bind(name = PANEL) { scope -> scope.slot(name = CONTENT)() }
        },
    )
    val shown = mutableStateOf(
        value = shownFrame(revision = FIRST_REVISION, document = panelWithSlot(rows = first)),
    )
    val reports = ScreenReports()
    return withDesktopScene { scene ->
        scene.setContent {
            ScreenContent(shown = shown.value, pending = null, components = components, reports = reports)
        }
        scene.settle()
        val before = states.toMap()
        shown.value = shownFrame(
            revision = SECOND_REVISION,
            document = panelWithSlot(rows = second),
            held = shown.value.applied,
        )
        scene.settle()
        SlotUpdate(
            topToBottom = scene.rows().sortedBy { row -> row.y }.map { row -> row.label },
            before = before,
            after = states.toMap(),
        )
    }
}
