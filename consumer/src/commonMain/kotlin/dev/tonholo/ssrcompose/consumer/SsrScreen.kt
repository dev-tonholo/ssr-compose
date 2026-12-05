package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import dev.tonholo.ssrcompose.consumer.internal.device.rememberDeviceValues
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocument
import dev.tonholo.ssrcompose.consumer.internal.document.isMeasurableAt
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuringDocument
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberDocumentCollector
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredTree
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberPlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.consumer.problem.ScreenProblemMessage
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.message.MessageCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Connects to the producer, opens the server screen called [screen] and shows what the server renders for it.
 * [bindings] draws the app's own composables that the server placed.
 *
 * @param catalogVersion the catalog version this build of the app holds.
 * @param connection opens a new connection for this screen alone. It is called again when the app is introduced again
 * after a retry. Two screens must not share a connection, because the producer refuses a second introduction.
 * @param app who the app says it is.
 * @param unavailable shows a [ScreenProblem]. Its `retry` asks for the same screen again, or introduces the app again
 * after [ScreenProblem.Refused], [ScreenProblem.ConnectionEnded] or [ScreenProblem.AnswerUnreadable].
 * Without it, a [ScreenProblemMessage] with the library's texts and look is shown.
 */
@Composable
public fun SsrScreen(
    screen: String,
    bindings: ComponentBindings,
    catalogVersion: CatalogVersion,
    connection: suspend () -> Connection,
    app: AppIdentity,
    modifier: Modifier = Modifier,
    unavailable: @Composable (problem: ScreenProblem, retry: () -> Unit) -> Unit = { problem, retry ->
        ScreenProblemMessage(problem = problem, retry = retry, modifier = Modifier.fillMaxSize())
    },
) {
    val deviceValues = rememberDeviceValues()
    val latestConnection by rememberUpdatedState(newValue = connection)
    val session = remember(screen, catalogVersion, app) {
        ConsumerSession(
            screen = screen,
            catalogVersion = catalogVersion,
            app = app,
            deviceValues = deviceValues,
            openConnection = { latestConnection() },
            codec = MessageCodec.json(),
            decodingContext = Dispatchers.Default,
        )
    }
    LaunchedEffect(session) { withContext(context = Dispatchers.Main.immediate) { session.run() } }
    val state by session.state.collectAsState()
    val pending by session.pendingDocument.collectAsState()
    val fonts = rememberBundledFonts()

    Box(modifier = modifier) {
        when (val current = state) {
            SessionState.Connecting -> Unit
            is SessionState.Problem -> unavailable(current.problem, session::retry)
            is SessionState.Showing -> ShownScreen(
                shown = current,
                hasPending = pending != null,
                bindings = bindings,
                fonts = fonts,
                onReport = session::reportMeasurements,
                onMismatch = session::reportMismatch,
                onUnreadable = session::reportUnreadable,
            )
        }
        pending?.let { currentPending ->
            MeasuringDocument(
                pending = currentPending,
                bindings = bindings,
                fonts = fonts,
                onReport = session::reportMeasurements,
                onMismatch = session::reportMismatch,
                onUnreadable = session::reportUnreadable,
            )
        }
    }
}

@Composable
private fun ShownScreen(
    shown: SessionState.Showing,
    hasPending: Boolean,
    bindings: ComponentBindings,
    fonts: DocumentFonts,
    modifier: Modifier = Modifier,
    onReport: (revision: Long, components: List<Measurement>) -> Unit = { _, _ -> },
    onMismatch: (revision: Long, component: String) -> Unit = { _, _ -> },
    onUnreadable: (revision: Long) -> Unit = {},
) {
    val density = LocalDensity.current
    val measurable = remember(shown.document, density) { shown.document.isMeasurableAt(density = density) }
    if (measurable) {
        MeasurableScreen(
            shown = shown,
            hasPending = hasPending,
            bindings = bindings,
            fonts = fonts,
            onReport = onReport,
            onMismatch = onMismatch,
            modifier = modifier,
        )
    } else {
        val latestOnUnreadable by rememberUpdatedState(newValue = onUnreadable)
        LaunchedEffect(shown) { latestOnUnreadable(shown.revision) }
    }
}

@Composable
internal fun MeasurableScreen(
    shown: SessionState.Showing,
    hasPending: Boolean,
    bindings: ComponentBindings,
    fonts: DocumentFonts,
    modifier: Modifier = Modifier,
    onReport: (revision: Long, components: List<Measurement>) -> Unit = { _, _ -> },
    onMismatch: (revision: Long, component: String) -> Unit = { _, _ -> },
) {
    val sizes = remember { MeasuredSizes() }
    rememberDocumentCollector(
        revision = shown.revision,
        document = shown.document,
        sizes = sizes,
        enabled = !hasPending,
        onReport = onReport,
    )
    val problems = rememberPlacedProblems(
        revision = shown.revision,
        document = shown.document,
        onMismatch = onMismatch,
    )
    val tree = rememberMeasuredTree(bindings = bindings, problems = problems, sizes = sizes, fonts = fonts)
    val placedModifier = remember(modifier, problems, shown.document) {
        modifier.placedOnlyWithoutProblems(problems = problems, document = shown.document)
    }
    val drawComponent: @Composable (DocumentNode.Component) -> Unit = remember(tree) {
        { node -> tree.Component(node = node) }
    }
    DrawnDocument(
        document = shown.document,
        fonts = fonts,
        modifier = placedModifier,
        component = drawComponent,
    )
}

/** Keeps content with a reported problem off the screen in the frame that composed it. */
private fun Modifier.placedOnlyWithoutProblems(problems: PlacedProblems, document: ScreenDocument): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints = constraints)
        layout(width = placeable.width, height = placeable.height) {
            if (problems.firstComponent(document = document) == null) placeable.place(x = 0, y = 0)
        }
    }
