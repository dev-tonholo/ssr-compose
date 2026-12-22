package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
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
import dev.tonholo.ssrcompose.consumer.internal.session.UNAVAILABLE_REASON
import dev.tonholo.ssrcompose.consumer.testing.ROOT_ID
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.desktopMain
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext

internal const val INTRODUCTION_ONLY = 1
internal const val INTRODUCTION_AND_OPEN = 2
private const val SETTLING_FRAMES = 10
private const val FRAME_MILLIS = 16L
private const val NANOS_PER_MILLI = 1_000_000L
private const val CONTROLLED_TIMEOUT_MILLIS = 5_000L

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

    fun latestOpenedViewports(): List<Viewport> = latestConnection.openedViewports()

    fun replacementOpenedViewports(): List<Viewport> =
        connections.values.drop(n = 1).lastOrNull()?.openedViewports().orEmpty()

    fun deliverDocument(document: ScreenDocument, pending: Boolean = false) {
        latestConnection.deliver(
            message = ProducerMessage.Screen(
                screen = screenName,
                revision = FIRST_REVISION,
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

    @Composable
    fun Content(modifier: Modifier = Modifier) {
        val identity = Identity(screen = screenName, catalogVersion = catalogVersion, app = app)
        SsrScreen(
            screen = identity.screen,
            bindings = ComponentBindings {},
            catalogVersion = identity.catalogVersion,
            connection = {
                connectionsOpened += 1
                connectionOf(identity = identity)
            },
            app = identity.app,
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
    content: @Composable () -> Unit,
): List<Viewport> {
    runScene(density = density, content = content) { scene ->
        scene.awaitSent(screen = screen, count = INTRODUCTION_AND_OPEN)
    }
    return screen.openedViewports()
}

internal fun runScene(
    density: Float = 1f,
    content: @Composable () -> Unit,
    block: suspend (ImageComposeScene) -> Unit,
) = runBlocking(context = desktopMain()) {
    withDesktopScene(context = coroutineContext, density = density) { scene ->
        scene.setContent(content = content)
        block(scene)
    }
}

internal suspend fun ImageComposeScene.awaitSent(screen: ViewportScreenUnderTest, count: Int) {
    check(sentWithinTimeout(screen = screen, count = count)) {
        "Expected $count frames sent on the first connection, but it sent ${screen.connection.sent.size}"
    }
}

/** Tells whether [count] frames were sent on the first connection before the timeout. An outcome wait uses this. */
internal suspend fun ImageComposeScene.sentWithinTimeout(screen: ViewportScreenUnderTest, count: Int): Boolean =
    renderUntil { screen.connection.sent.size >= count }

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

internal suspend fun TestScope.showUnavailable(scene: ImageComposeScene, screen: ViewportScreenUnderTest) {
    screen.retry = null
    screen.connection.deliver(
        message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
    )
    check(awaitControlled(scene = scene) { screen.retry != null }) { "The screen never became unavailable" }
}

internal suspend fun TestScope.awaitControlledSent(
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

internal suspend fun TestScope.retryAfterUnavailable(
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

/**
 * Waits, with no frame drawn, until the session has handled every frame delivered so far. It sends one more frame that
 * the session ignores, and the session takes the next frame only after it handled the one before.
 */
internal suspend fun TestScope.awaitHandledFrames(screen: ViewportScreenUnderTest) {
    val connection = screen.deliverIgnoredFrame()
    check(awaitControlled { connection.taken >= connection.delivered }) { "The session never handled the frames" }
}


/**
 * Runs [block] with [content] in a desktop scene whose composition and main dispatcher both run on the test
 * scheduler, so queued work runs only when the test calls `testScheduler.runCurrent()` and nothing runs between.
 * Work that [Dispatchers.Default] does still runs on real threads, and [awaitControlled] waits for it.
 * The main dispatcher is reset only after all work of the scene has finished, also when the test is cancelled.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun runControlledScene(
    density: Float = 1f,
    content: @Composable () -> Unit,
    block: suspend TestScope.(ImageComposeScene) -> Unit,
) = runTest {
    val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
    var sceneJob: Job? = null
    Dispatchers.setMain(dispatcher = dispatcher)
    try {
        withDesktopScene(context = dispatcher, density = density) { scene ->
            scene.setContent {
                ReportRootJobEffect { job -> sceneJob = job }
                content()
            }
            testScheduler.runCurrent()
            block(scene)
        }
    } finally {
        withContext(context = NonCancellable) {
            sceneJob?.cancelAndJoin()
            Dispatchers.resetMain()
        }
    }
}

/** Reports the job that every effect of this composition descends from. */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun ReportRootJobEffect(report: (Job) -> Unit) {
    val scope = rememberCoroutineScope()
    SideEffect { report(generateSequence(seed = scope.coroutineContext.job) { job -> job.parent }.last()) }
}

/**
 * Draws a frame when [scene] is given and runs the work queued on the test scheduler, again and again, until [done]
 * holds, and tells whether it did before the wall clock timeout. Without a [scene] no frame is drawn, so no layout
 * pass happens. Each turn first sends the pending snapshot changes. The pause between turns only lets threads outside
 * the scheduler finish, and no queued work waits on it.
 */
internal suspend fun TestScope.awaitControlled(scene: ImageComposeScene? = null, done: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + CONTROLLED_TIMEOUT_MILLIS * NANOS_PER_MILLI
    var finished = false
    while (!finished && System.nanoTime() < deadline) {
        Snapshot.sendApplyNotifications()
        scene?.render()?.close()
        testScheduler.runCurrent()
        finished = done()
        if (!finished) withContext(context = Dispatchers.Default) { delay(timeMillis = FRAME_MILLIS) }
    }
    return finished
}
