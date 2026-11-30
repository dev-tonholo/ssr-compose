package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.reportUnmeasured
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import dev.tonholo.ssrcompose.producer.testing.unmeasuredNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CONTENT_SLOT = "content"
private const val EXAMPLE_DENSITY = 5f
private const val SCREEN_WIDTH_PX = 2057
private const val SCREEN_HEIGHT_PX = 4217
private const val SCREEN_PADDING_DP = 16
private const val SECTION_WIDTH_DP = 379.4f
private const val FIRST_SECTION_HEIGHT_DP = 40f
private const val SECTION_AROUND_THE_TEXT_HEIGHT_DP = 60f
private const val SLOT_MAX_WIDTH_DP = 347.4f
private const val TEXT_HEIGHT_DP = 20f
private const val TEXT_SIZE_SP = 14
private const val TEXT_LINE_HEIGHT_SP = 20
private const val SLOT_TEXT = "Rendered by the server"
private const val SETTLED_REVISION = 3L
private const val OUTER = "Outer"
private const val MIDDLE = "Middle"
private const val INNER = "Inner"
private const val OUTER_SLOT_CONTENT_WIDTH_DP = 200
private const val OUTER_SLOT_CONTENT_HEIGHT_DP = 100
private const val MIDDLE_SLOT_CONTENT_WIDTH_DP = 100
private const val MIDDLE_SLOT_CONTENT_HEIGHT_DP = 50
private const val FIRST_SIBLING = "FirstSibling"
private const val SECOND_SIBLING = "SecondSibling"
private const val COLUMN_HEIGHT_DP = 200
private const val SIBLING_WIDTH_DP = 100f
private const val FIRST_SIBLING_HEIGHT_DP = 40f
private const val SECOND_SIBLING_HEIGHT_DP = 30f
private val CATALOG = CatalogVersion(value = "1.0.0")

