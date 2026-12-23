package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.settle
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hosted
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SHOWN_REVISION = 1L
private const val PENDING_REVISION = 2L
private const val PANEL_ID = 2
private const val ROW_ID = 3
private const val PANEL = "Panel"
private const val ROW = "Row"
private const val SLOT = "content"
private const val SIDE_DP = 40f
private const val WIDE_DP = 80f

class HostedOwnershipTest {
    @Test
    fun `given a held document, when the shown panel closes its slot, then only that panel reports it`() {
        // Arrange
        val isOpen = mutableStateOf(value = true)
        var panels = 0
        val reports = mutableListOf<Pair<Long, Measurement>>()
        val shown = shownFrame(revision = SHOWN_REVISION, document = documentOf(panel()))
        val pending = pendingFrame(
            revision = PENDING_REVISION,
            document = documentOf(panel(), row()),
            shown = shown.applied,
        )
        val components = AppComponents(
            bindings = ComponentBindings {
                bind(name = PANEL) { placed ->
                    remember { panels++ }
                    Box(modifier = Modifier.size(size = SIDE_DP.dp)) {
                        if (isOpen.value) placed.slot(name = SLOT)()
                    }
                }
                bind(name = ROW) { Box(modifier = Modifier.size(size = SIDE_DP.dp)) }
            },
            fonts = DocumentFonts { null },
        )

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(
                    shown = shown,
                    pending = pending,
                    components = components,
                    reports = ScreenReports(
                        onReport = { revision, sizes -> reports += sizes.map { size -> revision to size } },
                    ),
                    offScreen = hosted(pending = pending),
                )
            }
            scene.settle()
            val idsWhileOpen = reports.map { [revision, size] -> revision to size.id }
            reports.clear()

            // Act
            isOpen.value = false
            scene.settle()

            // Assert
            assertEquals(expected = listOf(PENDING_REVISION to ROW_ID), actual = idsWhileOpen)
            [val revision, val panel] = reports.single()
            assertEquals(expected = PENDING_REVISION, actual = revision)
            assertEquals(expected = PANEL_ID, actual = panel.id)
            assertEquals(expected = emptySet(), actual = panel.slots.keys)
            assertEquals(expected = 1, actual = panels)
        }
    }

    @Test
    fun `given changed slot content returning each round, when hosted pending, then its owners alternate`() {
        // Arrange
        val isWide = mutableStateOf(value = false)
        var panels = 0
        val drawnWidths = mutableListOf<Int>()
        val reports = mutableListOf<Pair<Long, Measurement>>()
        val pending = mutableStateOf<PendingDocument?>(value = null)
        val components = AppComponents(
            bindings = ComponentBindings {
                bind(name = PANEL) { placed ->
                    val ownWidth = remember { if (panels++ == 0) isWide else mutableStateOf(value = false) }
                    WideningPanel(isWide = ownWidth.value, slot = placed.slot(name = SLOT), onPlaced = drawnWidths::add)
                }
            },
            fonts = DocumentFonts { null },
        )
        val shown = shownFrame(revision = SHOWN_REVISION, document = documentOf(panel()))

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(
                    shown = shown,
                    pending = pending.value,
                    components = components,
                    reports = ScreenReports(
                        onReport = { revision, sizes -> reports += sizes.map { size -> revision to size } },
                    ),
                    offScreen = hosted(pending = pending.value),
                )
            }
            scene.settle()
            drawnWidths.clear()
            isWide.value = true
            scene.settle()

            // Act
            val answers = (PENDING_REVISION..PENDING_REVISION + 3).map { revision ->
                val width = if (revision % 2 == 0L) WIDE_DP else SIDE_DP
                val document = documentOf(panel(width = width).copy(measured = false))
                pending.value = pendingFrame(revision = revision, document = document, shown = shown.applied)
                scene.settle()
                reports.single { it.first == revision }.second.slots.getValue(key = SLOT).maxWidth
            }

            // Assert
            assertEquals(expected = listOf(SIDE_DP, WIDE_DP, SIDE_DP, WIDE_DP), actual = answers)
            assertEquals(expected = setOf(WIDE_DP.toInt()), actual = drawnWidths.toSet())
        }
    }
}

@Composable
private fun WideningPanel(
    isWide: Boolean,
    slot: @Composable () -> Unit,
    onPlaced: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(content = slot, modifier = modifier) { children, _ ->
        val width = (if (isWide) WIDE_DP else SIDE_DP).dp.roundToPx()
        val placeables = children.map { child -> child.measure(constraints = Constraints(maxWidth = width)) }
        layout(width = width, height = SIDE_DP.dp.roundToPx()) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
            onPlaced(width)
        }
    }
}

private fun row() = componentNode(id = ROW_ID, name = ROW).copy(measured = false)

private fun panel(width: Float = SIDE_DP) = componentNode(id = PANEL_ID, name = PANEL).copy(
    width = width,
    height = SIDE_DP,
    slots = mapOf(
        SLOT to SlotContent(
            width = width,
            height = 0f,
            space = SlotSpace(minWidth = 0f, maxWidth = width, minHeight = 0f, maxHeight = SIDE_DP),
            nodes = emptyList(),
        ),
    ),
)
