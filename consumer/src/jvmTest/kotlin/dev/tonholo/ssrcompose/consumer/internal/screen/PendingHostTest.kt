package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.settle
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.UnsettledComponents
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val CARD_ID = 2
private const val BANNER_ID = 3
private const val CARD = "Card"
private const val BANNER = "Banner"

class PendingHostTest {
    @Test
    fun `given a pending document in the host, when a frame is drawn, then it is measured and not on screen`() {
        runBlocking {
            // Arrange
            val measuredWith = mutableListOf<Constraints>()
            var placements = 0
            val rendering = renderingOf(
                bindings = ComponentBindings {
                    bind(name = CARD) {
                        Box(
                            modifier = Modifier
                                .layout { measurable, constraints ->
                                    measuredWith += constraints
                                    val placeable = measurable.measure(constraints = constraints)
                                    layout(width = placeable.width, height = placeable.height) {
                                        placeable.place(x = 0, y = 0)
                                    }
                                }
                                .onPlaced { placements++ },
                        )
                    }
                },
            )
            val measure = heldMeasure()
            measure.follow(next = cardFrame(), shown = null)

            // Act
            withDesktopScene { scene ->
                scene.setContent { PendingHost(measure = measure, shown = null, rendering = rendering) }
                scene.render().close()
            }

            // Assert
            val documentConstraints = Constraints(maxWidth = ROOT_SIDE_DP.toInt())
            assertEquals(expected = listOf(documentConstraints), actual = measuredWith.distinct())
            assertEquals(expected = 0, actual = placements)
        }
    }

    @Test
    fun `given a host in a row sized by intrinsics, when it is laid out, then it answers zero and does not throw`() {
        runBlocking {
            // Arrange
            val rendering = renderingOf(bindings = ComponentBindings { bind(name = CARD) {} })
            val measure = heldMeasure()
            measure.follow(next = cardFrame(), shown = null)
            val rowSizes = mutableMapOf<IntrinsicSize, IntSize>()

            // Act
            IntrinsicSize.entries.forEach { size ->
                withDesktopScene { scene ->
                    scene.setContent {
                        Row(
                            modifier = Modifier
                                .width(intrinsicSize = size)
                                .height(intrinsicSize = size)
                                .onSizeChanged { rowSizes[size] = it },
                        ) {
                            PendingHost(measure = measure, shown = null, rendering = rendering)
                        }
                    }
                    scene.render().close()
                }
            }

            // Assert
            assertEquals(expected = IntrinsicSize.entries.associateWith { IntSize.Zero }, actual = rowSizes)
        }
    }

    @Test
    fun `given a held document, when it is no longer held, then its components are disposed`() {
        runBlocking {
            // Arrange
            val card = ComponentLife()
            val rendering = renderingOf(bindings = ComponentBindings { bind(name = CARD) { card.Track() } })
            val measure = heldMeasure()
            measure.follow(next = cardFrame(), shown = null)
            var disposedWhileHeld = 0

            // Act
            withDesktopScene { scene ->
                scene.setContent { PendingHost(measure = measure, shown = null, rendering = rendering) }
                scene.settle()
                disposedWhileHeld = card.disposed
                measure.follow(next = null, shown = null)
                scene.settle()

                // Assert
                assertEquals(expected = 0, actual = disposedWhileHeld)
                assertEquals(expected = 1, actual = card.created)
                assertEquals(expected = 1, actual = card.disposed)
            }
        }
    }

    @Test
    fun `given a held document and no measure pass, when the host takes another one, then it is disposed`() {
        runBlocking {
            // Arrange
            val card = ComponentLife()
            val rendering = renderingOf(bindings = ComponentBindings { bind(name = CARD) { card.Track() } })
            val first = heldMeasure()
            first.follow(next = cardFrame(), shown = null)
            val current = mutableStateOf(value = first)

            // Act
            withDesktopScene { scene ->
                scene.setContent {
                    Layout(
                        content = {
                            PendingHost(measure = current.value, shown = null, rendering = rendering)
                        },
                    ) { _, _ -> layout(width = 0, height = 0) {} }
                }
                scene.settle()
                val createdBefore = card.created
                current.value = heldMeasure()
                scene.settle()

                // Assert
                assertEquals(expected = 1, actual = createdBefore)
                assertEquals(expected = 1, actual = card.disposed)
            }
        }
    }

    @Test
    fun `given a held document, when the shown one takes its component, then it leaves the off-screen tree`() {
        runBlocking {
            // Arrange
            val card = ComponentLife()
            val shownSizes = MeasuredSizes().apply { componentComposed(id = CARD_ID) }
            val rendering = renderingOf(
                bindings = ComponentBindings { bind(name = CARD) { card.Track() } },
                shownSizes = shownSizes,
            )
            val measure = heldMeasure()
            val shown = mutableStateOf<AppliedDocument?>(value = null)
            val newer = shownFrame(revision = FIRST_REVISION, document = cardFrame().applied.document).applied

            // Act
            withDesktopScene { scene ->
                scene.setContent { PendingHost(measure = measure, shown = shown.value, rendering = rendering) }
                measure.follow(next = cardFrame(), shown = null)
                scene.settle()
                val disposedBefore = card.disposed
                shown.value = newer
                scene.settle()

                // Assert
                assertEquals(expected = 0, actual = disposedBefore)
                assertEquals(expected = 1, actual = card.disposed)
            }
        }
    }

    @Test
    fun `given a held document, when a second one replaces it, then a component in both keeps its state`() {
        runBlocking {
            // Arrange
            val card = ComponentLife()
            val banner = ComponentLife()
            val rendering = renderingOf(
                bindings = ComponentBindings {
                    bind(name = CARD) { card.Track() }
                    bind(name = BANNER) { banner.Track() }
                },
            )
            val measure = heldMeasure()
            measure.follow(next = cardFrame(), shown = null)
            val second = pendingFrame(
                revision = SECOND_REVISION,
                document = documentOf(
                    unmeasured(id = CARD_ID, name = CARD),
                    unmeasured(id = BANNER_ID, name = BANNER),
                ),
            )

            // Act
            withDesktopScene { scene ->
                scene.setContent { PendingHost(measure = measure, shown = null, rendering = rendering) }
                scene.settle()
                measure.follow(next = second, shown = null)
                scene.settle()

                // Assert
                assertEquals(expected = 1, actual = card.created)
                assertEquals(expected = 0, actual = card.disposed)
                assertEquals(expected = 1, actual = banner.created)
            }
        }
    }
}

/** How many times a component's state was created and dropped. */
private class ComponentLife {
    var created = 0
        private set
    var disposed = 0
        private set

    @Composable
    fun Track() {
        remember { created++ }
        DisposableEffect(Unit) { onDispose { disposed++ } }
    }
}

private fun heldMeasure() = PendingMeasure(isPending = { true }, onConfirmed = {})

private fun cardFrame() = pendingFrame(
    revision = FIRST_REVISION,
    document = documentOf(unmeasured(id = CARD_ID, name = CARD)),
)

private fun unmeasured(id: Int, name: String) = componentNode(id = id, name = name).copy(measured = false)

private fun renderingOf(bindings: ComponentBindings, shownSizes: MeasuredSizes = MeasuredSizes()) = ScreenRendering(
    components = AppComponents(bindings = bindings, fonts = DocumentFonts { null }),
    reports = ScreenReports(),
    shownSizes = shownSizes,
    stateLed = null,
    unsettled = UnsettledComponents(),
)
