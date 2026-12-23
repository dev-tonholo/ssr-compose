package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.SlotHost
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.unhosted
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

private const val DENSITY = 2f
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val PENDING_START_REVISION = 2L
private const val PENDING_END_REVISION = 4L
private const val CARD_ID = 2
private const val BADGE_ID = 3
private const val CARD = "Card"
private const val BADGE = "Badge"
private const val TITLE = "title"
private const val FIRST_TEXT = "First"
private const val SECOND_TEXT = "Second"
private const val EXPECTED_TWO_RENDERS = 2
private const val EXPECTED_ONE_COMPOSITION = 1

private fun cardNode(text: String): DocumentNode.Component = componentNode(id = CARD_ID, name = CARD).copy(
    values = mapOf(TITLE to DataValue.Text(value = text)),
)

class MeasuredTreeTest {
    @Test
    fun `given two shown revisions, when the shown screen recomposes, then MeasuredTree is the same object`() {
        // Arrange
        val observedHosts = mutableListOf<SlotHost>()
        val bindings = ComponentBindings {
            bind(name = CARD) { scope ->
                observedHosts += scope.slots.host
                scope.text(name = TITLE)
            }
        }
        val components = AppComponents(bindings = bindings, fonts = DocumentFonts { null })
        val reports = ScreenReports()
        var shown by mutableStateOf(
            value = shownFrame(revision = FIRST_REVISION, document = documentOf(cardNode(text = FIRST_TEXT))),
        )

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                        ScreenContent(shown = shown, pending = null, components = components, reports = reports)
                    }
                }
            },
            interact = { recompose ->
                shown = shownFrame(
                    revision = SECOND_REVISION,
                    document = documentOf(cardNode(text = SECOND_TEXT)),
                )
                recompose()
            },
        )

        // Assert
        assertEquals(expected = EXPECTED_TWO_RENDERS, actual = observedHosts.size)
        assertSame(expected = observedHosts.first(), actual = observedHosts.last())
    }

    @Test
    fun `given a shown screen and pending documents, when pending arrives, then shown binding does not recompose`() {
        // Arrange
        var shownCompositions = 0
        val bindings = ComponentBindings {
            bind(name = CARD) { shownCompositions++ }
            bind(name = BADGE) {}
        }
        val shown = shownFrame(revision = FIRST_REVISION, document = documentOf(cardNode(text = FIRST_TEXT)))
        val components = AppComponents(bindings = bindings, fonts = DocumentFonts { null })
        val reports = ScreenReports()
        var pending by mutableStateOf<PendingDocument?>(value = null)

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                        ScreenContent(
                            shown = shown,
                            pending = pending,
                            components = components,
                            reports = reports,
                            offScreen = unhosted(pending = pending),
                        )
                    }
                }
            },
            interact = { recompose ->
                for (revision in PENDING_START_REVISION..PENDING_END_REVISION) {
                    pending = pendingFrame(
                        revision = revision,
                        document = documentOf(componentNode(id = BADGE_ID, name = BADGE)),
                        shown = shown.applied,
                    )
                    recompose()
                }
            },
        )

        // Assert
        assertEquals(expected = EXPECTED_ONE_COMPOSITION, actual = shownCompositions)
    }
}
