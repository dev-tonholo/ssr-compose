@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val BRAND = "brand"
private const val ACCENT = "accent"
private const val NODE_ID = 2
private val FIRST = FontBundleVersion(value = "1")
private val SECOND = FontBundleVersion(value = "2")
private val NEVER_SENT = FontBundleVersion(value = "9")
private val FIRST_FONTS = AppFonts(version = FIRST, families = persistentMapOf(BRAND to FontFamily.Serif))
private val SECOND_FONTS = AppFonts(
    version = SECOND,
    families = persistentMapOf(BRAND to FontFamily.Monospace, ACCENT to FontFamily.Cursive),
)

class ConsumerSessionFontVersionTest {
    @Test
    fun `given app fonts, when the session starts, then the introduction names their version`() = runTest {
        // Arrange
        val app = FontsOfApp(initial = FIRST_FONTS)

        // Act
        val harness = acceptedHarness(fonts = app::fonts)

        // Assert
        assertEquals(expected = FIRST, actual = harness.connection.introduction().fontVersion)
    }

    @Test
    fun `given a change before the acceptance, when accepted, then it is sent`() = runTest {
        // Arrange
        val app = FontsOfApp(initial = FIRST_FONTS)
        val harness = Harness(scope = this, fonts = app::fonts)
        harness.start()
        runCurrent()

        // Act
        change(app = app, to = SECOND_FONTS)
        harness.accept()

        // Assert
        assertEquals(expected = listOf(SECOND), actual = harness.versionsSent())
    }

    @Test
    fun `given app fonts, when the app passes none, then a change to no version is sent`() = runTest {
        // Arrange
        val app = FontsOfApp(initial = FIRST_FONTS)
        val harness = acceptedHarness(fonts = app::fonts)

        // Act
        change(app = app, to = null)

        // Assert
        assertEquals(expected = listOf<FontBundleVersion?>(null), actual = harness.versionsSent())
    }

    @Test
    fun `given the same version, when its families change, then no change is sent`() = runTest {
        // Arrange
        val app = FontsOfApp(initial = FIRST_FONTS)
        val harness = acceptedHarness(fonts = app::fonts)

        // Act
        change(app = app, to = AppFonts(version = FIRST, families = SECOND_FONTS.families))

        // Assert
        assertEquals(expected = emptyList(), actual = harness.versionsSent())
    }

    @Test
    fun `given a version never sent, when a screen names it, then the answer is unreadable`() = runTest {
        // Arrange
        val harness = acceptedHarness(fonts = { FIRST_FONTS })

        // Act
        harness.deliverScreen(fontVersion = NEVER_SENT)

        // Assert
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
    }

    @Test
    fun `given a change still being sent, when a screen names its version, then the screen is shown`() = runTest {
        // Arrange
        val app = FontsOfApp(initial = FIRST_FONTS)
        val harness = acceptedHarness(fonts = app::fonts)
        val sent = CompletableDeferred<Unit>()
        harness.connection.beforeSend = { sent.await() }
        change(app = app, to = SECOND_FONTS)

        // Act
        harness.deliverScreen(fontVersion = SECOND)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.versionsSent())
        assertEquals(expected = SECOND_FONTS, actual = harness.showing().fonts)
    }

    @Test
    fun `given a version only the last conversation sent, when a screen names it, then it is unreadable`() = runTest {
        // Arrange
        val app = FontsOfApp(initial = FIRST_FONTS)
        val second = FakeConnection()
        val harness = Harness(
            scope = this,
            connections = mutableListOf(FakeConnection(), second),
            fonts = app::fonts,
        )
        harness.start()
        harness.accept()
        change(app = app, to = SECOND_FONTS)
        harness.connection.end()
        runCurrent()
        harness.session.retry()
        second.deliver(message = ACCEPTED)
        runCurrent()

        // Act
        harness.deliverScreen(fontVersion = FIRST, on = second)

        // Assert
        assertEquals(expected = SECOND, actual = second.introduction().fontVersion)
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
    }

    @Test
    fun `given a family of version 2 only, when a screen of version 1 names it, then it is a mismatch`() = runTest {
        // Arrange
        val app = FontsOfApp(initial = FIRST_FONTS)
        val harness = acceptedHarness(fonts = app::fonts)
        change(app = app, to = SECOND_FONTS)

        // Act
        harness.deliverScreen(document = documentOf(textNode(id = NODE_ID, family = ACCENT)), fontVersion = FIRST)

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = ACCENT), actual = harness.problem())
    }

    @Test
    fun `given app fonts, when a screen with no version names a family, then it is a mismatch`() = runTest {
        // Arrange
        val harness = acceptedHarness(fonts = { FIRST_FONTS })

        // Act
        harness.deliverScreen(document = documentOf(textNode(id = NODE_ID, family = BRAND)))

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = BRAND), actual = harness.problem())
    }
}

private class FontsOfApp(initial: AppFonts?) {
    var current: AppFonts? by mutableStateOf(value = initial)

    fun fonts(): AppFonts? = current
}

private fun TestScope.change(app: FontsOfApp, to: AppFonts?) {
    app.current = to
    Snapshot.sendApplyNotifications()
    runCurrent()
}

private fun Harness.versionsSent(): List<FontBundleVersion?> = connection.messagesAfterIntroduction()
    .filterIsInstance<ConsumerMessage.FontVersionChanged>()
    .map { message -> message.fontVersion }
