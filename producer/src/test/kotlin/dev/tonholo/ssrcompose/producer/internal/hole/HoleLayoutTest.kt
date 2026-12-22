package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.RemoteAction1
import dev.tonholo.ssrcompose.producer.testing.DEFAULT_SCENE_HEIGHT_PX
import dev.tonholo.ssrcompose.producer.testing.DEFAULT_SCENE_WIDTH_PX
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.reportAtDensityOne
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val MIN_WIDTH_DP = 80
private const val MIN_HEIGHT_DP = 40
private const val MAX_WIDTH_DP = 200
private const val MAX_HEIGHT_DP = 100
private const val REPORTED_WIDTH_PX = 120
private const val REPORTED_HEIGHT_PX = 60
private const val REPORTED_OVERSIZED_WIDTH_PX = 250
private const val REPORTED_UNDERSIZED_HEIGHT_PX = 20
private const val SLOT_NAME = "content"
private const val HEADER_SLOT_NAME = "header"
private const val SLOT_CHILD_DESCRIPTION = "slot-child"
private const val SECOND_CHILD_DESCRIPTION = "second-child"
private const val SLOT_MIN_WIDTH_PX = 50
private const val SLOT_MAX_WIDTH_PX = 150
private const val SLOT_MIN_HEIGHT_PX = 30
private const val SLOT_MAX_HEIGHT_PX = 90
private const val SLOT_CHILD_HEIGHT_DP = 45
private const val SMALL_CHILD_WIDTH_DP = 20
private const val SMALL_CHILD_HEIGHT_DP = 10
private const val LARGER_CHILD_WIDTH_DP = 70
private const val LARGER_CHILD_HEIGHT_DP = 55
private const val FALLBACK_CHILD_SIZE_DP = 10
private const val FALLBACK_TEST_DENSITY = 2f
private const val HOLE_OFFSET_X_DP = 12
private const val HOLE_OFFSET_Y_DP = 18
private const val UPDATED_WIDTH_PX = 120
private const val UPDATED_HEIGHT_PX = 60
private const val INITIAL_VALUE = 1L
private const val UPDATED_VALUE = 2L
private const val VALUE_KEY = "count"
private const val OMITTED_KEY = "omitted"
private const val ACTION_KEY = "onTap"
private const val OMITTED_ACTION_KEY = "omittedAction"

