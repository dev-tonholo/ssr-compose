@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.NoopApplier
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.composeOnce
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.unhosted
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val PENDING_REVISION = 4L
private const val SHOWN_REVISION = 3L
private const val DENSITY = 3f
private const val COLLECTOR_DENSITY = 2f
private const val UPDATED_DENSITY = 4f
private const val UPDATED_WIDTH_DP = 40f
private const val UPDATED_HEIGHT_DP = 20f
private const val TOO_LONG_DP = 100_000f
private const val SLOT_SIDE_DP = 100f
private const val TOP_ID = 2
private const val NESTED_ID = 3
private const val TOP_COMPONENT = "Section"
private const val NESTED_COMPONENT = "Badge"
private const val MISSING_COMPONENT = "Unknown"
private const val SLOT_NAME = "content"
private const val MEASURED_WIDTH_PX = 160
private const val MEASURED_HEIGHT_PX = 80
private const val MEASURED_WIDTH_DP = 80f
private const val MEASURED_HEIGHT_DP = 40f
private const val PARENT_CONSTRAINT_PX = 500

class MeasuringDocumentTest {
    @Test
    fun `given a measurable pending document, when the pending tree composes, then top-level components compose`() {
        // Arrange
        val composed = mutableListOf<String>()
        val unreadableRevisions = mutableListOf<Long>()
        val bindings = ComponentBindings {
            bind(TOP_COMPONENT) { composed += TOP_COMPONENT }
            bind(NESTED_COMPONENT) { composed += NESTED_COMPONENT }
        }
        val nested = componentNode(id = NESTED_ID, name = NESTED_COMPONENT)
        val top = componentNode(id = TOP_ID, name = TOP_COMPONENT).copy(
            measured = false,
            slots = mapOf(
                SLOT_NAME to SlotContent(width = SLOT_SIDE_DP, height = SLOT_SIDE_DP, nodes = listOf(nested)),
            ),
        )
        val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(top))

