package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import dev.tonholo.ssrcompose.producer.testing.withoutIds
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

private const val EXAMPLE_DENSITY = 5f
private const val SCENE_WIDTH_DP = 412f
private const val SCENE_HEIGHT_DP = 800f
private const val SECTION_NAME = "Section"
private const val PAY_BUTTON_NAME = "PayButton"
private const val CONTENT_SLOT = "content"
private const val TITLE_KEY = "title"
private const val TITLE_VALUE = "Today"
private const val SECTION_X_DP = 16f
private const val SECTION_Y_DP = 16f
private const val SECTION_WIDTH_DP = 379.4f
private const val SECTION_HEIGHT_DP = 160f
private const val SLOT_MAX_WIDTH_DP = 347.4f
private const val PAY_BUTTON_WIDTH_DP = 120f
private const val PAY_BUTTON_HEIGHT_DP = 40f
private const val TEXT_SIZE_SP = 14
private const val SLOT_TEXT = "Rendered by the server, inside the app's Section"
private const val NORMAL_WEIGHT = 400
private const val ROOT_LEVEL = 1
private const val SLOT_LEVEL = 2
private const val MEASURING_CONTEXT = 3L
private const val INITIAL_SLOT_CHILD_HEIGHT_DP = 20f
private const val GROWN_SLOT_CHILD_HEIGHT_DP = 40f
private const val SLOT_CHILD_WIDTH_DP = 100f
private const val MOVED_OFFSET_DP = 24f
private const val INITIAL_TEXT = "A"
private const val UPDATED_TEXT = "B"
private const val HOLE_MIN_WIDTH_DP = 80f
private const val HOLE_MIN_HEIGHT_DP = 40f
private const val SLOT_MIN_WIDTH_DP = 24f
private const val SLOT_MIN_HEIGHT_DP = 12f
private val BLACK = DocumentColor(argb = 0xFF000000u)
private val TEST_CATALOG = CatalogVersion(value = "1.0.0")

class ScreenReaderHoleTest {
    @Test
    fun `given Example 3's HoleLayout with a report, when read, then it produces Component nodes with constraints, measured, and slot space`() {
        // Arrange
        val sectionHole = spacedSectionHole()
        val payButtonHole = ComponentHole().apply {
            measurement = HoleMeasurement(
                size = IntSize(
                    width = (PAY_BUTTON_WIDTH_DP * EXAMPLE_DENSITY).roundToInt(),
                    height = (PAY_BUTTON_HEIGHT_DP * EXAMPLE_DENSITY).roundToInt(),
                ),
            )
        }
        val spec = exampleSceneSpec()

        // Act
        val read = withRenderedScene(
            spec = spec,
            content = { example3Content(sectionHole = sectionHole, payButtonHole = payButtonHole) },
            read = { scene ->
                scene.read { roots ->
                    readScreen(
                        roots = roots,
                        density = scene.density,
                        fontScaleCurve = scene.fontScaleCurve,
                        measuringContext = MEASURING_CONTEXT,
                        isMeasured = { _, _ -> true },
                    )
                }
            },
        )

        // Assert
        val documentRead = assertIs<ScreenRead.Document>(value = read)
        val rootBox = documentRead.document.root.withoutIds() as DocumentNode.Box
        val sectionNode = assertIs<DocumentNode.Component>(value = rootBox.children.single())
        assertExample3Section(sectionNode = sectionNode)
        val componentsByHole = documentRead.components.associateBy { it.hole }
        assertEquals(expected = ROOT_LEVEL, actual = componentsByHole.getValue(key = sectionHole).level)
        assertEquals(expected = false, actual = componentsByHole.getValue(key = sectionHole).inUnspacedSlot)
        assertEquals(expected = SLOT_LEVEL, actual = componentsByHole.getValue(key = payButtonHole).level)
        assertEquals(expected = false, actual = componentsByHole.getValue(key = payButtonHole).inUnspacedSlot)
    }

