@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

private const val FIVE_MIB = 5 * 1024 * 1024
private const val LAST_PATCH_REVISION = 45L
private val LONG_PATCH = textPatch(value = "a".repeat(n = FIVE_MIB))
private val OTHER_LONG_PATCH = textPatch(value = "b".repeat(n = FIVE_MIB))

class ConsumerSessionPatchSizeTest {
    @Test
    fun `given a patch of 5 MiB shown, when another of 5 MiB arrives, then PatchNotApplied is sent`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        harness.deliverPatch(content = LONG_PATCH)
        harness.handle(revision = PATCH_REVISION, shown = true)

        // Act
        harness.deliverPatch(revision = NEXT_PATCH_REVISION, base = PATCH_REVISION, content = OTHER_LONG_PATCH)

        // Assert
        assertEquals(expected = PATCH_REVISION, actual = harness.showing().revision)
        assertEquals(
            expected = listOf(ConsumerMessage.PatchNotApplied(revision = NEXT_PATCH_REVISION)),
            actual = harness.refusals(),
        )
    }

    @Test
    fun `given a patch of 5 MiB declined, when another of 5 MiB arrives, then it is held aside`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        harness.deliverPatch(content = LONG_PATCH, pending = true)
        harness.handle(revision = PATCH_REVISION, shown = false)

        // Act
        harness.deliverPatch(revision = NEXT_PATCH_REVISION, content = OTHER_LONG_PATCH, pending = true)

        // Assert
        val pending = assertNotNull(actual = harness.session.pendingDocument.value)
        assertEquals(expected = NEXT_PATCH_REVISION, actual = pending.revision)
        assertEquals(expected = emptyList(), actual = harness.refusals())
    }

    @Test
    fun `given a patch of 5 MiB shown and a small Screen declined, when 5 MiB more arrive, then it is refused`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            harness.deliverPatch(content = LONG_PATCH)
            harness.handle(revision = PATCH_REVISION, shown = true)
            harness.deliverScreen(document = BASE_DOCUMENT, revision = NEXT_PATCH_REVISION, pending = true)
            harness.handle(revision = NEXT_PATCH_REVISION, shown = false)

            // Act
            harness.deliverPatch(revision = LAST_PATCH_REVISION, base = PATCH_REVISION, content = OTHER_LONG_PATCH)

            // Assert
            assertEquals(
                expected = listOf(ConsumerMessage.PatchNotApplied(revision = LAST_PATCH_REVISION)),
                actual = harness.refusals(),
            )
        }
}
