package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.APP
import dev.tonholo.ssrcompose.consumer.internal.session.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.internal.session.SessionTiming
import dev.tonholo.ssrcompose.consumer.internal.session.UNAVAILABLE_REASON
import dev.tonholo.ssrcompose.consumer.testing.ROOT_ID
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.coroutines.test.TestScope

internal const val INTRODUCTION_ONLY = 1
internal const val INTRODUCTION_AND_OPEN = 2
private const val SETTLING_FRAMES = 10

private const val FIRST_REVISION = 1L
private const val PROBLEM_HEIGHT_DP = 24
private const val IGNORED_SCREEN = "ignored"
internal const val PARENT_WIDTH_DP = 300
internal const val OLD_HEIGHT_DP = 200
internal const val NEW_HEIGHT_DP = 300
internal const val DOCUMENT_HEIGHT_DP = 250f

/**
 * An [SsrScreen] in a desktop scene, with what it connected and sent. Changing [screenName], [catalogVersion] or [app]
 * replaces the session, and each different identity gets its own answered connection. The same identity asked again,
 * as a retry does, gets the connection it had.
 */
internal class ViewportScreenUnderTest(
    answered: Boolean = true,
    private val problem: @Composable () -> Unit = {},
) {
    val connection = FakeConnection()
    var screenName by mutableStateOf(value = SCREEN)
    var catalogVersion by mutableStateOf(value = CATALOG_VERSION)
    var app by mutableStateOf(value = APP)
    var connectionsOpened = 0
        private set
    var retry: (() -> Unit)? = null
    private var latestConnection = connection
    private val connections = mutableMapOf<Identity, FakeConnection>()

    init {
        if (answered) connection.deliver(message = ACCEPTED)
    }

    fun openedViewports(): List<Viewport> = connection.openedViewports()

    fun sentViewports(): List<Viewport> = latestConnection.messagesAfterIntroduction()
        .filterIsInstance<ConsumerMessage.ViewportChanged>()
        .map { message -> message.viewport }

    fun latestOpenedViewports(): List<Viewport> = latestConnection.openedViewports()

    fun replacementOpenedViewports(): List<Viewport> =
        connections.values.drop(n = 1).lastOrNull()?.openedViewports().orEmpty()

    fun deliverDocument(document: ScreenDocument, pending: Boolean = false, revision: Long = FIRST_REVISION) {
        latestConnection.deliver(
            message = ProducerMessage.Screen(
                screen = screenName,
                revision = revision,
                pending = pending,
                content = document,
            ),
        )
    }

    fun deliverIgnoredFrame(): FakeConnection {
        latestConnection.deliver(
            message = ProducerMessage.ScreenUnavailable(screen = IGNORED_SCREEN, reason = UNAVAILABLE_REASON),
        )
        return latestConnection
    }

    fun deliverUnavailable() {
        latestConnection.deliver(
            message = ProducerMessage.ScreenUnavailable(screen = screenName, reason = UNAVAILABLE_REASON),
        )
    }

    context(timing: SessionTiming)
    @Composable
    fun Content(modifier: Modifier = Modifier) {
        val identity = Identity(screen = screenName, catalogVersion = catalogVersion, app = app)
        TimedSsrScreen(
            screen = identity.screen,
            bindings = ComponentBindings {},
            catalogVersion = identity.catalogVersion,
            connection = {
                connectionsOpened += 1
                connectionOf(identity = identity)
            },
            app = identity.app,
            timing = timing,
            modifier = modifier,
            unavailable = { _, again ->
                retry = again
                problem()
            },
        )
    }

    private fun connectionOf(identity: Identity): FakeConnection {
        val kept = connections[identity]?.takeUnless { it.closed }
        return (kept ?: if (connections.isEmpty()) connection else FakeConnection().also { it.deliver(ACCEPTED) })
            .also { connections[identity] = it }
            .also { latestConnection = it }
    }

    private fun FakeConnection.openedViewports(): List<Viewport> = messagesAfterIntroduction()
        .filterIsInstance<ConsumerMessage.OpenScreen>()
        .map { message -> message.viewport }

    private data class Identity(val screen: String, val catalogVersion: CatalogVersion, val app: AppIdentity)
}

