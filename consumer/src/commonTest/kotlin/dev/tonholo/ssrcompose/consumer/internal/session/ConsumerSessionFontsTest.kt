@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.switcherNode
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.consumer.testing.withSlot
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val BRAND = "brand"
private const val UNKNOWN = "unknown"
private const val MISMATCHED_REVISION = 1L
private const val NEXT_REVISION = 2L
private const val NODE_ID = 2
private const val FIRST_CHILD_ID = 3
private const val SECOND_CHILD_ID = 4
private val VERSION = FontBundleVersion(value = "1")
private val UNKNOWN_DOCUMENT = documentOf(textNode(id = NODE_ID, family = UNKNOWN))
private val KNOWN_DOCUMENT = documentOf(textNode(id = NODE_ID, family = BRAND))

class ConsumerSessionFontsTest {
    @Test
    fun `given an unknown family, when a screen arrives, then the problem is Mismatch with that name`() = runTest {
        // Arrange
        val harness = harnessWithBrand()

        // Act
        harness.deliverScreen(document = UNKNOWN_DOCUMENT, revision = MISMATCHED_REVISION, fontVersion = VERSION)

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = UNKNOWN), actual = harness.problem())
    }

    @Test
    fun `given an unknown family in an unselected variant, when a screen arrives, then it is a mismatch`() = runTest {
        // Arrange
        val harness = harnessWithBrand()
        val switcher = switcherNode(
            id = NODE_ID,
            shown = textNode(id = FIRST_CHILD_ID, family = BRAND),
            hidden = textNode(id = SECOND_CHILD_ID, family = UNKNOWN),
        )

        // Act
        harness.deliverScreen(document = documentOf(switcher), fontVersion = VERSION)

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = UNKNOWN), actual = harness.problem())
    }

    @Test
    fun `given an unknown family in a slot, when a screen arrives, then it is a mismatch`() = runTest {
        // Arrange
        val harness = harnessWithBrand()
        val panel = componentNode(id = NODE_ID, name = COMPONENT)
            .withSlot(textNode(id = FIRST_CHILD_ID, family = UNKNOWN))

        // Act
        harness.deliverScreen(document = documentOf(panel), fontVersion = VERSION)

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = UNKNOWN), actual = harness.problem())
    }

    @Test
    fun `given a mismatch, when it replaces the screen, then ScreenApplied with shown false is sent once`() = runTest {
        // Arrange
        val harness = harnessWithBrand()

        // Act
        harness.deliverScreen(document = UNKNOWN_DOCUMENT, revision = MISMATCHED_REVISION, fontVersion = VERSION)
        harness.handle(revision = MISMATCHED_REVISION, shown = true)

        // Assert
        val expected = listOf(ConsumerMessage.ScreenApplied(revision = MISMATCHED_REVISION, shown = false))
        val sent = harness.connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()
        assertEquals(expected = expected, actual = sent)
    }

    @Test
    fun `given an unknown family, when a pending screen arrives, then the problem is Mismatch`() = runTest {
        // Arrange
        val harness = harnessWithBrand()

        // Act
        harness.deliverScreen(document = UNKNOWN_DOCUMENT, pending = true, fontVersion = VERSION)

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = UNKNOWN), actual = harness.problem())
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a mismatch for a family, when the next screen names known families, then it is shown`() = runTest {
        // Arrange
        val harness = harnessWithBrand()
        harness.deliverScreen(document = UNKNOWN_DOCUMENT, revision = MISMATCHED_REVISION, fontVersion = VERSION)

        // Act
        harness.deliverScreen(document = KNOWN_DOCUMENT, revision = NEXT_REVISION, fontVersion = VERSION)

        // Assert
        assertEquals(expected = KNOWN_DOCUMENT, actual = harness.showing().document)
    }

    @Test
    fun `given a mismatch for a family, when new fonts have it, then the next screen is shown`() = runTest {
        // Arrange
        var families by mutableStateOf(value = persistentMapOf<String, FontFamily>(BRAND to FontFamily.Serif))
        val harness = acceptedHarness(fonts = { AppFonts(version = VERSION, families = families) })
        harness.deliverScreen(document = UNKNOWN_DOCUMENT, revision = MISMATCHED_REVISION, fontVersion = VERSION)

        // Act
        families = families.putting(UNKNOWN, FontFamily.Monospace)
        Snapshot.sendApplyNotifications()
        runCurrent()
        harness.deliverScreen(document = UNKNOWN_DOCUMENT, revision = NEXT_REVISION, fontVersion = VERSION)

        // Assert
        assertEquals(expected = UNKNOWN_DOCUMENT, actual = harness.showing().document)
    }

    @Test
    fun `given a held decoding context, when a screen is decoded, then fonts is not read inside it`() = runTest {
        // Arrange
        val decoding = HeldDispatcher()
        var fontReads = 0
        val harness = Harness(scope = this, decodingContext = decoding, fonts = { null.also { fontReads++ } })
        harness.start()
        runCurrent()
        harness.accept()
        decoding.hold()
        harness.deliverScreen()
        val readsBefore = fontReads

        // Act
        decoding.releaseNext()
        runCurrent()

        // Assert
        assertEquals(expected = readsBefore, actual = fontReads)
    }
}

private fun TestScope.harnessWithBrand(): Harness {
    val fonts = AppFonts(
        version = VERSION,
        families = persistentMapOf(BRAND to FontFamily.Serif),
    )
    val harness = Harness(scope = this, fonts = { fonts })
    harness.start()
    runCurrent()
    harness.accept()
    return harness
}
