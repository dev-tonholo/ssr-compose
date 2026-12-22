package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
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
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val FOURTH_REVISION = 4L
private const val TEXT_ID = 2
private const val CARD_ID = 3
private const val PANEL_ID = 4
private const val CARD = "Card"
private const val PANEL = "Panel"
private const val LABEL = "label"
private const val CONTENT = "content"
private const val CARD_TAG = "card"
private const val OLD_TEXT = "Old screen"
private const val NEW_TEXT = "New screen"
private const val OLD_LABEL = "Old label"
private const val NEW_LABEL = "New label"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val ONE_PIXEL_DP = 1f
private const val GROWN_DP = 60f
private const val PANEL_WIDTH_DP = 200f
private const val PANEL_HEIGHT_DP = 100f
private const val EXTRA_FRAMES = 2
private const val HANDOFFS = 7
private val MESSAGE_TIMEOUT = 5.seconds
private val POLL_INTERVAL = 1.milliseconds

/** A size the app gives to its components from its own composition. */
private val LocalHeight = staticCompositionLocalOf { HEIGHT_DP }

@OptIn(ExperimentalCoroutinesApi::class)
class MeasureOnArrivalTest {
    @Test
    fun `given a shown screen, when a value changes and no size, then it is shown before any frame is drawn`() {
        // Arrange
        val connection = shown(labelledCard(label = OLD_LABEL, measured = true))
        val bindings = ComponentBindings { bind(CARD) { placed -> FixedCard(label = placed.text(name = LABEL)) } }

        // Act
        var reported = false
        var newShown = false
        runArrival(connection = connection, bindings = bindings) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(labelledCard(label = NEW_LABEL)))
            reported = awaitWithoutFrames { connection.reportsFor(revision = SECOND_REVISION).isNotEmpty() }
            scene.render().close()
            newShown = scene.hasText(text = NEW_LABEL)
        }

        // Assert
        assertTrue(actual = reported)
        assertTrue(actual = newShown)
    }

    @Test
    fun `given a document one pixel wider than its component, when it arrives, then it is not shown`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val bindings = ComponentBindings {
            bind(CARD) { FixedCard(label = NEW_LABEL, widthDp = WIDTH_DP + ONE_PIXEL_DP) }
        }

        // Act
        var oldShown = false
        runArrival(connection = connection, bindings = bindings) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            scene.render().close()
            oldShown = scene.hasText(text = OLD_TEXT)
        }

        // Assert
        assertTrue(actual = oldShown)
        assertNotShown(connection = connection, revision = SECOND_REVISION)
    }

    @Test
    fun `given a component that writes state when measured, when only its first size fits, then it is not shown`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val bindings = ComponentBindings {
            bind(CARD) {
                var grown by remember { mutableStateOf(value = false) }
                Box(
                    modifier = Modifier
                        .size(width = WIDTH_DP.dp, height = (if (grown) GROWN_DP else HEIGHT_DP).dp)
                        .onSizeChanged { grown = true },
                )
            }
        }

        // Act
        runArrival(connection = connection, bindings = bindings) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertNotShown(connection = connection, revision = SECOND_REVISION)
    }

    @Test
    fun `given a document not confirmed on arrival, when a frame is drawn, then its component composed once`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val life = CardLife()
        val bindings = ComponentBindings {
            bind(CARD) {
                life.Track()
                FixedCard(label = NEW_LABEL, heightDp = GROWN_DP)
            }
        }

        // Act
        runArrival(connection = connection, bindings = bindings) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertEquals(expected = 1, actual = life.created)
    }

    @Test
    fun `given a document confirmed on arrival, when frames are drawn, then it is reported and answered once`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val bindings = ComponentBindings { bind(CARD) { FixedCard(label = NEW_LABEL) } }

        // Act
        runArrival(connection = connection, bindings = bindings) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            repeat(times = EXTRA_FRAMES) { scene.render().close() }
        }

        // Assert
        assertEquals(expected = 1, actual = connection.reportsFor(revision = SECOND_REVISION).size)
        assertEquals(
            expected = 1,
            actual = connection.applied().count { applied -> applied.revision == SECOND_REVISION },
        )
    }

    @Test
    fun `given a document confirmed on arrival, when it is shown, then no off-screen component is left`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val life = CardLife()
        val bindings = ComponentBindings {
            bind(CARD) {
                life.Track()
                FixedCard(label = NEW_LABEL)
            }
        }

        // Act
        var created = 0
        var disposed = 0
        runArrival(connection = connection, bindings = bindings) {
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            awaitWithoutFrames { connection.reportsFor(revision = SECOND_REVISION).isNotEmpty() }
            created = life.created
            disposed = life.disposed
        }

        // Assert
        assertEquals(expected = 1, actual = created)
        assertEquals(expected = 1, actual = disposed)
    }

    @Test
    fun `given a held document, when the screen closes, then its components are disposed and nothing is sent`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val life = CardLife()
        val bindings = ComponentBindings {
            bind(CARD) {
                life.Track()
                FixedCard(label = NEW_LABEL, heightDp = GROWN_DP)
            }
        }
        var open by mutableStateOf(value = true)

        // Act
        var sentBefore = 0
        var disposed = 0
        var created = 0
        runSsrScreen(
            connection = connection,
            bindings = bindings,
            context = Dispatchers.Main,
            host = { content -> if (open) content() },
        ) { scene ->
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            awaitWithoutFrames { life.created > 0 }
            sentBefore = connection.sent.size
            open = false
            repeat(times = EXTRA_FRAMES) { scene.render().close() }
            created = life.created
            disposed = life.disposed
        }

        // Assert
        assertEquals(expected = created, actual = disposed)
        assertEquals(expected = sentBefore, actual = connection.sent.size)
    }

    @Test
    fun `given a changed component in a slot of an unchanged parent, when no size changes, then it shows on arrival`() {
        // Arrange
        val connection = shown(panel(label = OLD_LABEL, measured = true))
        val bindings = ComponentBindings {
            bind(PANEL) { placed ->
                Box(modifier = Modifier.size(width = PANEL_WIDTH_DP.dp, height = PANEL_HEIGHT_DP.dp)) {
                    placed.slot(name = CONTENT)()
                }
            }
            bind(CARD) { placed -> FixedCard(label = placed.text(name = LABEL)) }
        }

        // Act
        var newShown = false
        var reported = false
        runArrival(connection = connection, bindings = bindings) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(panel(label = NEW_LABEL)))
            reported = awaitWithoutFrames { connection.reportsFor(revision = SECOND_REVISION).isNotEmpty() }
            scene.render().close()
            newShown = scene.hasText(text = NEW_LABEL)
        }

        // Assert
        assertTrue(actual = reported)
        assertTrue(actual = newShown)
    }

    @Test
    fun `given a first document, when it does not fit, then nothing of it is drawn`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.show(revision = FIRST_REVISION, content = documentOf(card()))
        val bindings = ComponentBindings { bind(CARD) { FixedCard(label = NEW_LABEL, heightDp = GROWN_DP) } }

        // Act
        var drawn = true
        runSsrScreen(connection = connection, bindings = bindings, context = Dispatchers.Main) { scene ->
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            scene.render().close()
            drawn = scene.hasText(text = NEW_LABEL)
        }

        // Assert
        assertFalse(actual = drawn)
        assertNotShown(connection = connection, revision = FIRST_REVISION)
    }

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
    fun `given a component that combines or switches flows, when its first size fits, then the old screen stays`() {
        listOf<(Flow<Float>) -> Flow<Float>>(
            { grown -> combine(grown, flowOf(Unit)) { value, _ -> value } },
            { grown -> flowOf(Unit).flatMapLatest { grown } },
        ).forEach { chain ->
            assertWaitsForGrownCard { grown -> remember { chain(grown) }.collectAsState(initial = HEIGHT_DP).value }
        }
    }

    @Test
    fun `given a component whose value passes seven coroutines, when its first size fits, then the old screen stays`() {
        assertWaitsForGrownCard { _ ->
            var height by remember { mutableStateOf(value = HEIGHT_DP) }
            LaunchedEffect(Unit) { launchInTurn(depth = HANDOFFS) { height = GROWN_DP } }
            height
        }
    }

    @Test
    fun `given components that write state while composed, when none had read it, then they are shown on arrival`() {
        val icon = ImageVector.Builder(
            defaultWidth = WIDTH_DP.dp,
            defaultHeight = HEIGHT_DP.dp,
            viewportWidth = WIDTH_DP,
            viewportHeight = HEIGHT_DP,
        ).build()
        listOf<@Composable () -> Unit>(
            { BoxWithConstraints { FixedCard(label = NEW_LABEL) } },
            { Image(painter = rememberVectorPainter(image = icon), contentDescription = null) },
        ).forEach { content -> assertShownOnArrival(content = content) }
    }

    @Test
    fun `given a state written while composed, when an effect writes it again, then the old screen stays`() {
        listOf<(MutableState<Float>) -> Unit>(
            { height -> height.value = GROWN_DP },
            { height -> Snapshot.withMutableSnapshot { height.value = GROWN_DP } },
        ).forEach { grow ->
            // Arrange
            val connection = shown(text(value = OLD_TEXT))
            val bindings = ComponentBindings {
                bind(CARD) {
                    val height = remember { mutableStateOf(value = 0f).also { state -> state.value = HEIGHT_DP } }
                    LaunchedEffect(Unit) { grow(height) }
                    MeasuredHeightBox(heightDp = { height.value })
                }
            }

            // Act
            runArrival(connection = connection, bindings = bindings) { scene ->
                connection.show(revision = SECOND_REVISION, content = documentOf(card()))
                scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            }

            // Assert
            assertNotShown(connection = connection, revision = SECOND_REVISION)
        }
    }

    @Test
    fun `given a component that writes a state of the app, when that state sizes it, then the old screen stays`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val appHeight = mutableStateOf(value = HEIGHT_DP)
        val bindings = ComponentBindings {
            bind(CARD) {
                val height = LocalHeight.current
                SideEffect { appHeight.value = GROWN_DP }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp))
            }
        }

        // Act
        runArrival(connection = connection, bindings = bindings, appHeight = appHeight) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertNotShown(connection = connection, revision = SECOND_REVISION)
    }

    @Test
    fun `given a size from a local, when the app changes it during an arrival, then the old screen stays`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val appHeight = mutableStateOf(value = HEIGHT_DP)
        val bindings = ComponentBindings {
            bind(CARD) {
                val height = LocalHeight.current
                LaunchedEffect(Unit) { appHeight.value = GROWN_DP }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp))
            }
        }

        // Act
        runArrival(connection = connection, bindings = bindings, appHeight = appHeight) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertNotShown(connection = connection, revision = SECOND_REVISION)
    }

    @Test
    fun `given a document held for a frame, when a later one arrives, then that one is measured on arrival`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val bindings = ComponentBindings { bind(CARD) { FixedCard(label = NEW_LABEL, heightDp = GROWN_DP) } }

        // Act
        var reported = false
        runArrival(connection = connection, bindings = bindings) { scene ->
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            connection.show(revision = THIRD_REVISION, pending = false, content = documentOf(text(value = NEW_TEXT)))
            scene.awaitApplied(connection = connection, revision = THIRD_REVISION)
            connection.show(revision = FOURTH_REVISION, content = documentOf(card(heightDp = GROWN_DP)))
            reported = awaitWithoutFrames { connection.reportsFor(revision = FOURTH_REVISION).isNotEmpty() }
        }

        // Assert
        assertTrue(actual = reported)
    }

    @Test
    fun `given a scene that resumes at once, when a matching document arrives, then it is reported and shown`() {
        // Arrange
        val connection = shown(text(value = OLD_TEXT))
        val bindings = ComponentBindings { bind(CARD) { FixedCard(label = NEW_LABEL) } }

        // Act
        var newShown = false
        runSsrScreen(connection = connection, bindings = bindings) { scene ->
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            connection.show(revision = SECOND_REVISION, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            newShown = scene.hasText(text = NEW_LABEL)
        }

        // Assert
        assertTrue(actual = newShown)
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

/** Offers a card that fits its box, and checks that it is reported before a frame is drawn. */
private fun assertShownOnArrival(content: @Composable () -> Unit) {
    // Arrange
    val connection = shown(text(value = OLD_TEXT))
    val bindings = ComponentBindings { bind(CARD) { content() } }

    // Act
    var reported = false
    runArrival(connection = connection, bindings = bindings) {
        connection.show(revision = SECOND_REVISION, content = documentOf(card()))
        reported = awaitWithoutFrames { connection.reportsFor(revision = SECOND_REVISION).isNotEmpty() }
    }

    // Assert
    assertTrue(actual = reported)
}

private fun CoroutineScope.launchInTurn(depth: Int, last: () -> Unit) {
    if (depth == 0) last() else launch { launchInTurn(depth = depth - 1, last = last) }
}

/** Runs [block] once the first screen is answered, on a dispatcher that posts, as Android does. */
private fun runArrival(
    connection: FakeConnection,
    bindings: ComponentBindings,
    appHeight: State<Float> = mutableStateOf(value = HEIGHT_DP),
    block: suspend (ImageComposeScene) -> Unit,
) = runSsrScreen(
    connection = connection,
    bindings = bindings,
    context = Dispatchers.Main,
    host = { content -> CompositionLocalProvider(LocalHeight provides appHeight.value, content = content) },
) { scene ->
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

private fun assertNotShown(connection: FakeConnection, revision: Long) = assertEquals(
    expected = listOf(ConsumerMessage.ScreenApplied(revision = revision, shown = false)),
    actual = connection.applied().filter { applied -> applied.revision == revision },
)

private suspend fun awaitWithoutFrames(done: () -> Boolean): Boolean =
    withTimeoutOrNull(timeout = MESSAGE_TIMEOUT) {
        while (!done()) delay(duration = POLL_INTERVAL)
        true
    } ?: false

private suspend fun ImageComposeScene.awaitApplied(connection: FakeConnection, revision: Long): Boolean =
    renderUntil { connection.applied().any { applied -> applied.revision == revision } }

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

private fun labelledCard(label: String, measured: Boolean = false) =
    card().copy(values = mapOf(LABEL to DataValue.Text(value = label)), measured = measured)

/** A panel whose slot holds a card with [label]. The slot says the space the app gives it. */
private fun panel(label: String, measured: Boolean = false) = componentNode(id = PANEL_ID, name = PANEL).copy(
    width = PANEL_WIDTH_DP,
    height = PANEL_HEIGHT_DP,
    slots = mapOf(
        CONTENT to SlotContent(
            width = PANEL_WIDTH_DP,
            height = PANEL_HEIGHT_DP,
            space = SlotSpace(maxWidth = PANEL_WIDTH_DP, maxHeight = PANEL_HEIGHT_DP),
            nodes = listOf(labelledCard(label = label, measured = measured)),
        ),
    ),
)

@Composable
private fun FixedCard(
    label: String,
    modifier: Modifier = Modifier,
    widthDp: Float = WIDTH_DP,
    heightDp: Float = HEIGHT_DP,
) {
    Box(modifier = modifier.size(width = widthDp.dp, height = heightDp.dp)) {
        BasicText(text = label)
    }
}

/** Reads its height only while it is measured. */
@Composable
private fun MeasuredHeightBox(heightDp: () -> Float, modifier: Modifier = Modifier) {
    Layout(modifier = modifier) { _, _ ->
        layout(width = WIDTH_DP.dp.roundToPx(), height = heightDp().dp.roundToPx()) {}
    }
}

/** How many times a component's state was created and dropped. */
private class CardLife {
    var created = 0
        private set
    var disposed = 0
        private set

    @Composable
    fun Track() {
        remember { created++ }
        DisposableEffect(Unit) { onDispose { disposed++ } }
    }
}