class LiveScreenNestingTest {
    @Test
    fun `given example 3 from an empty first document, when the section is reported twice, then it settles at 3`() =
        runTest {
            // Arrange
            val screen = testLiveScreen(setup = exampleSetup()) { ExampleThree() }
            val space = mapOf(CONTENT_SLOT to SlotSpace(maxWidth = SLOT_MAX_WIDTH_DP, maxHeight = null))

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        first.reportOf(
                            name = SECTION,
                            width = SECTION_WIDTH_DP,
                            height = FIRST_SECTION_HEIGHT_DP,
                            slots = space,
                        ),
                    ),
                )
                val second = awaitItem()
                screen.measured(
                    revision = second.sent().revision,
                    components = listOf(
                        second.reportOf(
                            name = SECTION,
                            width = SECTION_WIDTH_DP,
                            height = SECTION_AROUND_THE_TEXT_HEIGHT_DP,
                            slots = space,
                        ),
                    ),
                )
                val third = awaitItem()

                // Assert
                assertEquals(expected = listOf(true, true, false), actual = listOf(first, second, third).pendings())
                assertEquals(expected = SETTLED_REVISION, actual = third.sent().revision)
                val section = third.component(name = SECTION)
                assertEquals(expected = SECTION_AROUND_THE_TEXT_HEIGHT_DP, actual = section.height)
                val text = assertIs<DocumentNode.Text>(value = section.slots.getValue(key = CONTENT_SLOT).nodes.single())
                assertEquals(expected = TEXT_HEIGHT_DP, actual = text.height)
            }
        }

    @Test
    fun `given components three slots deep, when each is reported, then the screen stays pending until the last`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = testLiveScreen(options = LiveScreenTestOptions(measuringObserver = observer)) { ThreeLevels() }

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.reportUnmeasured(frame = first)
                val second = awaitItem()
                screen.reportUnmeasured(frame = second)
                val third = awaitItem()
                screen.reportUnmeasured(frame = third, except = setOf(INNER))
                val fourth = awaitItem()
                screen.reportUnmeasured(frame = fourth)
                val fifth = awaitItem()

                // Assert
                val frames = listOf(first, second, third, fourth, fifth)
                assertEquals(
                    expected = listOf(
                        listOf(OUTER),
                        listOf(OUTER, MIDDLE),
                        listOf(MIDDLE, INNER),
                        listOf(INNER),
                        emptyList(),
                    ),
                    actual = frames.map { frame -> frame.unmeasuredNames() },
                )
                assertEquals(expected = listOf(true, true, true, true, false), actual = frames.pendings())
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
            }
        }

    @Test
    fun `given a bounded column with two siblings, when both report at revision 1, then revision 3 settles`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = testLiveScreen(options = LiveScreenTestOptions(measuringObserver = observer)) {
                Column(modifier = Modifier.height(height = COLUMN_HEIGHT_DP.dp)) {
                    ConsumerComponent(catalogVersion = CATALOG, name = FIRST_SIBLING)
                    ConsumerComponent(catalogVersion = CATALOG, name = SECOND_SIBLING)
                }
            }

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        siblingReport(frame = first, name = FIRST_SIBLING, height = FIRST_SIBLING_HEIGHT_DP),
                        siblingReport(frame = first, name = SECOND_SIBLING, height = SECOND_SIBLING_HEIGHT_DP),
                    ),
                )
                val second = awaitItem()
                screen.measured(
                    revision = second.sent().revision,
                    components = listOf(
                        siblingReport(frame = second, name = SECOND_SIBLING, height = SECOND_SIBLING_HEIGHT_DP),
                    ),
                )
                val third = awaitItem()

                // Assert
                assertTrue(actual = second.sent().pending)
                assertTrue(actual = second.component(name = FIRST_SIBLING).measured)
                assertFalse(actual = second.component(name = SECOND_SIBLING).measured)
                assertFalse(actual = third.sent().pending)
                assertEquals(expected = SETTLED_REVISION, actual = third.sent().revision)
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
            }
        }

    @Composable
    private fun ExampleThree() {
        Box(modifier = Modifier.padding(all = SCREEN_PADDING_DP.dp)) {
            ConsumerComponent(
                catalogVersion = CATALOG,
                name = SECTION,
                slots = mapOf(CONTENT_SLOT to { OneLineText() }),
            )
        }
    }

    @Composable
    private fun OneLineText() {
        val lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        )
        ScaledBasicText(
            text = SLOT_TEXT,
            style = robotoStyle(sizeSp = TEXT_SIZE_SP)
                .copy(lineHeight = TEXT_LINE_HEIGHT_SP.sp, lineHeightStyle = lineHeightStyle),
        )
    }

    /** Each slot's content has a fixed size, so a size reported below never changes a slot above it. */
    @Composable
    private fun ThreeLevels() {
        ConsumerComponent(
            catalogVersion = CATALOG,
            name = OUTER,
            slots = mapOf(
                CONTENT_SLOT to {
                    Box(
                        modifier = Modifier.size(
                            width = OUTER_SLOT_CONTENT_WIDTH_DP.dp,
                            height = OUTER_SLOT_CONTENT_HEIGHT_DP.dp,
                        ),
                    ) {
                        MiddleLevel()
                    }
                },
            ),
        )
    }

    @Composable
    private fun MiddleLevel() {
        ConsumerComponent(
            catalogVersion = CATALOG,
            name = MIDDLE,
            slots = mapOf(
                CONTENT_SLOT to {
                    Box(
                        modifier = Modifier.size(
                            width = MIDDLE_SLOT_CONTENT_WIDTH_DP.dp,
                            height = MIDDLE_SLOT_CONTENT_HEIGHT_DP.dp,
                        ),
                    ) {
                        ConsumerComponent(catalogVersion = CATALOG, name = INNER)
                    }
                },
            ),
        )
    }

    private fun exampleSetup(): SceneSetup = SceneSetup(
        widthPx = SCREEN_WIDTH_PX,
        heightPx = SCREEN_HEIGHT_PX,
        density = Density(density = EXAMPLE_DENSITY, fontScale = 1f),
        layoutDirection = LayoutDirection.Ltr,
    )

    private fun siblingReport(frame: ScreenFrame, name: String, height: Float) =
        frame.reportOf(name = name, width = SIBLING_WIDTH_DP, height = height)

    private fun List<ScreenFrame>.pendings(): List<Boolean> = map { frame -> frame.sent().pending }
}
