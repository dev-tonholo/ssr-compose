package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val TEXT_ID = 2
private const val CARD_ID = 3
private const val CARD = "Card"
private const val CARD_TEXT = "Card content"
private const val CARD_TAG = "card"
private const val OLD_TEXT = "Old screen"
private const val NEW_TEXT = "New screen"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val GROWN_DP = 60f
private const val EXTRA_FRAMES = 2

class MeasureOnArrivalTest {
    @Test
    fun `given a component that grows from an effect, when its first size fits, then the old screen stays`() {
        assertWaitsForGrownCard { _ ->
            var height by remember { mutableStateOf(value = HEIGHT_DP) }
            LaunchedEffect(Unit) { height = GROWN_DP }
            height
        }
    }

    @Test
    fun `given a component that collects a flow with a value, when its first size fits, then the old screen stays`() {
        assertWaitsForGrownCard { grown ->
            val height by grown.collectAsState(initial = HEIGHT_DP)
            height
        }
    }

    @Test
    fun `given a component that grows from a launched coroutine, when first size fits, then the old screen stays`() {
        assertWaitsForGrownCard { _ ->
            var height by remember { mutableStateOf(value = HEIGHT_DP) }
            LaunchedEffect(Unit) { launch { height = GROWN_DP } }
            height
        }
    }

    @Test
    fun `given a scene that resumes at once, when a matching document arrives, then it is reported and shown`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.show(revision = FIRST_REVISION, pending = false, content = documentOf(text(value = OLD_TEXT)))
        val bindings = ComponentBindings {
            bind(CARD) {
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp)) {
                    BasicText(text = CARD_TEXT)
                }
            }
        }

        // Act
        var shown = false
        runSsrScreen(connection = connection, bindings = bindings) { scene ->
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            connection.show(revision = SECOND_REVISION, pending = true, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            shown = scene.hasText(text = CARD_TEXT)
        }

        // Assert
        assertTrue(actual = shown)
        assertEquals(expected = 1, actual = connection.reportsFor(revision = SECOND_REVISION).size)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = true),
            actual = connection.applied().last(),
        )
    }
}

/**
 * Shows a text, then offers a card that fits its box only until [heightOf] lets it grow, and then the grown document.
 */
private fun assertWaitsForGrownCard(heightOf: @Composable (grown: Flow<Float>) -> Float) {
    // Arrange
    val connection = shown(text(value = OLD_TEXT))
    val grown = flowOf(GROWN_DP)
    val bindings = ComponentBindings {
        bind(CARD) {
            val height = heightOf(grown)
            Box(modifier = Modifier.testTag(tag = CARD_TAG).width(width = WIDTH_DP.dp).height(height = height.dp))
        }
    }
    val pending = documentOf(text(value = NEW_TEXT, y = HEIGHT_DP), card())
    val settled = documentOf(
        text(value = NEW_TEXT, y = GROWN_DP),
        card(heightDp = GROWN_DP).copy(measured = true),
    )

    // Act
    var oldShown = false
    var cardBounds: Rect? = null
    var textBounds: Rect? = null
    runArrival(connection = connection, bindings = bindings) { scene ->
        connection.show(revision = SECOND_REVISION, content = pending)
        scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        scene.render().close()
        oldShown = scene.hasText(text = OLD_TEXT)
        connection.show(revision = THIRD_REVISION, pending = false, content = settled)
        scene.awaitApplied(connection = connection, revision = THIRD_REVISION)
        repeat(times = EXTRA_FRAMES) { scene.render().close() }
        cardBounds = scene.boundsOf { node -> node.config.getOrNull(SemanticsProperties.TestTag) == CARD_TAG }
        textBounds = scene.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { shown -> shown.text == NEW_TEXT }
        }
    }

    // Assert
    assertTrue(actual = oldShown)
    assertNotShown(connection = connection, revision = SECOND_REVISION)
    assertEquals(
        expected = setOf(GROWN_DP),
        actual = connection.reportsFor(revision = SECOND_REVISION)
            .flatMap { report -> report.components }
            .map { measurement -> measurement.height }
            .toSet(),
    )
    assertEquals(expected = GROWN_DP, actual = cardBounds?.height)
    assertEquals(expected = cardBounds?.bottom, actual = textBounds?.top)
}

/** Runs [block] once the first screen is answered, on a dispatcher that posts, as Android does. */
private fun runArrival(
    connection: FakeConnection,
    bindings: ComponentBindings,
    block: suspend (ImageComposeScene) -> Unit,
) = runSsrScreen(connection = connection, bindings = bindings, context = Dispatchers.Main) { scene ->
    assertTrue(actual = scene.awaitApplied(connection = connection, revision = FIRST_REVISION))
    block(scene)
}

private fun shown(vararg nodes: DocumentNode): FakeConnection {
    val connection = FakeConnection()
    connection.deliver(message = ACCEPTED)
    connection.show(revision = FIRST_REVISION, pending = false, content = documentOf(*nodes))
    return connection
}

private fun FakeConnection.show(revision: Long, content: ScreenDocument, pending: Boolean = true) = deliver(
    message = ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = pending, content = content),
)

private fun FakeConnection.applied() =
    messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()

private fun FakeConnection.reportsFor(revision: Long) = messagesAfterIntroduction()
    .filterIsInstance<ConsumerMessage.ComponentMeasured>()
    .filter { report -> report.revision == revision }

private suspend fun ImageComposeScene.awaitApplied(connection: FakeConnection, revision: Long): Boolean =
    renderUntil { connection.applied().any { applied -> applied.revision == revision } }

private fun assertNotShown(connection: FakeConnection, revision: Long) = assertEquals(
    expected = listOf(ConsumerMessage.ScreenApplied(revision = revision, shown = false)),
    actual = connection.applied().filter { applied -> applied.revision == revision },
)

private fun ImageComposeScene.boundsOf(matches: (SemanticsNode) -> Boolean): Rect? =
    semanticsOwners.firstNotNullOfOrNull { owner -> owner.rootSemanticsNode.find(matches = matches) }?.boundsInRoot

private fun SemanticsNode.find(matches: (SemanticsNode) -> Boolean): SemanticsNode? =
    takeIf(predicate = matches) ?: children.firstNotNullOfOrNull { child -> child.find(matches = matches) }

private fun text(value: String, y: Float = 0f) = DocumentNode.Text(
    id = TEXT_ID,
    x = 0f,
    y = y,
    width = WIDTH_DP,
    height = HEIGHT_DP,
    text = value,
    style = plainStyle(),
)

private fun card(heightDp: Float = HEIGHT_DP) =
    componentNode(id = CARD_ID, name = CARD).copy(width = WIDTH_DP, height = heightDp, measured = false)
