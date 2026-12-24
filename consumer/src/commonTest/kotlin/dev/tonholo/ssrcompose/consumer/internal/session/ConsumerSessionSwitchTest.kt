@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.testing.ROOT_ID
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.switcherNode
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.Splice
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SWITCHER = 10
private const val OUTER_SWITCHER = 20
private const val MANY_SWITCHERS = 100
private const val FIRST_OF_MANY = 100

private fun switcher(id: Int) = switcherNode(
    id = id,
    shown = textNode(id = id * 1000 + 1, family = null),
    hidden = textNode(id = id * 1000 + 2, family = null),
)

private val SWITCHER_NODE = switcher(id = SWITCHER)
private val WITH_SWITCHER = documentOf(SWITCHER_NODE)
private val WITHOUT_SWITCHER = documentOf(textNode(id = 30, family = null))
private val WITH_HIDDEN_SWITCHER = documentOf(
    switcherNode(id = OUTER_SWITCHER, shown = textNode(id = 31, family = null), hidden = SWITCHER_NODE),
)

class ConsumerSessionSwitchTest {
    @Test
    fun `given a shown switcher, when a variant is chosen, then Switched is sent`() = runTest {
        // Arrange
        val harness = showing(document = WITH_SWITCHER)

        // Act
        harness.choose(variant = 1)

        // Assert
        assertEquals(expected = listOf(switched(variant = 1)), actual = harness.switchesSent())
    }

    @Test
    fun `given a stuck send, when one switcher changes twice, then the last value is sent after it`() = runTest {
        // Arrange
        val harness = showing(document = WITH_SWITCHER)
        val released = harness.holdSends()
        harness.choose(variant = 1)

        // Act
        harness.choose(variant = 0)
        harness.choose(variant = 1)
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val expected = listOf(switched(variant = 1), switched(variant = 1))
        assertEquals(expected = expected, actual = harness.switchesSent())
    }

    @Test
    fun `given a stuck send, when 100 switchers change, then all 100 are sent`() = runTest {
        // Arrange
        val switchers = List(size = MANY_SWITCHERS) { index -> FIRST_OF_MANY + index }
        val harness = showing(document = documentOf(*switchers.map(::switcher).toTypedArray()))
        val released = harness.holdSends()

        // Act
        switchers.forEach { id -> harness.choose(variant = 1, switcher = id) }
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val expected = switchers.map { id -> switched(variant = 1, switcher = id) }
        assertEquals(expected = expected, actual = harness.switchesSent())
    }

