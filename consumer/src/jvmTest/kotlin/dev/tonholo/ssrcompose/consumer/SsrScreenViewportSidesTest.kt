package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.TestScope

private const val SIDE = ROOT_SIDE_DP
private val NO_WIDTH = 0.dp
private const val GIVEN_SIDE_DP = 300
private const val OVER_LIMIT_DP = 200_000
private const val CONNECTIONS_BEFORE_COLLAPSE = 1
private const val DOCUMENT_CASE = "document"
private const val PROBLEM_CASE = "problem"
private const val PROTOCOL_LIMIT_DP = 100_000f
private const val OLD_WINDOW_HEIGHT_PX = 500
private const val NEW_WINDOW_HEIGHT_PX = 600
private const val WIDE_WINDOW_WIDTH_PX = 700
private const val TALL_WINDOW_HEIGHT_PX = 650
private const val NOT_SAMPLED = -1
private val REPLACEMENT_CATALOG_VERSION = CatalogVersion(value = "4")
private val REPLACEMENT_APP = AppIdentity(version = "2.5.0", variant = "release", flavor = "play")

class SsrScreenViewportSidesTest {
    @Test
    fun `given an unbounded height, when the screen opens, then the height is the window's`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        val window = FakeWindowInfo(width = SIDE.toInt(), height = TALL_WINDOW_HEIGHT_PX)

        // Act
        val opened = openedViewports(screen = screen) {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                screen.Content(
                    modifier = Modifier.width(width = GIVEN_SIDE_DP.dp)
                        .verticalScroll(state = rememberScrollState()),
                )
            }
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = GIVEN_SIDE_DP.toFloat(), height = TALL_WINDOW_HEIGHT_PX.toFloat())),
            actual = opened,
        )
    }

    @Test
    fun `given an unbounded height, when the window changes before the answer, then the new height is sent`() {
        // Arrange
        val screen = ViewportScreenUnderTest(answered = false)
        val window = FakeWindowInfo(width = SIDE.toInt(), height = OLD_WINDOW_HEIGHT_PX)

        // Act
        runControlledScene(
            content = {
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    screen.Content(
                        modifier = Modifier.width(width = GIVEN_SIDE_DP.dp)
                            .verticalScroll(state = rememberScrollState()),
                    )
                }
            },
        ) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_ONLY)
            window.containerSize = IntSize(width = SIDE.toInt(), height = NEW_WINDOW_HEIGHT_PX)
            drawAndRun(scene = scene)
            screen.connection.deliver(message = ACCEPTED)
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
        }

        // Assert
        assertEquals(
            expected = listOf(
                Viewport(width = GIVEN_SIDE_DP.toFloat(), height = NEW_WINDOW_HEIGHT_PX.toFloat()),
            ),
            actual = screen.openedViewports(),
        )
    }

    @Test
    fun `given an unbounded width, when the screen opens, then the width is the window's`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        val window = FakeWindowInfo(width = WIDE_WINDOW_WIDTH_PX, height = SIDE.toInt())

        // Act
        val opened = openedViewports(screen = screen) {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                screen.Content(
                    modifier = Modifier.height(height = GIVEN_SIDE_DP.dp)
                        .horizontalScroll(state = rememberScrollState()),
                )
            }
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = WIDE_WINDOW_WIDTH_PX.toFloat(), height = GIVEN_SIDE_DP.toFloat())),
            actual = opened,
        )
    }

    @Test
    fun `given a height above the protocol limit, when the screen opens, then the height is capped`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen) {
            screen.Content(modifier = Modifier.requiredHeight(height = OVER_LIMIT_DP.dp))
        }

        // Assert
        assertEquals(expected = listOf(Viewport(width = SIDE, height = PROTOCOL_LIMIT_DP)), actual = opened)
    }

    @Test
    fun `given a width above the protocol limit, when the screen opens, then the width is capped`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen) {
            screen.Content(modifier = Modifier.requiredWidth(width = OVER_LIMIT_DP.dp))
        }

        // Assert
        assertEquals(expected = listOf(Viewport(width = PROTOCOL_LIMIT_DP, height = SIDE)), actual = opened)
    }

    @Test
    fun `given no width for the screen, when shown, then it does not connect`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var width by mutableStateOf(value = NO_WIDTH)
        var connectionsWithoutWidth = NOT_SAMPLED

        // Act
        runControlledScene(content = { screen.Content(modifier = Modifier.width(width = width)) }) { scene ->
            drawAndRun(scene = scene)
            connectionsWithoutWidth = screen.connectionsOpened
            width = GIVEN_SIDE_DP.dp
            check(awaitControlled(scene = scene) { screen.connectionsOpened > 0 }) {
                "The screen never connected once it had a width"
            }
        }

        // Assert
        assertEquals(expected = 0, actual = connectionsWithoutWidth)
    }

    @Test
    fun `given a collapsed parent that sizes the screen by its height, when shown, then it does not connect`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var parentHeight by mutableStateOf(value = 0.dp)
        var connectionsWhileCollapsed = NOT_SAMPLED

        // Act
        runControlledScene(
            content = {
                Box(modifier = Modifier.height(height = parentHeight)) {
                    screen.Content(modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min))
                }
            },
        ) { scene ->
            drawAndRun(scene = scene)
            connectionsWhileCollapsed = screen.connectionsOpened
            parentHeight = OLD_HEIGHT_DP.dp
            check(awaitControlled(scene = scene) { screen.connectionsOpened > 0 }) {
                "The screen never connected once its parent had a height"
            }
        }

        // Assert
        assertEquals(expected = 0, actual = connectionsWhileCollapsed)
    }

    @Test
    fun `given a minimum height screen, when a document or a problem shows, then the screen is as tall as it`() {
        // Arrange
        val expected = mapOf(DOCUMENT_CASE to DOCUMENT_HEIGHT_DP.toInt(), PROBLEM_CASE to 0)

        // Act
        val hostHeights = mapOf(
            DOCUMENT_CASE to ViewportScreenUnderTest().let { screen ->
                minHeightHostHeightAfter(screen = screen) { screen.deliverDocument(document = SHORT_DOCUMENT) }
            },
            PROBLEM_CASE to ViewportScreenUnderTest().let { screen ->
                minHeightHostHeightAfter(screen = screen) { scene -> showUnavailable(scene = scene, screen = screen) }
            },
        )

        // Assert
        assertEquals(expected = expected, actual = hostHeights)
    }

    @Test
    fun `given a new identity and no space in the same place, when space returns, then it opens with the new space`() {
        // Arrange
        val replacements = mapOf<String, ViewportScreenUnderTest.() -> Unit>(
            "screen" to { screenName = REPLACEMENT_SCREEN },
            "catalog version" to { catalogVersion = REPLACEMENT_CATALOG_VERSION },
            "app" to { app = REPLACEMENT_APP },
        )
        val expected = Replacement(
            connectionsWhileCollapsed = CONNECTIONS_BEFORE_COLLAPSE,
            opened = listOf(Viewport(width = SIDE, height = NEW_HEIGHT_DP.toFloat())),
        )

        // Act
        val replaced = replacements.mapValues { (_, replace) ->
            replacedWhileCollapsed(screen = ViewportScreenUnderTest(), replace = replace)
        }

        // Assert
        assertEquals(expected = replacements.mapValues { expected }, actual = replaced)
    }
}

