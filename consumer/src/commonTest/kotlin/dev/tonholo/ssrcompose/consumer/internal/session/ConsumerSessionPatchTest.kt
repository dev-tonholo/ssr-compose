@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val UNKNOWN_ID = 99
private const val UNHOLDABLE_HEIGHT_DP = 200_000f
private const val MISSING_FAMILY = "Missing"
private const val MEASURED_SIDE = 40f

class ConsumerSessionPatchTest {
    @Test
    fun `given a shown revision, when a patch names it, then the patched screen is shown`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        val component = harness.showing().applied.componentsById.getValue(key = COMPONENT_ID)
        val declined = documentOf(text(value = "Declined"), EXTRA_COMPONENT_NODE)
        harness.deliverScreen(document = declined, revision = DECLINED_REVISION, pending = true)
        harness.handle(revision = DECLINED_REVISION, shown = false)

        // Act
        harness.deliverPatch()

        // Assert
        val shown = harness.showing()
        assertEquals(expected = PATCH_REVISION, actual = shown.revision)
        assertEquals(expected = documentOf(text(value = "After"), COMPONENT_NODE), actual = shown.document)
        assertSame(expected = component, actual = shown.applied.componentsById.getValue(key = COMPONENT_ID))
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a problem on screen, when a patch arrives, then PatchNotApplied is sent and the problem stays`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            harness.deliverUnavailable()
            val problem = harness.problem()

            // Act
            harness.deliverPatch()

            // Assert
            assertEquals(expected = problem, actual = harness.problem())
            assertEquals(
                expected = listOf(ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION)),
                actual = harness.refusals(),
            )
        }

    @Test
    fun `given another shown revision, when a patch arrives, then PatchNotApplied is sent`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()

        // Act
        harness.deliverPatch(revision = NEXT_PATCH_REVISION, base = DECLINED_REVISION)

        // Assert
        assertEquals(expected = BASE_REVISION, actual = harness.showing().revision)
        assertEquals(expected = BASE_DOCUMENT, actual = harness.showing().document)
        assertEquals(
            expected = listOf(ConsumerMessage.PatchNotApplied(revision = NEXT_PATCH_REVISION)),
            actual = harness.refusals(),
        )
    }

    @Test
    fun `given a patch that does not fit, when the whole screen follows, then it is shown and answered once`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            val unfit = DocumentPatch(nodes = listOf(text(value = "After").copy(id = UNKNOWN_ID)))
            harness.deliverPatch(content = unfit)
            val whole = documentOf(text(value = "After"), COMPONENT_NODE)

            // Act
            harness.deliverScreen(document = whole, revision = PATCH_REVISION)
            val shownBeforeItsAnswer = harness.showing().revision
            harness.handle(revision = PATCH_REVISION, shown = true)

            // Assert
            assertEquals(expected = PATCH_REVISION, actual = shownBeforeItsAnswer)
            assertEquals(expected = whole, actual = harness.showing().document)
            assertEquals(
                expected = listOf(ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION)),
                actual = harness.refusals(),
            )
            assertEquals(
                expected = listOf(ConsumerMessage.ScreenApplied(revision = PATCH_REVISION, shown = true)),
                actual = harness.screenAnswers().filter { answer -> answer.revision == PATCH_REVISION },
            )
        }

    @Test
    fun `given a problem while a patch is applied, when it is ready, then it is not shown`() = runTest {
        // Arrange
        val decoding = HeldDispatcher()
        val harness = Harness(scope = this, decodingContext = decoding)
        harness.start()
        runCurrent()
        harness.accept()
        harness.showBase()
        decoding.hold()
        harness.deliverPatch()
        decoding.releaseNext()

        // Act
        harness.session.reportMismatch(revision = BASE_REVISION, component = COMPONENT)
        decoding.release()
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem())
        assertEquals(
            expected = listOf(ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION)),
            actual = harness.refusals(),
        )
    }

    @Test
    fun `given a pending patch, when confirmed, then it is shown with every component measured and answered`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            val asking = DocumentPatch(nodes = listOf(COMPONENT_NODE.copy(measured = false)))
            harness.deliverPatch(content = asking, pending = true)
            assertEquals(
                expected = PATCH_REVISION,
                actual = assertNotNull(actual = harness.session.pendingDocument.value).revision,
            )

            // Act
            harness.session.confirmPending(revision = PATCH_REVISION)
            harness.handle(revision = PATCH_REVISION, shown = true)

            // Assert
            val shown = harness.showing()
            assertEquals(expected = PATCH_REVISION, actual = shown.revision)
            assertTrue(actual = shown.applied.componentsById.getValue(key = COMPONENT_ID).measured)
            assertTrue(actual = shown.applied.askedIds.isEmpty())
            assertEquals(
                expected = ConsumerMessage.ScreenApplied(revision = PATCH_REVISION, shown = true),
                actual = harness.screenAnswers().last(),
            )
        }

    @Test
    fun `given a retry, when a patch of the old opening arrives, then the loading state stays`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        harness.deliverUnavailable()
        harness.session.retry()
        runCurrent()

        // Act
        harness.deliverPatch()

        // Assert
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
        assertEquals(
            expected = listOf(ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION)),
            actual = harness.refusals(),
        )
    }

    @Test
    fun `given PatchNotApplied waiting, when the shown screen mismatches, then it is still sent`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        val harness = acceptedHarness()
        harness.showBase()
        harness.connection.beforeSend = { release.await() }
        val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_SIDE, height = MEASURED_SIDE)
        harness.report(revision = BASE_REVISION, measurement)
        harness.deliverPatch(base = DECLINED_REVISION)

        // Act
        harness.session.reportMismatch(revision = BASE_REVISION, component = COMPONENT)
        release.complete(value = Unit)
        runCurrent()

        // Assert
        assertEquals(
            expected = listOf(ConsumerMessage.PatchNotApplied(revision = PATCH_REVISION)),
            actual = harness.refusals(),
        )
    }

    @Test
    fun `given a patch Compose cannot measure, when it arrives, then it is unreadable and not refused`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        val unholdable = text(value = "After").copy(height = UNHOLDABLE_HEIGHT_DP)
        harness.deliverPatch(content = DocumentPatch(nodes = listOf(unholdable)))
        val shownRevision = (harness.session.state.value as? SessionState.Showing)?.revision

        // Act
        harness.session.reportUnreadable(revision = PATCH_REVISION)
        runCurrent()

        // Assert
        assertEquals(expected = PATCH_REVISION, actual = shownRevision)
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
        assertEquals(expected = emptyList(), actual = harness.refusals())
    }

    @Test
    fun `given a patch naming a font family the app lacks, when it arrives, then it is a mismatch`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        val plain = text(value = "After")
        val styled = plain.copy(style = plain.style.copy(family = MISSING_FAMILY))

        // Act
        harness.deliverPatch(content = DocumentPatch(nodes = listOf(styled)))

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = MISSING_FAMILY), actual = harness.problem())
    }
}