    @Composable
    private fun example3Content(sectionHole: ComponentHole, payButtonHole: ComponentHole) {
        Box(
            modifier = Modifier
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .padding(start = SECTION_X_DP.dp, top = SECTION_Y_DP.dp),
        ) {
            HoleLayout(
                catalogVersion = TEST_CATALOG,
                name = SECTION_NAME,
                modifier = Modifier.sizeIn(maxWidth = SECTION_WIDTH_DP.dp),
                values = mapOf(TITLE_KEY to DataValue.Text(value = TITLE_VALUE)),
                slots = mapOf(
                    CONTENT_SLOT to {
                        Column {
                            ScaledBasicText(text = SLOT_TEXT, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
                            HoleLayout(
                                catalogVersion = TEST_CATALOG,
                                name = PAY_BUTTON_NAME,
                                hole = payButtonHole,
                            )
                        }
                    },
                ),
                hole = sectionHole,
            )
        }
    }

    private fun assertExample3Section(sectionNode: DocumentNode.Component) {
        val slotContent = sectionNode.slots.getValue(key = CONTENT_SLOT)
        val textNode = assertIs<DocumentNode.Text>(value = slotContent.nodes[0])
        val payButtonNode = assertIs<DocumentNode.Component>(value = slotContent.nodes[1])

        assertEquals(expected = SECTION_NAME, actual = sectionNode.name)
        assertEquals(expected = SECTION_X_DP, actual = sectionNode.x)
        assertEquals(expected = SECTION_Y_DP, actual = sectionNode.y)
        assertEquals(expected = SECTION_WIDTH_DP, actual = sectionNode.width)
        assertEquals(expected = SECTION_HEIGHT_DP, actual = sectionNode.height)
        assertEquals(expected = 0f, actual = sectionNode.minWidth)
        assertEquals(expected = SECTION_WIDTH_DP, actual = sectionNode.maxWidth)
        assertEquals(expected = 0f, actual = sectionNode.minHeight)
        assertEquals(expected = null, actual = sectionNode.maxHeight)
        assertEquals(expected = true, actual = sectionNode.measured)
        assertEquals(expected = mapOf(TITLE_KEY to DataValue.Text(value = TITLE_VALUE)), actual = sectionNode.values)
        assertEquals(expected = maxOf(textNode.width, payButtonNode.width), actual = slotContent.width)
        assertEquals(expected = textNode.height + payButtonNode.height, actual = slotContent.height)
        assertEquals(expected = SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null), actual = slotContent.space)
        assertEquals(
            expected = TextStyleSpec(size = TEXT_SIZE_SP.toFloat(), weight = NORMAL_WEIGHT, color = BLACK),
            actual = textNode.style,
        )
        assertEquals(expected = PAY_BUTTON_NAME, actual = payButtonNode.name)
        assertEquals(expected = 0f, actual = payButtonNode.x)
        assertEquals(expected = textNode.height, actual = payButtonNode.y)
        assertEquals(expected = PAY_BUTTON_WIDTH_DP, actual = payButtonNode.width)
        assertEquals(expected = PAY_BUTTON_HEIGHT_DP, actual = payButtonNode.height)
        assertEquals(expected = SLOT_MAX_WIDTH_DP, actual = payButtonNode.maxWidth)
        assertEquals(expected = null, actual = payButtonNode.maxHeight)
        assertEquals(expected = true, actual = payButtonNode.measured)
    }