private class FakeWindowInfo(width: Int, height: Int) : WindowInfo {
    override val isWindowFocused: Boolean = true
    override var containerSize: IntSize by mutableStateOf(value = IntSize(width = width, height = height))
}

private data class Replacement(val connectionsWhileCollapsed: Int, val opened: List<Viewport>)

private fun replacedWhileCollapsed(
    screen: ViewportScreenUnderTest,
    replace: ViewportScreenUnderTest.() -> Unit,
): Replacement {
    var height by mutableStateOf(value = OLD_HEIGHT_DP.dp)
    var connectionsWhileCollapsed = 0
    runControlledScene(content = { screen.Content(modifier = Modifier.height(height = height)) }) { scene ->
        awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
        Snapshot.withMutableSnapshot {
            screen.replace()
            height = 0.dp
        }
        drawAndRun(scene = scene)
        connectionsWhileCollapsed = screen.connectionsOpened
        height = NEW_HEIGHT_DP.dp
        check(awaitControlled(scene = scene) { screen.replacementOpenedViewports().isNotEmpty() }) {
            "The replacement never opened"
        }
    }
    return Replacement(
        connectionsWhileCollapsed = connectionsWhileCollapsed,
        opened = screen.replacementOpenedViewports(),
    )
}

private fun minHeightHostHeightAfter(
    screen: ViewportScreenUnderTest,
    reply: suspend TestScope.(ImageComposeScene) -> Unit,
): Int {
    var hostHeight = NOT_SAMPLED
    runControlledScene(
        content = {
            Box(modifier = Modifier.width(width = PARENT_WIDTH_DP.dp)) {
                screen.Content(
                    modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min)
                        .onSizeChanged { hostHeight = it.height },
                )
            }
        },
    ) { scene ->
        awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
        reply(scene)
        awaitHandledFrames(screen = screen)
        drawAndRun(scene = scene)
    }
    return hostHeight
}
