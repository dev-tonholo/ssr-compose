@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val OTHER_BASE_REVISION = 40L
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 40f, height = 40f)

class ConsumerSessionPatchOrderTest {
    @Test
    fun `given a shown screen not handled yet, when a patch from it arrives, then it waits`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.deliverScreen(document = BASE_DOCUMENT, revision = BASE_REVISION)

        // Act
        harness.offerPatch()
        runCurrent()
        val shownWhileUnhandled = harness.showing().revision
        harness.handle(revision = BASE_REVISION, shown = true)

        // Assert
        assertEquals(expected = BASE_REVISION, actual = shownWhileUnhandled)
        assertEquals(expected = PATCH_REVISION, actual = harness.showing().revision)
    }

    @Test
    fun `given a shown patch not handled yet, when the next patch arrives, then it waits`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        harness.offerPatch()
        runCurrent()

        // Act
        harness.offerPatch(revision = NEXT_PATCH_REVISION, base = PATCH_REVISION)
        runCurrent()
        val shownWhileUnhandled = harness.showing().revision
        harness.handle(revision = PATCH_REVISION, shown = true)

        // Assert
        assertEquals(expected = PATCH_REVISION, actual = shownWhileUnhandled)
        assertEquals(expected = NEXT_PATCH_REVISION, actual = harness.showing().revision)
    }

    @Test
    fun `given PatchNotApplied waiting behind a held send, when the app retries, then it is not sent`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        val harness = acceptedHarness()
        harness.showBase()
        harness.connection.beforeSend = { release.await() }
        harness.report(revision = BASE_REVISION, MEASUREMENT)
        harness.deliverPatch(base = OTHER_BASE_REVISION)
        harness.deliverUnavailable()

        // Act
        harness.session.retry()
        runCurrent()
        release.complete(value = Unit)
        runCurrent()

        // Assert
        assertEquals(expected = emptyList(), actual = harness.refusals())
    }

    @Test
    fun `given a refusal and an acknowledgement waiting, when the connection frees, then PatchNotApplied goes first`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = acceptedHarness()
            harness.showBase()
            harness.connection.beforeSend = { release.await() }
            harness.report(revision = BASE_REVISION, MEASUREMENT)
            harness.deliverScreen(document = BASE_DOCUMENT, revision = DECLINED_REVISION)
            harness.offerPatch(base = OTHER_BASE_REVISION)
            harness.handle(revision = DECLINED_REVISION, shown = true)

            // Act
            release.complete(value = Unit)
            runCurrent()

            // Assert
            assertEquals(
                expected = listOf(
                    ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION),
                    ConsumerMessage.ScreenApplied(revision = DECLINED_REVISION, shown = true),
                ),
                actual = harness.connection.messagesAfterIntroduction().takeLast(n = 2),
            )
        }
}
