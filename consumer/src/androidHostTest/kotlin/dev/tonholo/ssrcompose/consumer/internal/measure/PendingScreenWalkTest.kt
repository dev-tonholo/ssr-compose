@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.NoopApplier
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeOnce
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.unhosted
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val CARD_ID = 2
private const val BADGE_ID = 3
private const val BADGE_NAME = "Badge"
private const val FIRST_REVISION = 1L
private const val NEXT_REVISION = 2L
private const val CARD_WIDTH = 80f
private const val CARD_HEIGHT = 40f
private const val UNIT_DENSITY = 1f

class PendingScreenWalkTest {
    @Test
    fun `given a pending document with one changed node, when composed, then its child lists are not walked`() {
        // Arrange
        val card = componentNode(id = CARD_ID, name = "Card").copy(width = CARD_WIDTH, height = CARD_HEIGHT)
        val badge = componentNode(id = BADGE_ID, name = BADGE_NAME)
        val first = shownFrame(revision = FIRST_REVISION, document = documentOf(card, badge))
        val children = FakePendingCountingChildren(children = listOf(card.copy(width = CARD_HEIGHT), badge))
        val reconciled = DocumentReconciler.reconcile(
            held = first.applied,
            received = first.document.copy(root = first.document.root.copy(children = children)),
            density = UNIT_DENSITY,
            pending = true,
        )
        val pending = PendingDocument(
            revision = NEXT_REVISION,
            applied = reconciled.applied,
            changes = reconciled.changes,
            confirmed = checkNotNull(reconciled.confirmed),
            builtBytes = BuiltBytes(screen = 0),
            changedIds = reconciled.applied.componentIdsDifferingFrom(shown = first.applied),
        )
        val readsBeforeCompose = children.reads

        // Act
        composeOnce {
            InHeadlessUi {
                CompositionLocalProvider(LocalDensity provides Density(density = UNIT_DENSITY)) {
                    ScreenContent(
                        shown = first,
                        pending = pending,
                        components = AppComponents(bindings = ComponentBindings {}, fonts = DocumentFonts { null }),
                        reports = ScreenReports(),
                        offScreen = unhosted(pending = pending),
                    )
                }
            }
        }

        // Assert
        assertEquals(expected = readsBeforeCompose, actual = children.reads)
    }

    @Test
    fun `given a pending document with a missing binding, when effects run, then mismatch reports without walking`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val recomposer = Recomposer(effectCoroutineContext = coroutineContext + clock)
            val recomposing = launch(context = clock) { recomposer.runRecomposeAndApplyChanges() }
            val composition = Composition(applier = NoopApplier(), parent = recomposer)
            val missing = componentNode(id = BADGE_ID, name = BADGE_NAME).copy(measured = false)
            val children = FakePendingCountingChildren(children = listOf(missing))
            val reconciled = DocumentReconciler.reconcile(
                held = null,
                received = documentOf().let { doc -> doc.copy(root = doc.root.copy(children = children)) },
                density = UNIT_DENSITY,
                pending = true,
            )
            val pending = PendingDocument(
                revision = NEXT_REVISION,
                applied = reconciled.applied,
                changes = reconciled.changes,
                confirmed = checkNotNull(reconciled.confirmed),
                builtBytes = BuiltBytes(screen = 0),
                changedIds = reconciled.applied.componentIdsDifferingFrom(shown = null),
            )
            val mismatches = mutableListOf<Pair<Long, String>>()
            val readsBeforeCompose = children.reads
            try {
                // Act
                composition.setContent {
                    InHeadlessUi {
                        CompositionLocalProvider(LocalDensity provides Density(density = UNIT_DENSITY)) {
                            ScreenContent(
                                shown = null,
                                pending = pending,
                                components = AppComponents(
                                    bindings = ComponentBindings {},
                                    fonts = DocumentFonts { null },
                                ),
                                reports = ScreenReports(
                                    onMismatch = { revision, name -> mismatches += revision to name },
                                ),
                                offScreen = unhosted(pending = pending),
                            )
                        }
                    }
                }
                runCurrent()
                clock.sendFrame(timeNanos = 0L)
                runCurrent()

                // Assert
                assertEquals(expected = listOf(NEXT_REVISION to BADGE_NAME), actual = mismatches)
                assertEquals(expected = readsBeforeCompose, actual = children.reads)
            } finally {
                composition.dispose()
                recomposer.cancel()
                recomposing.cancel()
            }
        }
}

private class FakePendingCountingChildren(private val children: List<DocumentNode>) : AbstractList<DocumentNode>() {
    var reads = 0
        private set

    override val size: Int get() = children.size

    override fun get(index: Int): DocumentNode {
        reads++
        return children[index]
    }
}