        // Act
        composeOnce {
            InHeadlessUi {
                CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                    ScreenContent(
                        shown = null,
                        pending = pending,
                        components = AppComponents(bindings = bindings, fonts = DocumentFonts { null }),
                        reports = ScreenReports(onUnreadable = { revision -> unreadableRevisions += revision }),
                        offScreen = unhosted(pending = pending),
                    )
                }
            }
        }

        // Assert
        assertEquals(expected = listOf(TOP_COMPONENT), actual = composed)
        assertEquals(expected = emptyList(), actual = unreadableRevisions)
    }

    @Test
    fun `given an unmeasurable pending document, when the pending tree composes, then unreadable is reported`() {
        // Arrange
        val composed = mutableListOf<String>()
        val unreadableRevisions = mutableListOf<Long>()
        val bindings = ComponentBindings { bind(TOP_COMPONENT) { composed += TOP_COMPONENT } }
        val unmeasurable = componentNode(id = TOP_ID, name = TOP_COMPONENT).copy(maxWidth = TOO_LONG_DP)
        val pending = pendingFrame(revision = PENDING_REVISION, document = documentOf(unmeasurable))

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                        ScreenContent(
                            shown = null,
                            pending = pending,
                            components = AppComponents(bindings = bindings, fonts = DocumentFonts { null }),
                            reports = ScreenReports(onUnreadable = { revision -> unreadableRevisions += revision }),
                            offScreen = unhosted(pending = pending),
                        )
                    }
                }
            },
            interact = { recompose -> recompose() },
        )

        // Assert
        assertEquals(expected = emptyList(), actual = composed)
        assertEquals(expected = listOf(PENDING_REVISION), actual = unreadableRevisions)
    }

    @Test
    fun `given a pending document with a missing binding, when the pending tree composes, then mismatch reports`() {
        // Arrange
        val mismatches = mutableListOf<Pair<Long, String>>()
        val pending = pendingFrame(
            revision = PENDING_REVISION,
            document = documentOf(componentNode(id = TOP_ID, name = MISSING_COMPONENT).copy(measured = false)),
        )

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    ScreenContent(
                        shown = null,
                        pending = pending,
                        components = AppComponents(
                            bindings = ComponentBindings {},
                            fonts = DocumentFonts { null },
                        ),
                        reports = ScreenReports(
                            onMismatch = { revision, component -> mismatches += revision to component },
                        ),
                        offScreen = unhosted(pending = pending),
                    )
                }
            },
            interact = { recompose -> recompose() },
        )

        // Assert
        assertEquals(expected = listOf(PENDING_REVISION to MISSING_COMPONENT), actual = mismatches)
    }

    @Test
    fun `given offScreenMeasuringPolicy, when measured, then every child gets unconstrained and nothing is placed`() {
        // Arrange
        val firstChild = FakeMeasurable { IntSize(width = MEASURED_WIDTH_PX, height = MEASURED_HEIGHT_PX) }
        val secondChild = FakeMeasurable { IntSize(width = MEASURED_WIDTH_PX, height = MEASURED_HEIGHT_PX) }
        val scope = FakeMeasureScope(density = DENSITY)
        val parentConstraints = Constraints(maxWidth = PARENT_CONSTRAINT_PX, maxHeight = PARENT_CONSTRAINT_PX)

        // Act
        val result = with(offScreenMeasuringPolicy) {
            scope.measure(measurables = listOf(firstChild, secondChild), constraints = parentConstraints)
        }
        result.placeChildren()

        // Assert
        assertEquals(expected = listOf(Constraints()), actual = firstChild.receivedConstraints)
        assertEquals(expected = listOf(Constraints()), actual = secondChild.receivedConstraints)
        assertEquals(expected = 0, actual = result.width)
        assertEquals(expected = 0, actual = result.height)
        assertNull(actual = firstChild.placeables.single().placedAt)
        assertNull(actual = secondChild.placeables.single().placedAt)
    }

    @Test
    fun `given an enabled document collector, when componentMeasured runs, then pending report reaches onReport`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val recomposer = Recomposer(effectCoroutineContext = coroutineContext + clock)
            val recomposing = launch(context = clock) { recomposer.runRecomposeAndApplyChanges() }
            val composition = Composition(applier = NoopApplier(), parent = recomposer)
            val node = componentNode(id = TOP_ID, name = TOP_COMPONENT).copy(measured = false)
            val shown = shownFrame(
                revision = PENDING_REVISION,
                document = documentOf(node),
                density = COLLECTOR_DENSITY,
            )
            val reports = mutableListOf<Pair<Long, List<Measurement>>>()
            val sizes = MeasuredSizes()
            val sources = MeasureSources(shown = sizes)
            try {
                composition.setContent {
                    InHeadlessUi {
                        CompositionLocalProvider(LocalDensity provides Density(density = COLLECTOR_DENSITY)) {
                            rememberShownCollector(
                                shown = shown,
                                sources = sources,
                                enabled = true,
                                onReport = { revision, components -> reports += revision to components },
                            )
                        }
                    }
                }
                runCurrent()

                // Act
                sizes.componentMeasured(
                    node = node,
                    size = IntSize(width = MEASURED_WIDTH_PX, height = MEASURED_HEIGHT_PX),
                    density = COLLECTOR_DENSITY,
                )
                runCurrent()
                clock.sendFrame(timeNanos = 0L)
                runCurrent()

                // Assert
                val expected = PENDING_REVISION to listOf(
                    Measurement(id = TOP_ID, width = MEASURED_WIDTH_DP, height = MEASURED_HEIGHT_DP),
                )
                assertEquals(expected = listOf(expected), actual = reports)
            } finally {
                composition.dispose()
                recomposer.cancel()
                recomposing.cancel()
            }
        }

    @Test
    fun `given a shown collector, when enabled becomes false, then collector stays same and stops reporting`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val recomposer = Recomposer(effectCoroutineContext = coroutineContext + clock)
            val recomposing = launch(context = clock) { recomposer.runRecomposeAndApplyChanges() }
            val composition = Composition(applier = NoopApplier(), parent = recomposer)
            val node = componentNode(id = TOP_ID, name = TOP_COMPONENT).copy(measured = false)
            val shown = shownFrame(
                revision = SHOWN_REVISION,
                document = documentOf(node),
                density = COLLECTOR_DENSITY,
            )
            val reports = mutableListOf<Pair<Long, List<Measurement>>>()
            val sizes = MeasuredSizes()
            val sources = MeasureSources(shown = sizes)
            var enabled by mutableStateOf(true)
            var collector: MeasureCollector? = null
            try {
                composition.setContent {
                    InHeadlessUi {
                        CompositionLocalProvider(LocalDensity provides Density(density = COLLECTOR_DENSITY)) {
                            collector = rememberShownCollector(
                                shown = shown,
                                sources = sources,
                                enabled = enabled,
                                onReport = { revision, components -> reports += revision to components },
                            )
                        }
                    }
                }
                runCurrent()
                val firstCollector = checkNotNull(collector)

                // Act
                enabled = false
                Snapshot.sendApplyNotifications()
                runCurrent()
                clock.sendFrame(timeNanos = 0L)
                runCurrent()
                val secondCollector = checkNotNull(collector)
                sizes.componentMeasured(
                    node = node,
                    size = IntSize(width = MEASURED_WIDTH_PX, height = MEASURED_HEIGHT_PX),
                    density = COLLECTOR_DENSITY,
                )
                runCurrent()
                clock.sendFrame(timeNanos = 1L)
                runCurrent()

                // Assert
                assertSame(expected = firstCollector, actual = secondCollector)
                assertEquals(expected = emptyList(), actual = reports)
            } finally {
                composition.dispose()
                recomposer.cancel()
                recomposing.cancel()
            }
        }

    @Test
    fun `given an unchanged shown document, when LocalDensity changes, then sizes are sent again`() = runTest {
        // Arrange
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(effectCoroutineContext = coroutineContext + clock)
        val recomposing = launch(context = clock) { recomposer.runRecomposeAndApplyChanges() }
        val composition = Composition(applier = NoopApplier(), parent = recomposer)
        val node = componentNode(id = TOP_ID, name = TOP_COMPONENT)
            .copy(width = MEASURED_WIDTH_DP, height = MEASURED_HEIGHT_DP, measured = true)
        val previous = shownFrame(
            revision = SHOWN_REVISION - 1,
            document = documentOf(node),
            density = COLLECTOR_DENSITY,
        )
        val shown = shownFrame(
            revision = SHOWN_REVISION,
            document = previous.document,
            held = previous.applied,
            density = COLLECTOR_DENSITY,
        )
        val reports = mutableListOf<Pair<Long, List<Measurement>>>()
        val sizes = MeasuredSizes()
        val sources = MeasureSources(shown = sizes)
        var density by mutableStateOf(COLLECTOR_DENSITY)
        try {
            composition.setContent {
                InHeadlessUi {
                    CompositionLocalProvider(LocalDensity provides Density(density = density)) {
                        rememberShownCollector(
                            shown = shown,
                            sources = sources,
                            enabled = true,
                            onReport = { revision, batch -> reports += revision to batch },
                        )
                    }
                }
            }
            runCurrent()
            val measuredSize = IntSize(width = MEASURED_WIDTH_PX, height = MEASURED_HEIGHT_PX)
            sizes.componentMeasured(node = node, size = measuredSize, density = COLLECTOR_DENSITY)
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Act
            density = UPDATED_DENSITY
            Snapshot.sendApplyNotifications()
            runCurrent()
            sizes.componentMeasured(node = node, size = measuredSize, density = UPDATED_DENSITY)
            sizes.takeChangedIds()
            clock.sendFrame(timeNanos = 1L)
            runCurrent()
            clock.sendFrame(timeNanos = 2L)
            runCurrent()

            // Assert
            val expected = SHOWN_REVISION to listOf(
                Measurement(id = TOP_ID, width = UPDATED_WIDTH_DP, height = UPDATED_HEIGHT_DP),
            )
            assertEquals(expected = listOf(expected), actual = reports)
        } finally {
            composition.dispose()
            recomposer.cancel()
            recomposing.cancel()
        }
    }
}
