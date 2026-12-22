package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.reportAtDensityOne
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val REPORTED_WIDTH_PX = 120
private const val REPORTED_HEIGHT_PX = 60
private const val UPDATED_WIDTH_PX = 140
private const val UPDATED_HEIGHT_PX = 70
private const val QUERY_SIDE_PX = 100
private const val INTRINSIC_COLUMN_DESCRIPTION = "intrinsic-column"

class HoleIntrinsicsTest {
    @Test
    fun `given a hole inside an intrinsic width column with no report, when laid out, then intrinsicsAsked is true and width is zero`() {
        // Arrange
        val hole = ComponentHole()

        // Act
        val columnBounds = withRenderedScene(
            spec = SceneSpec(),
            content = {
                Column(
                    modifier = Modifier
                        .width(intrinsicSize = IntrinsicSize.Max)
                        .semantics { contentDescription = INTRINSIC_COLUMN_DESCRIPTION },
                ) {
                    HoleLayout(
                        catalogVersion = SESSION_CATALOG,
                        name = HOLE_NAME,
                        hole = hole,
                    )
                }
            },
            read = { scene ->
                scene.read { roots ->
                    findByDescription(roots = roots, description = INTRINSIC_COLUMN_DESCRIPTION).boundsInRoot
                }
            },
        )

        // Assert
        assertTrue(actual = hole.intrinsicsAsked)
        assertEquals(expected = 0f, actual = columnBounds.width)
    }

    @Test
    fun `given a hole with a reported size inside an intrinsic width column, when laid out, then width is zero`() {
        // Arrange
        val hole = reportedHole()

        // Act
        val columnBounds = withRenderedScene(
            spec = SceneSpec(),
            content = {
                Column(
                    modifier = Modifier
                        .width(intrinsicSize = IntrinsicSize.Max)
                        .semantics { contentDescription = INTRINSIC_COLUMN_DESCRIPTION },
                ) {
                    HoleLayout(
                        catalogVersion = SESSION_CATALOG,
                        name = HOLE_NAME,
                        hole = hole,
                    )
                }
            },
            read = { scene ->
                scene.read { roots ->
                    findByDescription(roots = roots, description = INTRINSIC_COLUMN_DESCRIPTION).boundsInRoot
                }
            },
        )

        // Assert
        assertTrue(actual = hole.intrinsicsAsked)
        assertEquals(expected = 0f, actual = columnBounds.width)
    }