class HoleLayoutTest {
    @Test
    fun `given a hole with no report, when laid out with minimum constraints, then its size is the minimum`() {
        // Arrange
        val hole = ComponentHole()

        // Act
        val bounds = withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    modifier = Modifier.sizeIn(
                        minWidth = MIN_WIDTH_DP.dp,
                        minHeight = MIN_HEIGHT_DP.dp,
                        maxWidth = MAX_WIDTH_DP.dp,
                        maxHeight = MAX_HEIGHT_DP.dp,
                    ),
                    hole = hole,
                )
            },
            read = { scene ->
                scene.read { roots -> findHoleNode(roots = roots).boundsInRoot }
            },
        )

        // Assert
        assertEquals(expected = MIN_WIDTH_DP.toFloat(), actual = bounds.width)
        assertEquals(expected = MIN_HEIGHT_DP.toFloat(), actual = bounds.height)
    }

    @Test
    fun `given a hole with a reported size, when laid out, then its size is the report coerced into its constraints`() {
        // Arrange
        val hole = ComponentHole().apply {
            measurement = reportAtDensityOne(
                size = IntSize(width = REPORTED_OVERSIZED_WIDTH_PX, height = REPORTED_UNDERSIZED_HEIGHT_PX),
            )
        }

        // Act
        val bounds = withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    modifier = Modifier.sizeIn(
                        minWidth = MIN_WIDTH_DP.dp,
                        minHeight = MIN_HEIGHT_DP.dp,
                        maxWidth = MAX_WIDTH_DP.dp,
                        maxHeight = MAX_HEIGHT_DP.dp,
                    ),
                    hole = hole,
                )
            },
            read = { scene ->
                scene.read { roots -> findHoleNode(roots = roots).boundsInRoot }
            },
        )

        // Assert
        assertEquals(expected = MAX_WIDTH_DP.toFloat(), actual = bounds.width)
        assertEquals(expected = MIN_HEIGHT_DP.toFloat(), actual = bounds.height)
    }

    @Test
    fun `given a hole with no report, when laid out with a slot, then the slot content is composed`() {
        // Arrange
        var composed = false

        // Act
        withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    slots = mapOf(SLOT_NAME to { composed = true }),
                )
            },
            read = {},
        )

        // Assert
        assertTrue(actual = composed)
    }

    @Test
    fun `given a hole with a reported slot space, when laid out, then the slot is laid out in that space`() {
        // Arrange
        val slotSpace = Constraints(
            minWidth = SLOT_MIN_WIDTH_PX,
            maxWidth = SLOT_MAX_WIDTH_PX,
            minHeight = SLOT_MIN_HEIGHT_PX,
            maxHeight = SLOT_MAX_HEIGHT_PX,
        )
        val hole = ComponentHole().apply {
            measurement = reportAtDensityOne(
                size = IntSize(width = REPORTED_WIDTH_PX, height = REPORTED_HEIGHT_PX),
                slots = mapOf(SLOT_NAME to slotSpace),
            )
        }

        // Act
        [val slotBounds, val childBounds] = withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    hole = hole,
                    slots = mapOf(
                        SLOT_NAME to {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(height = SLOT_CHILD_HEIGHT_DP.dp)
                                    .semantics { contentDescription = SLOT_CHILD_DESCRIPTION },
                            )
                        },
                    ),
                )
            },
            read = { scene ->
                scene.read { roots ->
                    val slotNode = findNode(roots = roots) { it.config.getOrNull(key = SlotKey) == SLOT_NAME }
                    val childNode = findByDescription(roots = roots, description = SLOT_CHILD_DESCRIPTION)
                    slotNode.boundsInRoot to childNode.boundsInRoot
                }
            },
        )

        // Assert
        assertEquals(expected = SLOT_MAX_WIDTH_PX.toFloat(), actual = slotBounds.width)
        assertEquals(expected = SLOT_CHILD_HEIGHT_DP.toFloat(), actual = slotBounds.height)
        assertEquals(expected = SLOT_MAX_WIDTH_PX.toFloat(), actual = childBounds.width)
        assertEquals(expected = SLOT_CHILD_HEIGHT_DP.toFloat(), actual = childBounds.height)
    }

    @Test
    fun `given a slot child smaller than the slot space minimums, when laid out, then slot and child take the minimums`() {
        // Arrange
        val slotSpace = Constraints(
            minWidth = SLOT_MIN_WIDTH_PX,
            maxWidth = SLOT_MAX_WIDTH_PX,
            minHeight = SLOT_MIN_HEIGHT_PX,
            maxHeight = SLOT_MAX_HEIGHT_PX,
        )
        val hole = ComponentHole().apply {
            measurement = reportAtDensityOne(
                size = IntSize(width = REPORTED_WIDTH_PX, height = REPORTED_HEIGHT_PX),
                slots = mapOf(SLOT_NAME to slotSpace),
            )
        }

        // Act
        [val slotBounds, val childBounds] = withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    hole = hole,
                    slots = mapOf(
                        SLOT_NAME to {
                            Box(
                                modifier = Modifier
                                    .size(width = SMALL_CHILD_WIDTH_DP.dp, height = SMALL_CHILD_HEIGHT_DP.dp)
                                    .semantics { contentDescription = SLOT_CHILD_DESCRIPTION },
                            )
                        },
                    ),
                )
            },
            read = { scene ->
                scene.read { roots ->
                    val slotNode = findNode(roots = roots) { it.config.getOrNull(key = SlotKey) == SLOT_NAME }
                    val childNode = findByDescription(roots = roots, description = SLOT_CHILD_DESCRIPTION)
                    slotNode.boundsInRoot to childNode.boundsInRoot
                }
            },
        )

        // Assert
        assertEquals(expected = SLOT_MIN_WIDTH_PX.toFloat(), actual = slotBounds.width)
        assertEquals(expected = SLOT_MIN_HEIGHT_PX.toFloat(), actual = slotBounds.height)
        assertEquals(expected = SLOT_MIN_WIDTH_PX.toFloat(), actual = childBounds.width)
        assertEquals(expected = SLOT_MIN_HEIGHT_PX.toFloat(), actual = childBounds.height)
    }

    @Test
    fun `given a slot with multiple children, when laid out, then slot takes largest extent coerced and places at origin`() {
        // Arrange
        val slotSpace = Constraints(
            minWidth = 0,
            maxWidth = SLOT_MAX_WIDTH_PX,
            minHeight = 0,
            maxHeight = SLOT_MAX_HEIGHT_PX,
        )
        val hole = ComponentHole().apply {
            measurement = reportAtDensityOne(
                size = IntSize(width = REPORTED_WIDTH_PX, height = REPORTED_HEIGHT_PX),
                slots = mapOf(SLOT_NAME to slotSpace),
            )
        }

        // Act
        val placement = withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    modifier = Modifier.offset(x = HOLE_OFFSET_X_DP.dp, y = HOLE_OFFSET_Y_DP.dp),
                    hole = hole,
                    slots = mapOf(
                        SLOT_NAME to {
                            Box(
                                modifier = Modifier
                                    .size(width = SMALL_CHILD_WIDTH_DP.dp, height = SMALL_CHILD_HEIGHT_DP.dp)
                                    .semantics { contentDescription = SLOT_CHILD_DESCRIPTION },
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = LARGER_CHILD_WIDTH_DP.dp, height = LARGER_CHILD_HEIGHT_DP.dp)
                                    .semantics { contentDescription = SECOND_CHILD_DESCRIPTION },
                            )
                        },
                    ),
                )
            },
            read = { scene ->
                scene.read { roots ->
                    val holeNode = findHoleNode(roots = roots)
                    val slotNode = findNode(roots = roots) { it.config.getOrNull(key = SlotKey) == SLOT_NAME }
                    val firstNode = findByDescription(roots = roots, description = SLOT_CHILD_DESCRIPTION)
                    val secondNode = findByDescription(roots = roots, description = SECOND_CHILD_DESCRIPTION)
                    SlotPlacementSnapshot(
                        holeTopLeft = holeNode.boundsInRoot.topLeft,
                        slotBounds = slotNode.boundsInRoot,
                        firstChildTopLeft = firstNode.boundsInRoot.topLeft,
                        secondChildTopLeft = secondNode.boundsInRoot.topLeft,
                    )
                }
            },
        )

        // Assert
        val expectedOrigin = Offset(x = HOLE_OFFSET_X_DP.toFloat(), y = HOLE_OFFSET_Y_DP.toFloat())
        assertEquals(expected = expectedOrigin, actual = placement.holeTopLeft)
        assertEquals(expected = expectedOrigin, actual = placement.slotBounds.topLeft)
        assertEquals(expected = expectedOrigin, actual = placement.firstChildTopLeft)
        assertEquals(expected = expectedOrigin, actual = placement.secondChildTopLeft)
        assertEquals(expected = LARGER_CHILD_WIDTH_DP.toFloat(), actual = placement.slotBounds.width)
        assertEquals(expected = LARGER_CHILD_HEIGHT_DP.toFloat(), actual = placement.slotBounds.height)
    }

    @Test
    fun `given a slot with empty content, when laid out in a slot space, then the slot takes the space minimum`() {
        // Arrange
        val slotSpace = Constraints(
            minWidth = SLOT_MIN_WIDTH_PX,
            maxWidth = SLOT_MAX_WIDTH_PX,
            minHeight = SLOT_MIN_HEIGHT_PX,
            maxHeight = SLOT_MAX_HEIGHT_PX,
        )
        val hole = ComponentHole().apply {
            measurement = reportAtDensityOne(
                size = IntSize(width = REPORTED_WIDTH_PX, height = REPORTED_HEIGHT_PX),
                slots = mapOf(SLOT_NAME to slotSpace),
            )
        }

        // Act
        val slotBounds = withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    hole = hole,
                    slots = mapOf(SLOT_NAME to {}),
                )
            },
            read = { scene ->
                scene.read { roots ->
                    findNode(roots = roots) { it.config.getOrNull(key = SlotKey) == SLOT_NAME }.boundsInRoot
                }
            },
        )

        // Assert
        assertEquals(expected = SLOT_MIN_WIDTH_PX.toFloat(), actual = slotBounds.width)
        assertEquals(expected = SLOT_MIN_HEIGHT_PX.toFloat(), actual = slotBounds.height)
    }

    @Test
    fun `given a bounded hole with no report, when laid out with a small slot child, then slot keeps zero minimum`() {
        // Arrange
        val hole = ComponentHole()
        val expectedPx = FALLBACK_CHILD_SIZE_DP * FALLBACK_TEST_DENSITY

        // Act
        val slotBounds = withRenderedScene(
            spec = SceneSpec(density = Density(density = FALLBACK_TEST_DENSITY, fontScale = 1f)),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    modifier = Modifier.sizeIn(
                        minWidth = MIN_WIDTH_DP.dp,
                        minHeight = MIN_HEIGHT_DP.dp,
                        maxWidth = MAX_WIDTH_DP.dp,
                        maxHeight = MAX_HEIGHT_DP.dp,
                    ),
                    slots = mapOf(
                        SLOT_NAME to {
                            Box(modifier = Modifier.size(size = FALLBACK_CHILD_SIZE_DP.dp))
                        },
                    ),
                    hole = hole,
                )
            },
            read = { scene ->
                scene.read { roots ->
                    findNode(roots = roots) { it.config.getOrNull(key = SlotKey) == SLOT_NAME }.boundsInRoot
                }
            },
        )

        // Assert
        assertEquals(expected = expectedPx, actual = slotBounds.width)
        assertEquals(expected = expectedPx, actual = slotBounds.height)
    }

    @Test
    fun `given a bounded hole with no report, when laid out with a fillMaxSize slot, then the slot uses hole maximum`() {
        // Arrange
        val hole = ComponentHole()

        // Act
        val slotBounds = withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    modifier = Modifier.sizeIn(
                        minWidth = MIN_WIDTH_DP.dp,
                        minHeight = MIN_HEIGHT_DP.dp,
                        maxWidth = MAX_WIDTH_DP.dp,
                        maxHeight = MAX_HEIGHT_DP.dp,
                    ),
                    slots = mapOf(
                        SLOT_NAME to {
                            Box(modifier = Modifier.fillMaxSize())
                        },
                    ),
                    hole = hole,
                )
            },
            read = { scene ->
                scene.read { roots ->
                    findNode(roots = roots) { it.config.getOrNull(key = SlotKey) == SLOT_NAME }.boundsInRoot
                }
            },
        )

        // Assert
        assertEquals(expected = MAX_WIDTH_DP.toFloat(), actual = slotBounds.width)
        assertEquals(expected = MAX_HEIGHT_DP.toFloat(), actual = slotBounds.height)
    }

    @Test
    fun `given an unbounded verticalScroll hole with no report, when laid out with a fillMaxSize slot, then slot uses scene height`() {
        // Arrange
        val hole = ComponentHole()

        // Act
        val slotSize = withRenderedScene(
            spec = SceneSpec(),
            content = {
                Column(modifier = Modifier.verticalScroll(state = rememberScrollState())) {
                    HoleLayout(
                        catalogVersion = SESSION_CATALOG,
                        name = HOLE_NAME,
                        slots = mapOf(
                            SLOT_NAME to {
                                Box(modifier = Modifier.fillMaxSize())
                            },
                        ),
                        hole = hole,
                    )
                }
            },
            read = { scene ->
                scene.read { roots ->
                    findNode(roots = roots) { it.config.getOrNull(key = SlotKey) == SLOT_NAME }.size
                }
            },
        )

        // Assert
        assertEquals(expected = DEFAULT_SCENE_WIDTH_PX, actual = slotSize.width)
        assertEquals(expected = DEFAULT_SCENE_HEIGHT_PX, actual = slotSize.height)
    }

    @Test
    fun `given a hole laid out with constraints, when rendered, then hole constraints records the incoming constraints`() {
        // Arrange
        val hole = ComponentHole()
        val expectedConstraints = Constraints(
            minWidth = MIN_WIDTH_DP,
            maxWidth = MAX_WIDTH_DP,
            minHeight = MIN_HEIGHT_DP,
            maxHeight = MAX_HEIGHT_DP,
        )

        // Act
        withRenderedScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    modifier = Modifier.sizeIn(
                        minWidth = MIN_WIDTH_DP.dp,
                        minHeight = MIN_HEIGHT_DP.dp,
                        maxWidth = MAX_WIDTH_DP.dp,
                        maxHeight = MAX_HEIGHT_DP.dp,
                    ),
                    hole = hole,
                )
            },
            read = {},
        )

        // Assert
        assertEquals(expected = expectedConstraints, actual = hole.constraints)
    }

    @Test
    fun `given a hole with two slots, when the first slot is removed, then the second slot keeps its remembered state`() {
        // Arrange
        var showHeader by mutableStateOf(value = true)
        var initialStateToken = 0
        var afterRemovalStateToken = 0
        var nextToken = 1

        openTestScene(
            spec = SceneSpec(),
            content = {
                val slots = buildMap<String, (@Composable () -> Unit)?> {
                    if (showHeader) {
                        put(key = HEADER_SLOT_NAME, value = {})
                    }
                    put(
                        key = SLOT_NAME,
                        value = {
                            val token = remember { nextToken++ }
                            if (showHeader) {
                                initialStateToken = token
                            } else {
                                afterRemovalStateToken = token
                            }
                        },
                    )
                }
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    slots = slots,
                )
            },
        ).use { scene ->
            scene.render()

            // Act
            showHeader = false
            scene.render()

            // Assert
            assertEquals(expected = initialStateToken, actual = afterRemovalStateToken)
        }
    }

    @Test
    fun `given a hole with values and actions including nulls, when composed and updated, then HoleInfo reflects non-null entries`() {
        // Arrange
        var count by mutableLongStateOf(value = INITIAL_VALUE)
        val initialAction = RemoteAction1<String> {}
        val updatedAction = RemoteAction1<String> {}
        var action by mutableStateOf(value = initialAction)
        val hole = ComponentHole()

        openTestScene(
            spec = SceneSpec(),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    values = mapOf(
                        VALUE_KEY to DataValue.WholeNumber(value = count),
                        OMITTED_KEY to null,
                    ),
                    actions = mapOf(
                        ACTION_KEY to action,
                        OMITTED_ACTION_KEY to null,
                    ),
                    hole = hole,
                )
            },
        ).use { scene ->
            scene.render()
            val initialInfo = scene.read { roots ->
                findHoleNode(roots = roots).config.getOrNull(key = ComponentHoleKey)
            }

            // Act
            count = UPDATED_VALUE
            scene.render()
            val valueUpdatedInfo = scene.read { roots ->
                findHoleNode(roots = roots).config.getOrNull(key = ComponentHoleKey)
            }
            action = updatedAction
            scene.render()
            val actionUpdatedInfo = scene.read { roots ->
                findHoleNode(roots = roots).config.getOrNull(key = ComponentHoleKey)
            }

            // Assert
            val resolvedInitial = assertNotNull(actual = initialInfo)
            assertEquals(expected = HOLE_NAME, actual = resolvedInitial.name)
            assertEquals(expected = SESSION_CATALOG, actual = resolvedInitial.catalogVersion)
            assertEquals(expected = mapOf(VALUE_KEY to DataValue.WholeNumber(value = INITIAL_VALUE)), actual = resolvedInitial.values)
            assertEquals(expected = mapOf(ACTION_KEY to initialAction), actual = resolvedInitial.actions)
            assertEquals(expected = hole, actual = resolvedInitial.hole)
            assertEquals(
                expected = mapOf(VALUE_KEY to DataValue.WholeNumber(value = UPDATED_VALUE)),
                actual = assertNotNull(actual = valueUpdatedInfo).values,
            )
            assertEquals(
                expected = mapOf(ACTION_KEY to updatedAction),
                actual = assertNotNull(actual = actionUpdatedInfo).actions,
            )
        }
    }

    @Test
    fun `given a rendered hole, when a measurement is written in a snapshot, then the scene wakes and lays out again`() {
        // Arrange
        val hole = ComponentHole()
        var woken = false
        var trackWake = false

        openTestScene(
            spec = SceneSpec(onInvalidated = { if (trackWake) woken = true }),
            content = {
                HoleLayout(
                    catalogVersion = SESSION_CATALOG,
                    name = HOLE_NAME,
                    modifier = Modifier.sizeIn(
                        minWidth = MIN_WIDTH_DP.dp,
                        minHeight = MIN_HEIGHT_DP.dp,
                        maxWidth = MAX_WIDTH_DP.dp,
                        maxHeight = MAX_HEIGHT_DP.dp,
                    ),
                    hole = hole,
                )
            },
        ).use { scene ->
            scene.render()
            val beforeBounds = scene.read { roots -> findHoleNode(roots = roots).boundsInRoot }
            trackWake = true

            // Act
            Snapshot.withMutableSnapshot {
                hole.measurement = reportAtDensityOne(size = IntSize(width = UPDATED_WIDTH_PX, height = UPDATED_HEIGHT_PX))
            }
            val wokeOnWrite = woken
            val pendingAfterWrite = scene.hasInvalidations()
            scene.render()
            val afterBounds = scene.read { roots -> findHoleNode(roots = roots).boundsInRoot }

            // Assert
            assertEquals(expected = MIN_WIDTH_DP.toFloat(), actual = beforeBounds.width)
            assertEquals(expected = MIN_HEIGHT_DP.toFloat(), actual = beforeBounds.height)
            assertTrue(actual = wokeOnWrite)
            assertTrue(actual = pendingAfterWrite)
            assertEquals(expected = UPDATED_WIDTH_PX.toFloat(), actual = afterBounds.width)
            assertEquals(expected = UPDATED_HEIGHT_PX.toFloat(), actual = afterBounds.height)
        }
    }

    private data class SlotPlacementSnapshot(
        val holeTopLeft: Offset,
        val slotBounds: Rect,
        val firstChildTopLeft: Offset,
        val secondChildTopLeft: Offset,
    )
}