    @Test
    fun `given a slot with no reported space, when read, then the slot is sent empty with space null and nested holes are marked inUnspacedSlot`() {
        // Arrange
        val sectionHole = ComponentHole()
        val payButtonHole = ComponentHole()
        val spec = SceneSpec(
            widthPx = (SCENE_WIDTH_DP * EXAMPLE_DENSITY).roundToInt(),
            heightPx = (SCENE_HEIGHT_DP * EXAMPLE_DENSITY).roundToInt(),
            density = Density(density = EXAMPLE_DENSITY),
        )
        val content: @Composable () -> Unit = {
            HoleLayout(
                catalogVersion = TEST_CATALOG,
                name = SECTION_NAME,
                slots = mapOf(
                    CONTENT_SLOT to {
                        Column {
                            ScaledBasicText(text = SLOT_TEXT, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
                            HoleLayout(
                                catalogVersion = TEST_CATALOG,
                                name = PAY_BUTTON_NAME,
                                hole = payButtonHole,
                            )
                        }
                    },
                ),
                hole = sectionHole,
            )
        }

        // Act
        val read = withRenderedScene(spec = spec, content = content) { scene ->
            scene.read { roots ->
                readScreen(
                    roots = roots,
                    density = scene.density,
                    fontScaleCurve = scene.fontScaleCurve,
                )
            }
        }

        // Assert
        val documentRead = assertIs<ScreenRead.Document>(value = read)
        val rootBox = documentRead.document.root.withoutIds() as DocumentNode.Box
        val sectionNode = assertIs<DocumentNode.Component>(value = rootBox.children.single())
        assertEquals(
            expected = SlotContent(width = 0f, height = 0f, space = null, nodes = emptyList()),
            actual = sectionNode.slots.getValue(key = CONTENT_SLOT),
        )
        assertEquals(expected = false, actual = sectionNode.measured)
        val componentsByHole = documentRead.components.associateBy { it.hole }
        assertEquals(expected = ROOT_LEVEL, actual = componentsByHole.getValue(key = sectionHole).level)
        assertEquals(expected = false, actual = componentsByHole.getValue(key = sectionHole).inUnspacedSlot)
        assertEquals(expected = SLOT_LEVEL, actual = componentsByHole.getValue(key = payButtonHole).level)
        assertEquals(expected = true, actual = componentsByHole.getValue(key = payButtonHole).inUnspacedSlot)
    }

    @Test
    fun `given a HoleLayout with a reported slot space, when the slot's content grows, then the component's input changes`() {
        // Arrange
        var childHeightDp by mutableStateOf(value = INITIAL_SLOT_CHILD_HEIGHT_DP)
        val sectionHole = spacedSectionHole()
        val spec = exampleSceneSpec()

        // Act
        val (before, after) = withRenderedScene(
            spec = spec,
            content = {
                HoleLayout(
                    catalogVersion = TEST_CATALOG,
                    name = SECTION_NAME,
                    slots = mapOf(
                        CONTENT_SLOT to {
                            Box(modifier = Modifier.size(width = SLOT_CHILD_WIDTH_DP.dp, height = childHeightDp.dp))
                        },
                    ),
                    hole = sectionHole,
                )
            },
            read = { scene ->
                val firstRead = scene.readComponentInput(hole = sectionHole)
                childHeightDp = GROWN_SLOT_CHILD_HEIGHT_DP
                scene.render()
                val secondRead = scene.readComponentInput(hole = sectionHole)
                firstRead to secondRead
            },
        )

        // Assert
        assertNotEquals(illegal = before, actual = after)
    }

    @Test
    fun `given a HoleLayout, when the hole only moves, then the component's input does not change`() {
        // Arrange
        var offsetDp by mutableStateOf(value = 0f)
        val sectionHole = spacedSectionHole()
        val spec = exampleSceneSpec()

        // Act
        val (before, after) = withRenderedScene(
            spec = spec,
            content = {
                HoleLayout(
                    catalogVersion = TEST_CATALOG,
                    name = SECTION_NAME,
                    modifier = Modifier
                        .offset(x = offsetDp.dp, y = offsetDp.dp)
                        .sizeIn(maxWidth = SECTION_WIDTH_DP.dp),
                    hole = sectionHole,
                )
            },
            read = { scene ->
                val firstRead = scene.readComponentInput(hole = sectionHole)
                offsetDp = MOVED_OFFSET_DP
                scene.render()
                val secondRead = scene.readComponentInput(hole = sectionHole)
                firstRead to secondRead
            },
        )

        // Assert
        assertEquals(expected = before, actual = after)
    }

    @Test
    fun `given a HoleLayout with a reported slot space, when a text in the slot changes and the slot's size does not, then the component's input does not change`() {
        // Arrange
        var slotText by mutableStateOf(value = INITIAL_TEXT)
        val sectionHole = spacedSectionHole()
        val spec = exampleSceneSpec()

        // Act
        val (before, after) = withRenderedScene(
            spec = spec,
            content = {
                HoleLayout(
                    catalogVersion = TEST_CATALOG,
                    name = SECTION_NAME,
                    slots = mapOf(
                        CONTENT_SLOT to {
                            Box(
                                modifier = Modifier.size(
                                    width = SLOT_CHILD_WIDTH_DP.dp,
                                    height = GROWN_SLOT_CHILD_HEIGHT_DP.dp,
                                ),
                            ) {
                                ScaledBasicText(text = slotText, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
                            }
                        },
                    ),
                    hole = sectionHole,
                )
            },
            read = { scene ->
                val firstRead = scene.readComponentInput(hole = sectionHole)
                slotText = UPDATED_TEXT
                scene.render()
                val secondRead = scene.readComponentInput(hole = sectionHole)
                firstRead to secondRead
            },
        )

        // Assert
        assertEquals(expected = before, actual = after)
    }

    @Test
    fun `given a hole with non-zero minimums and a slot space with non-zero minimums, when read, then Component, input, and SlotSpace keep those minimums`() {
        // Arrange
        val sectionHole = spacedSectionHole(slotMinWidthDp = SLOT_MIN_WIDTH_DP, slotMinHeightDp = SLOT_MIN_HEIGHT_DP)
        val spec = exampleSceneSpec()

        // Act
        val read = withRenderedScene(
            spec = spec,
            content = {
                HoleLayout(
                    catalogVersion = TEST_CATALOG,
                    name = SECTION_NAME,
                    modifier = Modifier.sizeIn(
                        minWidth = HOLE_MIN_WIDTH_DP.dp,
                        minHeight = HOLE_MIN_HEIGHT_DP.dp,
                        maxWidth = SECTION_WIDTH_DP.dp,
                    ),
                    slots = mapOf(
                        CONTENT_SLOT to {
                            Box(Modifier.size(width = SLOT_CHILD_WIDTH_DP.dp, height = GROWN_SLOT_CHILD_HEIGHT_DP.dp))
                        },
                    ),
                    hole = sectionHole,
                )
            },
            read = { scene ->
                scene.read { roots ->
                    readScreen(roots = roots, density = scene.density, fontScaleCurve = scene.fontScaleCurve)
                }
            },
        )

        // Assert
        val documentRead = assertIs<ScreenRead.Document>(value = read)
        val rootBox = documentRead.document.root.withoutIds() as DocumentNode.Box
        val sectionNode = assertIs<DocumentNode.Component>(value = rootBox.children.single())
        val componentInput = documentRead.components.single { it.hole == sectionHole }.input
        assertEquals(expected = HOLE_MIN_WIDTH_DP, actual = sectionNode.minWidth)
        assertEquals(expected = HOLE_MIN_HEIGHT_DP, actual = sectionNode.minHeight)
        assertEquals(expected = HOLE_MIN_WIDTH_DP, actual = componentInput.minWidth)
        assertEquals(expected = HOLE_MIN_HEIGHT_DP, actual = componentInput.minHeight)
        assertEquals(
            expected = SlotSpace(
                minWidth = SLOT_MIN_WIDTH_DP,
                maxWidth = SLOT_MAX_WIDTH_DP,
                minHeight = SLOT_MIN_HEIGHT_DP,
                maxHeight = null,
            ),
            actual = sectionNode.slots.getValue(key = CONTENT_SLOT).space,
        )
    }

    @Test
    fun `given readScreen with a non-zero measuringContext, when read, then ReadComponent input records it`() {
        // Arrange
        val sectionHole = spacedSectionHole()
        val spec = exampleSceneSpec()

        // Act
        val read = withRenderedScene(
            spec = spec,
            content = {
                HoleLayout(catalogVersion = TEST_CATALOG, name = SECTION_NAME, hole = sectionHole)
            },
            read = { scene ->
                scene.read { roots ->
                    readScreen(
                        roots = roots,
                        density = scene.density,
                        fontScaleCurve = scene.fontScaleCurve,
                        measuringContext = MEASURING_CONTEXT,
                    )
                }
            },
        )

        // Assert
        val documentRead = assertIs<ScreenRead.Document>(value = read)
        assertEquals(
            expected = MEASURING_CONTEXT,
            actual = documentRead.components.single { it.hole == sectionHole }.input.measuringContext,
        )
    }

    private fun spacedSectionHole(
        slotMinWidthDp: Float = 0f,
        slotMinHeightDp: Float = 0f,
    ): ComponentHole = ComponentHole().apply {
        measurement = HoleMeasurement(
            size = IntSize(
                width = (SECTION_WIDTH_DP * EXAMPLE_DENSITY).roundToInt(),
                height = (SECTION_HEIGHT_DP * EXAMPLE_DENSITY).roundToInt(),
            ),
            slots = mapOf(
                CONTENT_SLOT to Constraints(
                    minWidth = (slotMinWidthDp * EXAMPLE_DENSITY).roundToInt(),
                    maxWidth = (SLOT_MAX_WIDTH_DP * EXAMPLE_DENSITY).roundToInt(),
                    minHeight = (slotMinHeightDp * EXAMPLE_DENSITY).roundToInt(),
                    maxHeight = Constraints.Infinity,
                ),
            ),
        )
    }

    private fun exampleSceneSpec(): SceneSpec = SceneSpec(
        widthPx = (SCENE_WIDTH_DP * EXAMPLE_DENSITY).roundToInt(),
        heightPx = (SCENE_HEIGHT_DP * EXAMPLE_DENSITY).roundToInt(),
        density = Density(density = EXAMPLE_DENSITY),
    )

    private fun ScreenScene.readComponentInput(
        hole: ComponentHole,
    ): ComponentInput = read { roots ->
        val screenRead = readScreen(
            roots = roots,
            density = density,
            fontScaleCurve = fontScaleCurve,
        )
        val document = assertIs<ScreenRead.Document>(value = screenRead)
        document.components.single { it.hole == hole }.input
    }
}