internal fun openedViewports(
    screen: ViewportScreenUnderTest,
    density: Float = 1f,
    content: @Composable SessionTiming.() -> Unit,
): List<Viewport> {
    runControlledScene(density = density, content = content) { scene ->
        awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
    }
    return screen.openedViewports()
}

internal val SHORT_DOCUMENT = ScreenDocument(
    root = DocumentNode.Box(
        id = ROOT_ID,
        x = 0f,
        y = 0f,
        width = ROOT_SIDE_DP,
        height = DOCUMENT_HEIGHT_DP,
        children = emptyList(),
    ),
)

internal fun TestScope.showUnavailable(scene: ImageComposeScene, screen: ViewportScreenUnderTest) {
    screen.retry = null
    screen.connection.deliver(
        message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
    )
    check(awaitControlled(scene = scene) { screen.retry != null }) { "The screen never became unavailable" }
}

internal fun TestScope.awaitControlledSent(
    scene: ImageComposeScene,
    screen: ViewportScreenUnderTest,
    count: Int,
) {
    check(awaitControlled(scene = scene) { screen.connection.sent.size >= count }) {
        "Expected $count frames sent on the first connection, but it sent ${screen.connection.sent.size}"
    }
}

internal val ShortProblem: @Composable () -> Unit = {
    Box(modifier = Modifier.fillMaxWidth().height(PROBLEM_HEIGHT_DP.dp))
}
internal val LOADING_ROOM = Viewport(width = PARENT_WIDTH_DP.toFloat(), height = ROOT_SIDE_DP)

context(_: SessionTiming)
@Composable
internal fun MinHeightHost(screen: ViewportScreenUnderTest, pane: Modifier = Modifier) {
    Box(modifier = pane.width(width = PARENT_WIDTH_DP.dp)) {
        screen.Content(modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min))
    }
}

/** Draws frames and runs the queued work, so the session does all it can without a reply from the producer. */
internal fun TestScope.drawAndRun(scene: ImageComposeScene) {
    repeat(times = SETTLING_FRAMES) {
        Snapshot.sendApplyNotifications()
        scene.render().close()
        testScheduler.runCurrent()
    }
}

internal fun TestScope.retryAfterUnavailable(
    scene: ImageComposeScene,
    screen: ViewportScreenUnderTest,
    change: () -> Unit,
) {
    showUnavailable(scene = scene, screen = screen)
    change()
    drawAndRun(scene = scene)
    checkNotNull(screen.retry).invoke()
    awaitControlled(scene = scene) { screen.openedViewports().size > 1 }
}

/** Delivers [document] as [revision] and draws it once the session has handled it. */
internal suspend fun TestScope.showDocument(
    scene: ImageComposeScene,
    screen: ViewportScreenUnderTest,
    document: ScreenDocument,
    revision: Long = FIRST_REVISION,
) {
    screen.deliverDocument(document = document, revision = revision)
    val connection = screen.deliverIgnoredFrame()
    check(awaitControlled(scene = scene) { connection.taken >= connection.delivered }) {
        "The session never handled revision $revision"
    }
    drawAndRun(scene = scene)
}

/**
 * Waits, with no frame drawn, until the session has handled every frame delivered so far. It sends one more frame that
 * the session ignores, and the session takes the next frame only after it handled the one before.
 */
internal fun TestScope.awaitHandledFrames(screen: ViewportScreenUnderTest) {
    val connection = screen.deliverIgnoredFrame()
    check(awaitControlled { connection.taken >= connection.delivered }) { "The session never handled the frames" }
}
