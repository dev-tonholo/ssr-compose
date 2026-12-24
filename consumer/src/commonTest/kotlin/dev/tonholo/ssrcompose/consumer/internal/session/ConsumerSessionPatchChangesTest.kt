@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

private const val SECOND_DECLINED_REVISION = 45L
private const val LAST_PATCH_REVISION = 46L
private val WITHOUT_COMPONENT = documentOf(text(value = "Declined"))
private val WITH_EXTRA = documentOf(text(value = "Declined"), COMPONENT_NODE, EXTRA_COMPONENT_NODE)

class ConsumerSessionPatchChangesTest {
    @Test
    fun `given a declined screen without a component, when a patch is shown, then the component is not left`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            harness.decline(document = WITHOUT_COMPONENT, revision = DECLINED_REVISION)

            // Act
            harness.deliverPatch()

            // Assert
            assertEquals(expected = emptySet(), actual = harness.showing().changes.leftComponentIds)
        }

    @Test
    fun `given a declined screen without a component, when a pending patch is confirmed, then it is not left`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            harness.decline(document = WITHOUT_COMPONENT, revision = DECLINED_REVISION)
            harness.deliverPatch(pending = true)

            // Act
            harness.session.confirmPending(revision = PATCH_REVISION)

            // Assert
            assertEquals(expected = PATCH_REVISION, actual = harness.showing().revision)
            assertEquals(expected = emptySet(), actual = harness.showing().changes.leftComponentIds)
        }

    @Test
    fun `given two declined screens, when a patch is shown, then a component only the first had is left`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            harness.decline(document = WITH_EXTRA, revision = DECLINED_REVISION)
            harness.decline(document = BASE_DOCUMENT, revision = SECOND_DECLINED_REVISION)

            // Act
            harness.deliverPatch(revision = LAST_PATCH_REVISION)

            // Assert
            assertEquals(expected = setOf(EXTRA_COMPONENT_ID), actual = harness.showing().changes.leftComponentIds)
        }

    @Test
    fun `given one declined screen, when a patch is shown, then a component only it had is left`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.showBase()
        harness.decline(document = WITH_EXTRA, revision = DECLINED_REVISION)

        // Act
        harness.deliverPatch()

        // Assert
        assertEquals(expected = setOf(EXTRA_COMPONENT_ID), actual = harness.showing().changes.leftComponentIds)
    }

    @Test
    fun `given one declined screen, when a pending patch is confirmed, then a component only it had is left`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            harness.decline(document = WITH_EXTRA, revision = DECLINED_REVISION)
            harness.deliverPatch(pending = true)

            // Act
            harness.session.confirmPending(revision = PATCH_REVISION)

            // Assert
            assertEquals(expected = PATCH_REVISION, actual = harness.showing().revision)
            assertEquals(expected = setOf(EXTRA_COMPONENT_ID), actual = harness.showing().changes.leftComponentIds)
        }

    @Test
    fun `given a pending patch that changes a component, when held aside, then it is in the changed ids`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.showBase()
            val changed = DocumentPatch(nodes = listOf(componentNode(id = COMPONENT_ID, name = OTHER_COMPONENT)))

            // Act
            harness.deliverPatch(content = changed, pending = true)

            // Assert
            val pending = assertNotNull(actual = harness.session.pendingDocument.value)
            assertEquals(expected = setOf(COMPONENT_ID), actual = pending.changedIds)
        }
}

private fun Harness.decline(document: ScreenDocument, revision: Long) {
    deliverScreen(document = document, revision = revision, pending = true)
    handle(revision = revision, shown = false)
}
