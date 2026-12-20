package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.mutableStateOf
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.FIRST_SHOWN_REVISION
import dev.tonholo.ssrcompose.consumer.internal.document.RowsProbe
import dev.tonholo.ssrcompose.consumer.internal.document.THOUSAND_ROWS
import dev.tonholo.ssrcompose.consumer.internal.document.ROW_SIDE
import dev.tonholo.ssrcompose.consumer.internal.document.rowsOf
import dev.tonholo.ssrcompose.consumer.internal.document.scrollOf
import dev.tonholo.ssrcompose.consumer.internal.document.settle
import dev.tonholo.ssrcompose.consumer.internal.document.textRowsDocument
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SMALL_ROWS = 20
private const val FAR_ROW = 900
private const val LAST_REVISION = 4L

private data class RevisionHandled(val revision: Long, val shown: Boolean)

class RevisionHandledTest {
    @Test
    fun `given a shown screen, when three revisions each change one text in a scroll, then each is handled once`() {
        // Arrange
        val handled = mutableListOf<RevisionHandled>()
        val documents = (2L..LAST_REVISION).map { revision ->
            textRowsDocument(rows = SMALL_ROWS, changed = mapOf(revision.toInt() to "changed-$revision"))
        }

        // Act
        showRevisions(first = textRowsDocument(rows = SMALL_ROWS), then = documents, handled = handled)

        // Assert
        assertEquals(expected = handledShown(revisions = 1L..LAST_REVISION), actual = handled)
    }

    @Test
    fun `given a thousand rows at the top, when a far text changes, then its revision is handled once`() {
        // Arrange
        val handled = mutableListOf<RevisionHandled>()
        val far = textRowsDocument(rows = THOUSAND_ROWS, changed = mapOf(FAR_ROW to "far"))

        // Act
        showRevisions(first = textRowsDocument(rows = THOUSAND_ROWS), then = listOf(far), handled = handled)

        // Assert
        assertEquals(expected = handledShown(revisions = 1L..2L), actual = handled)
    }

    @Test
    fun `given a thousand rows, when a revision only confirms a component, then it is handled once`() {
        // Arrange
        val handled = mutableListOf<RevisionHandled>()
        val unconfirmed = scrollOf(
            children = rowsOf(count = THOUSAND_ROWS).map { row -> row.copy(measured = false) },
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            content = THOUSAND_ROWS * ROW_SIDE,
        )
        val confirmed = scrollOf(
            children = rowsOf(count = THOUSAND_ROWS),
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            content = THOUSAND_ROWS * ROW_SIDE,
        )

        // Act
        showRevisions(first = unconfirmed, then = listOf(confirmed), handled = handled)

        // Assert
        assertEquals(expected = handledShown(revisions = 1L..2L), actual = handled)
    }
}

private fun handledShown(revisions: LongRange) =
    revisions.map { revision -> RevisionHandled(revision = revision, shown = true) }

private fun showRevisions(first: ScreenDocument, then: List<ScreenDocument>, handled: MutableList<RevisionHandled>) {
    val probe = RowsProbe()
    val reports = ScreenReports(
        onHandled = { revision, shown -> handled += RevisionHandled(revision = revision, shown = shown) },
    )
    val shown = mutableStateOf(value = shownFrame(revision = FIRST_SHOWN_REVISION, document = first))
    withDesktopScene { scene ->
        scene.setContent {
            ScreenContent(shown = shown.value, pending = null, components = probe.components, reports = reports)
        }
        scene.settle()
        then.forEachIndexed { index, document ->
            shown.value = shownFrame(revision = index + 2L, document = document, held = shown.value.applied)
            scene.settle()
        }
    }
}