    @Test
    fun `given a screen with a problem, when a choice is made, then nothing is sent`() = runTest {
        // Arrange
        val harness = showing(document = WITH_SWITCHER)
        harness.deliverUnavailable()

        // Act
        harness.choose(variant = 1)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.switchesSent())
    }

    @Test
    fun `given a choice, when the app is introduced again, then the new screen shows its own selected`() = runTest {
        // Arrange
        val second = FakeConnection()
        val harness = harnessWithTwoConnections(second = second)
        harness.choose(variant = 1)

        // Act
        harness.introduceAgain(on = second)

        // Assert
        assertEquals(expected = 0, actual = harness.session.switches.choices.variantOf(node = SWITCHER_NODE))
    }

    @Test
    fun `given a waiting choice, when the app is introduced again, then it is not sent`() = runTest {
        // Arrange
        val second = FakeConnection()
        val harness = harnessWithTwoConnections(second = second)
        harness.holdSends()
        harness.choose(variant = 1)
        harness.choose(variant = 0)

        // Act
        harness.introduceAgain(on = second)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.switchesSent(on = second))
    }

    @Test
    fun `given a waiting choice, when retried in the same conversation, then only the new screen counts`() = runTest {
        // Arrange
        val harness = showing(document = documentOf(SWITCHER_NODE, switcher(id = OUTER_SWITCHER)))
        val released = harness.holdSends()
        harness.choose(variant = 1, switcher = OUTER_SWITCHER)
        harness.choose(variant = 1)
        harness.deliverUnavailable()

        // Act
        harness.session.retry()
        runCurrent()
        released.complete(value = Unit)
        runCurrent()
        harness.deliverScreen(document = WITH_SWITCHER, revision = 2L)

        // Assert
        val expected = listOf(switched(variant = 1, switcher = OUTER_SWITCHER)) to 0
        val shownVariant = harness.session.switches.choices.variantOf(node = SWITCHER_NODE)
        assertEquals(expected = expected, actual = harness.switchesSent() to shownVariant)
    }

    @Test
    fun `given a choice, when a shown document no longer has the switcher, then it is forgotten`() = runTest {
        // Arrange
        val harness = showing(document = WITH_SWITCHER)
        harness.choose(variant = 1)

        // Act
        harness.deliverScreen(document = WITHOUT_SWITCHER, revision = 2L)

        // Assert
        assertEquals(expected = 0, actual = harness.session.switches.choices.variantOf(node = SWITCHER_NODE))
    }

    @Test
    fun `given a choice, when a confirmed document lacks the switcher, then it is forgotten`() = runTest {
        // Arrange
        val harness = showing(document = WITH_SWITCHER)
        harness.choose(variant = 1)
        harness.deliverScreen(document = WITHOUT_SWITCHER, revision = 2L, pending = true)

        // Act
        harness.session.confirmPending(revision = 2L)
        runCurrent()

        // Assert
        assertEquals(expected = 0, actual = harness.session.switches.choices.variantOf(node = SWITCHER_NODE))
    }

    @Test
    fun `given a choice, when a pending document lacks the switcher, then the shown one keeps the choice`() = runTest {
        // Arrange
        val harness = showing(document = WITH_SWITCHER)
        harness.choose(variant = 1)

        // Act
        harness.deliverScreen(document = WITHOUT_SWITCHER, revision = 2L, pending = true)

        // Assert
        assertEquals(expected = 1, actual = harness.session.switches.choices.variantOf(node = SWITCHER_NODE))
    }

    @Test
    fun `given a choice, when the next document holds the switcher in a hidden variant, then it is kept`() = runTest {
        // Arrange
        val harness = showing(document = WITH_SWITCHER)
        harness.choose(variant = 1)

        // Act
        harness.deliverScreen(document = WITH_HIDDEN_SWITCHER, revision = 2L)

        // Assert
        assertEquals(expected = 1, actual = harness.session.switches.choices.variantOf(node = SWITCHER_NODE))
    }

    @Test
    fun `given a waiting choice, when a shown document no longer has the switcher, then it is not sent`() = runTest {
        // Arrange
        val harness = showing(document = documentOf(SWITCHER_NODE, switcher(id = OUTER_SWITCHER)))
        val released = harness.holdSends()
        harness.choose(variant = 1, switcher = OUTER_SWITCHER)
        harness.choose(variant = 1)

        // Act
        harness.deliverScreen(document = documentOf(switcher(id = OUTER_SWITCHER)), revision = 2L)
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val expected = listOf(switched(variant = 1, switcher = OUTER_SWITCHER))
        assertEquals(expected = expected, actual = harness.switchesSent())
    }

    @Test
    fun `given a waiting choice, when a problem replaces the screen, then it is still sent`() = runTest {
        // Arrange
        val harness = showing(document = documentOf(SWITCHER_NODE, switcher(id = OUTER_SWITCHER)))
        val released = harness.holdSends()
        harness.choose(variant = 1, switcher = OUTER_SWITCHER)
        harness.choose(variant = 1)

        // Act
        harness.deliverUnavailable()
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val expected = listOf(switched(variant = 1, switcher = OUTER_SWITCHER), switched(variant = 1))
        assertEquals(expected = expected, actual = harness.switchesSent())
    }

    @Test
    fun `given a chosen variant, when a patch updates it, then the choice and index stay and no switch leaves`() =
        runTest {
            // Arrange
            val harness = showing(document = WITH_SWITCHER)
            harness.choose(variant = 1)
            val updatedText = textNode(id = SWITCHER * 1000 + 2, family = null, text = "Updated B")
            val whole = documentOf(
                switcherNode(
                    id = SWITCHER,
                    shown = textNode(id = SWITCHER * 1000 + 1, family = null),
                    hidden = updatedText,
                ),
            )
            val expectedIndex = DocumentReconciler.reconcile(
                held = harness.session.shownDocument,
                received = whole,
                density = 1f,
            ).applied.switchers

            // Act
            harness.deliverPatch(revision = 2L, base = 1L, content = DocumentPatch(nodes = listOf(updatedText)))

            // Assert
            val shown = requireNotNull(harness.session.shownDocument)
            val shownText = (shown.nodesById[updatedText.id] as DocumentNode.Text).text
            assertEquals(expected = 1, actual = harness.session.switches.choices.variantOf(node = SWITCHER_NODE))
            assertEquals(expected = "Updated B", actual = shownText)
            assertEquals(expected = expectedIndex?.switcherIds, actual = shown.switchers?.switcherIds)
            assertEquals(expected = expectedIndex?.raisableIds, actual = shown.switchers?.raisableIds)
            assertEquals(expected = listOf(switched(variant = 1)), actual = harness.switchesSent())
        }

    @Test
    fun `given a patch replaces a switcher with another, when applied, then old is forgotten and new uses server`() =
        runTest {
            // Arrange
            val harness = showing(document = WITH_SWITCHER)
            harness.choose(variant = 1)
            val replacement = switcher(id = OUTER_SWITCHER)
            val patch = DocumentPatch(
                lists = listOf(
                    ChildListPatch(
                        parent = ROOT_ID,
                        splices = listOf(Splice(at = 0, remove = 1, insert = listOf(replacement))),
                    ),
                ),
            )

            // Act
            harness.deliverPatch(revision = 2L, base = 1L, content = patch)

            // Assert
            assertEquals(expected = 0, actual = harness.session.switches.choices.variantOf(node = SWITCHER_NODE))
            assertEquals(expected = 0, actual = harness.session.switches.choices.variantOf(node = replacement))
        }
}

private fun TestScope.showing(document: ScreenDocument): Harness =
    acceptedHarness().also { harness -> harness.deliverScreen(document = document, revision = 1L) }

private fun TestScope.harnessWithTwoConnections(second: FakeConnection): Harness {
    val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
    harness.start()
    runCurrent()
    harness.accept()
    harness.deliverScreen(document = WITH_SWITCHER, revision = 1L)
    return harness
}

private fun Harness.introduceAgain(on: FakeConnection) {
    connection.end()
    scope.runCurrent()
    session.retry()
    scope.runCurrent()
    on.deliver(message = ACCEPTED)
    scope.runCurrent()
    deliverScreen(document = WITH_SWITCHER, revision = 1L, on = on)
}

private fun Harness.holdSends(): CompletableDeferred<Unit> {
    val released = CompletableDeferred<Unit>()
    connection.beforeSend = { released.await() }
    return released
}

private fun Harness.choose(variant: Int, switcher: Int = SWITCHER) {
    session.switches.choices.choose(switcher = switcher, variant = variant)
    session.switched(switcher = switcher, variant = variant)
    scope.runCurrent()
}

private fun Harness.switchesSent(on: FakeConnection = connection): List<ConsumerMessage.Switched> =
    on.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.Switched>()

private fun switched(variant: Int, switcher: Int = SWITCHER) =
    ConsumerMessage.Switched(switcher = switcher, variant = variant)
