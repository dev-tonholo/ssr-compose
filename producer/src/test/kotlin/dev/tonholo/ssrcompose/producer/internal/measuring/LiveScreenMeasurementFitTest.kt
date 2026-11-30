package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.testing.FakeFrameTimeSource
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.shown
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val DENSITY = 3.5f
private const val SCREEN_WIDTH_PX = 1440
private const val SCREEN_HEIGHT_PX = 2880
private const val SECTION = "Section"
private const val BADGE = "Badge"
private const val FOOTER = "Footer"
private const val FIRST_TEXT = "Before"
private const val SECOND_TEXT = "After"
private const val CONTENT_SLOT = "content"
private const val SLOT_THE_COMPONENT_DOES_NOT_GIVE = "footer"
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 40f
private const val WIDEST_REPORTABLE_DP = 100_000f
private const val TALL_HEIGHT_THAT_FITS_DP = 70_000f
private const val SIDE_THAT_FITS_ONLY_ALONE_DP = 20_000f
private const val WIDE_SPACE_THAT_FITS_DP = 70_000f
private const val THIN_SPACE_HEIGHT_DP = 100f
private const val WIDE_SPACE_THAT_FITS_PX = 245_000
private const val THIN_SPACE_HEIGHT_PX = 350
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenMeasurementFitTest {
    private val ignoredAndReported = ReportOutcome(framesAfterTheReport = 0, laidOut = null, timesReported = 1)

    @Test
    fun `given a slot space 100,000 dp wide at density 3,5, when reported, then the measurement is ignored`() =
        runTest {
            // Arrange
            val slots = mapOf(
                CONTENT_SLOT to SlotSpace(maxWidth = WIDEST_REPORTABLE_DP, maxHeight = THIN_SPACE_HEIGHT_DP),
            )

            // Act
            val outcome = reportToTheSection(slots = slots)

            // Assert
            assertEquals(expected = ignoredAndReported, actual = outcome)
        }

    @Test
    fun `given a slot space with sides that fit only apart, when reported, then the measurement is ignored`() =
        runTest {
            // Arrange
            val slots = mapOf(
                CONTENT_SLOT to SlotSpace(
                    maxWidth = SIDE_THAT_FITS_ONLY_ALONE_DP,
                    maxHeight = SIDE_THAT_FITS_ONLY_ALONE_DP,
                ),
            )

            // Act
            val outcome = reportToTheSection(slots = slots)

            // Assert
            assertEquals(expected = ignoredAndReported, actual = outcome)
        }

    @Test
    fun `given a slot space with a minimum too large and no maximum, when reported, then it is ignored`() = runTest {
        // Arrange
        val slots = mapOf(
            CONTENT_SLOT to SlotSpace(maxWidth = null, maxHeight = null, minWidth = WIDEST_REPORTABLE_DP),
        )

        // Act
        val outcome = reportToTheSection(slots = slots)

        // Assert
        assertEquals(expected = ignoredAndReported, actual = outcome)
    }

    @Test
    fun `given a space too large for a slot the component does not give, when reported, then it is ignored`() =
        runTest {
            // Arrange
            val slots = mapOf(
                SLOT_THE_COMPONENT_DOES_NOT_GIVE to
                    SlotSpace(maxWidth = WIDEST_REPORTABLE_DP, maxHeight = THIN_SPACE_HEIGHT_DP),
            )

            // Act
            val outcome = reportToTheSection(slots = slots)

            // Assert
            assertEquals(expected = ignoredAndReported, actual = outcome)
        }

    @Test
    fun `given a slot space 70,000 by 100 dp at density 3,5, which fits, when reported, then it applies`() = runTest {
        // Arrange
        val observer = FakeMeasuringObserver()
        val hole = ComponentHole()
        val screen = testLiveScreen(setup = denseSetup(), options = LiveScreenTestOptions(measuringObserver = observer)) { SectionWithSlot(hole = hole) }
        val space = SlotSpace(maxWidth = WIDE_SPACE_THAT_FITS_DP, maxHeight = THIN_SPACE_HEIGHT_DP)

        screen.frames().test {
            val first = awaitItem()

            // Act
            screen.measured(
                revision = first.sent().revision,
                components = listOf(
                    first.reportOf(
                        name = SECTION,
                        width = WIDTH_DP,
                        height = HEIGHT_DP,
                        slots = mapOf(CONTENT_SLOT to space),
                    ),
                ),
            )
            val second = awaitItem()

            // Assert
            assertTrue(actual = second.component(name = SECTION).measured)
            assertEquals(
                expected = Constraints(maxWidth = WIDE_SPACE_THAT_FITS_PX, maxHeight = THIN_SPACE_HEIGHT_PX),
                actual = hole.measurement?.slots?.get(key = CONTENT_SLOT),
            )
            assertEquals(expected = 0, actual = observer.measurementsTooLarge)
        }
    }

    @Test
    fun `given a component 100,000 dp wide at density 3,5, when reported, then the measurement is ignored`() =
        runTest {
            // Arrange
            val width = WIDEST_REPORTABLE_DP

            // Act
            val outcome = reportToTheSection(width = width)

            // Assert
            assertEquals(expected = ignoredAndReported, actual = outcome)
        }

    @Test
    fun `given a component size with sides that fit only apart, when reported, then the measurement is ignored`() =
        runTest {
            // Arrange
            val side = SIDE_THAT_FITS_ONLY_ALONE_DP

            // Act
            val outcome = reportToTheSection(width = side, height = side)

            // Assert
            assertEquals(expected = ignoredAndReported, actual = outcome)
        }

    @Test
    fun `given a component 100,000 dp tall beside a matchParentSize box in a scroll, when reported, then it is ignored`() =
        runTest {
            // Arrange
            var text by mutableStateOf(value = FIRST_TEXT)
            val observer = FakeMeasuringObserver()
            val hole = ComponentHole()
            val screen = testLiveScreen(setup = denseSetup(), options = LiveScreenTestOptions(measuringObserver = observer)) {
                SectionBesideAMatchingBoxInAScroll(hole = hole, text = text)
            }

            screen.frames().test {
                val first = awaitItem()
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        first.reportOf(name = SECTION, width = WIDTH_DP, height = WIDEST_REPORTABLE_DP),
                    ),
                )
                advanceUntilIdle()

                // Act
                text = SECOND_TEXT
                val forced = awaitItem()

                // Assert
                assertEquals(expected = listOf(SECOND_TEXT), actual = forced.shown().texts)
                assertTrue(actual = forced.sent().pending)
                assertFalse(actual = forced.component(name = SECTION).measured)
                assertNull(actual = hole.measurement)
                assertEquals(expected = 1, actual = observer.measurementsTooLarge)
            }
        }

    @Test
    fun `given a component 70,000 dp tall beside a matchParentSize box in a scroll, when reported, then it applies`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val hole = ComponentHole()
            val screen = testLiveScreen(setup = denseSetup(), options = LiveScreenTestOptions(measuringObserver = observer)) {
                SectionBesideAMatchingBoxInAScroll(hole = hole, text = FIRST_TEXT)
            }

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        first.reportOf(name = SECTION, width = WIDTH_DP, height = TALL_HEIGHT_THAT_FITS_DP),
                    ),
                )
                val second = awaitItem()

                // Assert
                assertFalse(actual = second.sent().pending)
                assertEquals(expected = TALL_HEIGHT_THAT_FITS_DP, actual = second.component(name = SECTION).height)
                assertEquals(expected = 0, actual = observer.measurementsTooLarge)
            }
        }

    @Test
    fun `given an idle screen, when only a measurement too large arrives, then it renders no frame`() = runTest {
        // Arrange
        val clock = FakeFrameTimeSource()
        val hole = ComponentHole()
        val screen = testLiveScreen(setup = denseSetup(), options = LiveScreenTestOptions(frameTime = clock)) { SectionWithSlot(hole = hole) }

        screen.frames().test {
            val first = awaitItem()
            advanceUntilIdle()
            val rendersBefore = clock.reads

            // Act
            screen.measured(
                revision = first.sent().revision,
                components = listOf(first.reportOf(name = SECTION, width = WIDTH_DP, height = WIDEST_REPORTABLE_DP)),
            )
            advanceUntilIdle()

            // Assert
            assertEquals(expected = 0, actual = clock.reads - rendersBefore)
        }
    }

    @Test
    fun `given two bad measurements around a valid one, when applied, then only the valid applies, reported once`() =
        runTest {
            // Arrange
            val observer = FakeMeasuringObserver()
            val screen = testLiveScreen(setup = denseSetup(), options = LiveScreenTestOptions(measuringObserver = observer)) {
                Box {
                    ConsumerComponent(catalogVersion = CATALOG, name = SECTION)
                    ConsumerComponent(catalogVersion = CATALOG, name = BADGE)
                    ConsumerComponent(catalogVersion = CATALOG, name = FOOTER)
                }
            }
            val unfit = mapOf(
                CONTENT_SLOT to SlotSpace(maxWidth = WIDEST_REPORTABLE_DP, maxHeight = THIN_SPACE_HEIGHT_DP),
            )

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        first.reportOf(name = SECTION, width = WIDTH_DP, height = HEIGHT_DP, slots = unfit),
                        first.reportOf(name = BADGE, width = WIDTH_DP, height = HEIGHT_DP),
                        first.reportOf(name = FOOTER, width = WIDTH_DP, height = HEIGHT_DP, slots = unfit),
                    ),
                )
                val second = awaitItem()

                // Assert
                assertEquals(
                    expected = listOf(false, true, false),
                    actual = listOf(SECTION, BADGE, FOOTER).map { second.component(name = it).measured },
                )
                assertEquals(expected = 1, actual = observer.measurementsTooLarge)
            }
        }

    /** What a screen did after one report of its section, which gives one slot. */
    private suspend fun TestScope.reportToTheSection(
        slots: Map<String, SlotSpace> = emptyMap(),
        width: Float = WIDTH_DP,
        height: Float = HEIGHT_DP,
    ): ReportOutcome {
        val observer = FakeMeasuringObserver()
        val hole = ComponentHole()
        val screen = testLiveScreen(setup = denseSetup(), options = LiveScreenTestOptions(measuringObserver = observer)) {
            SectionWithSlot(hole = hole)
        }
        var framesAfterTheReport = 0
        screen.frames().test {
            val first = awaitItem()
            screen.measured(
                revision = first.sent().revision,
                components = listOf(
                    first.reportOf(name = SECTION, width = width, height = height, slots = slots),
                ),
            )
            advanceUntilIdle()
            framesAfterTheReport = cancelAndConsumeRemainingEvents().size
        }
        return ReportOutcome(
            framesAfterTheReport = framesAfterTheReport,
            laidOut = hole.measurement,
            timesReported = observer.measurementsTooLarge,
        )
    }

    private data class ReportOutcome(
        val framesAfterTheReport: Int,
        val laidOut: HoleMeasurement?,
        val timesReported: Int,
    )

    @Composable
    private fun SectionBesideAMatchingBoxInAScroll(hole: ComponentHole, text: String) {
        Column(modifier = Modifier.verticalScroll(state = rememberScrollState())) {
            Box {
                HoleLayout(catalogVersion = CATALOG, name = SECTION, hole = hole)
                Box(modifier = Modifier.matchParentSize())
            }
            ShownText(text = text)
        }
    }

    @Composable
    private fun SectionWithSlot(hole: ComponentHole) {
        HoleLayout(catalogVersion = CATALOG, name = SECTION, slots = mapOf(CONTENT_SLOT to {}), hole = hole)
    }

    private fun denseSetup(): SceneSetup = SceneSetup(
        widthPx = SCREEN_WIDTH_PX,
        heightPx = SCREEN_HEIGHT_PX,
        density = Density(density = DENSITY, fontScale = 1f),
        layoutDirection = LayoutDirection.Ltr,
    )
}
