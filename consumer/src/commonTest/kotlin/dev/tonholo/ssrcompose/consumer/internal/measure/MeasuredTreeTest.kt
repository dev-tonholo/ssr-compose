package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.MeasurableScreen
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.SlotHost
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.documentOf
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
    private var shownCompositions = 0

    @Composable
    private fun CountCard() {
        shownCompositions++
    }

    @Test
    fun `given two shown revisions, when MeasurableScreen recomposes, then MeasuredTree is the same object`() {
        // Arrange
        val observedHosts = mutableListOf<SlotHost>()
        val bindings = ComponentBindings {
            bind(CARD) { scope ->
                observedHosts += scope.slots.host
                scope.text(name = TITLE)
            }
        }
        val fonts = DocumentFonts { null }
        var shown by mutableStateOf(
            value = SessionState.Showing(revision = FIRST_REVISION, document = documentOf(cardNode(text = FIRST_TEXT))),
        )

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                        MeasurableScreen(
                            shown = shown,
                            hasPending = false,
                            bindings = bindings,
                            fonts = fonts,
                        )
                    }
                }
            },
            interact = { recompose ->
                shown = SessionState.Showing(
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
        shownCompositions = 0
        val bindings = ComponentBindings {
            bind(CARD) { CountCard() }
            bind(BADGE) {}
        }
        val shown = SessionState.Showing(revision = FIRST_REVISION, document = documentOf(cardNode(text = FIRST_TEXT)))
        val fonts = DocumentFonts { null }
        var pending by mutableStateOf<PendingDocument?>(value = null)

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                        MeasurableScreen(
                            shown = shown,
                            hasPending = pending != null,
                            bindings = bindings,
                            fonts = fonts,
                        )
                        pending?.let { current ->
                            MeasuringDocument(
                                pending = current,
                                bindings = bindings,
                                fonts = fonts,
                            )
                        }
                    }
                }
            },
            interact = { recompose ->
                for (revision in PENDING_START_REVISION..PENDING_END_REVISION) {
                    pending = PendingDocument(
                        revision = revision,
                        document = documentOf(componentNode(id = BADGE_ID, name = BADGE)),
                    )
                    recompose()
                }
            },
        )

        // Assert
        assertEquals(expected = EXPECTED_ONE_COMPOSITION, actual = shownCompositions)
    }
}