    @Test
    fun `given a hole with a measurement, when minIntrinsicWidth is queried, then it answers zero and marks intrinsicsAsked`() {
        // Arrange
        val hole = reportedHole()

        // Act
        val answer = queryIntrinsic(hole = hole) { measurable -> measurable.minIntrinsicWidth(height = QUERY_SIDE_PX) }

        // Assert
        assertEquals(expected = 0, actual = answer)
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a hole with a measurement, when minIntrinsicHeight is queried, then it answers zero and marks intrinsicsAsked`() {
        // Arrange
        val hole = reportedHole()

        // Act
        val answer = queryIntrinsic(hole = hole) { measurable -> measurable.minIntrinsicHeight(width = QUERY_SIDE_PX) }

        // Assert
        assertEquals(expected = 0, actual = answer)
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a hole with a measurement, when maxIntrinsicWidth is queried, then it answers zero and marks intrinsicsAsked`() {
        // Arrange
        val hole = reportedHole()

        // Act
        val answer = queryIntrinsic(hole = hole) { measurable -> measurable.maxIntrinsicWidth(height = QUERY_SIDE_PX) }

        // Assert
        assertEquals(expected = 0, actual = answer)
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a hole with a measurement, when maxIntrinsicHeight is queried, then it answers zero and marks intrinsicsAsked`() {
        // Arrange
        val hole = reportedHole()

        // Act
        val answer = queryIntrinsic(hole = hole) { measurable -> measurable.maxIntrinsicHeight(width = QUERY_SIDE_PX) }

        // Assert
        assertEquals(expected = 0, actual = answer)
        assertTrue(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a hole in a layout that never asks for intrinsics, when laid out, then intrinsicsAsked stays false`() {
        // Arrange
        val hole = ComponentHole()

        // Act
        withRenderedScene(
            spec = SceneSpec(),
            content = {
                Column {
                    HoleLayout(
                        catalogVersion = SESSION_CATALOG,
                        name = HOLE_NAME,
                        hole = hole,
                    )
                }
            },
            read = {},
        )

        // Assert
        assertFalse(actual = hole.intrinsicsAsked)
    }

    @Test
    fun `given a hole in an intrinsic column, when intrinsic width is dropped and re-measured after a request, then intrinsicsAsked clears`() {
        // Arrange
        val hole = ComponentHole()
        var useIntrinsicWidth by mutableStateOf(value = true)

        openTestScene(
            spec = SceneSpec(),
            content = { IntrinsicColumn(hole = hole, asks = useIntrinsicWidth) },
        ).use { scene ->
            scene.render()
            val askedBefore = hole.intrinsicsAsked

            // Act
            useIntrinsicWidth = false
            Snapshot.withMutableSnapshot { hole.requestMeasure() }
            scene.render()

            // Assert
            assertTrue(actual = askedBefore)
            assertFalse(actual = hole.intrinsicsAsked)
        }
    }

    @Test
    fun `given a marked hole, when it is rendered again with the asking dropped and no request, then intrinsicsAsked stays true`() {
        // Arrange
        val hole = ComponentHole()
        var useIntrinsicWidth by mutableStateOf(value = true)

        openTestScene(
            spec = SceneSpec(),
            content = { IntrinsicColumn(hole = hole, asks = useIntrinsicWidth) },
        ).use { scene ->
            scene.render()

            // Act
            useIntrinsicWidth = false
            scene.render()

            // Assert
            assertTrue(actual = hole.intrinsicsAsked)
        }
    }

    @Test
    fun `given a parent that keeps asking intrinsics, when the hole is measured again, then intrinsicsAsked stays true`() {
        // Arrange
        val hole = reportedHole()

        openTestScene(
            spec = SceneSpec(),
            content = {
                Layout(
                    content = {
                        HoleLayout(
                            catalogVersion = SESSION_CATALOG,
                            name = HOLE_NAME,
                            hole = hole,
                        )
                    },
                ) { measurables, constraints ->
                    val measurable = measurables.single()
                    measurable.maxIntrinsicWidth(height = QUERY_SIDE_PX)
                    val placeable = measurable.measure(constraints = constraints)
                    layout(width = placeable.width, height = placeable.height) {
                        placeable.place(x = 0, y = 0)
                    }
                }
            },
        ).use { scene ->
            scene.render()

            // Act
            hole.measurement = reportAtDensityOne(
                size = IntSize(width = UPDATED_WIDTH_PX, height = UPDATED_HEIGHT_PX),
            )
            scene.render()
            val updatedBounds = scene.read { roots -> findHoleNode(roots = roots).boundsInRoot }

            // Assert
            assertTrue(actual = hole.intrinsicsAsked)
            assertEquals(expected = UPDATED_WIDTH_PX.toFloat(), actual = updatedBounds.width)
            assertEquals(expected = UPDATED_HEIGHT_PX.toFloat(), actual = updatedBounds.height)
        }
    }

    @Composable
    private fun IntrinsicColumn(hole: ComponentHole, asks: Boolean) {
        Column(modifier = if (asks) Modifier.width(intrinsicSize = IntrinsicSize.Max) else Modifier) {
            HoleLayout(
                catalogVersion = SESSION_CATALOG,
                name = HOLE_NAME,
                hole = hole,
            )
        }
    }

    private fun reportedHole(): ComponentHole = ComponentHole().apply {
        measurement = reportAtDensityOne(size = IntSize(width = REPORTED_WIDTH_PX, height = REPORTED_HEIGHT_PX))
    }

    private fun queryIntrinsic(hole: ComponentHole, query: (IntrinsicMeasurable) -> Int): Int {
        var answer = -1
        withRenderedScene(
            spec = SceneSpec(),
            content = {
                Layout(
                    content = {
                        HoleLayout(
                            catalogVersion = SESSION_CATALOG,
                            name = HOLE_NAME,
                            hole = hole,
                        )
                    },
                ) { measurables, constraints ->
                    answer = query(measurables.single())
                    val placeable = measurables.single().measure(constraints = constraints)
                    layout(width = placeable.width, height = placeable.height) {
                        placeable.place(x = 0, y = 0)
                    }
                }
            },
            read = {},
        )
        return answer
    }
}
