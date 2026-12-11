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
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocument
import dev.tonholo.ssrcompose.consumer.internal.document.isMeasurableAt
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasureSources
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.StateLedMeasurementState
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredTree
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberPlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberShownCollector
import dev.tonholo.ssrcompose.consumer.internal.screen.HandledEffect
import dev.tonholo.ssrcompose.consumer.internal.screen.PendingScreen
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.screen.completingOnDraw
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.consumer.problem.ScreenProblemMessage
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.message.MessageCodec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Connects to the producer, opens the server screen called [screen] and shows what the server renders for it.
 * [bindings] draws the app's own composables that the server placed.
 * On JVM desktop the caller needs a [Dispatchers.Main] provider such as `kotlinx-coroutines-swing`.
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
    val components = remember(bindings, fonts) { AppComponents(bindings = bindings, fonts = fonts) }
    val reports = remember(session) {
        ScreenReports(
            onReport = session::reportMeasurements,
            onMismatch = session::reportMismatch,
            onUnreadable = session::reportUnreadable,
            onHandled = session::reportHandled,
            stateLed = session.stateLed,
        )
    }

    val current = state
    ScreenContent(
        shown = current as? SessionState.Showing,
        pending = pending,
        components = components,
        reports = reports,
        modifier = modifier,
    ) {
        if (current is SessionState.Problem) unavailable(current.problem, session::retry)
    }
}

/** Reports from either rendering tree to the screen's session. */
internal class ScreenReports(
    val onReport: (Long, List<Measurement>) -> Unit = { _, _ -> },
    val onMismatch: (Long, String) -> Unit = { _, _ -> },
    val onUnreadable: (Long) -> Unit = {},
    val onHandled: (Long, Boolean) -> Unit = { _, _ -> },
    val stateLed: StateLedMeasurementState? = null,
)

/** Shared rendering inputs and the measurements of the live screen. */
internal class ScreenRendering(
    val components: AppComponents,
    val reports: ScreenReports,
    val shownSizes: MeasuredSizes,
    val stateLed: StateLedMeasurementState?,
)

/** Hosts the live screen and the off-screen measuring tree. */
@Composable
internal fun ScreenContent(
    shown: SessionState.Showing?,
    pending: PendingDocument?,
    components: AppComponents,
    reports: ScreenReports,
    modifier: Modifier = Modifier,
    unavailable: @Composable () -> Unit = {},
) {
    val stateLed = reports.stateLed.takeIf { LocalStateLedMeasurements.current }
    val sizes = rememberMeasuredSizes(stateLed = stateLed)
    val rendering = remember(components, reports, sizes, stateLed) {
        ScreenRendering(components = components, reports = reports, shownSizes = sizes, stateLed = stateLed)
    }
    Box(modifier = modifier) {
        unavailable()
        if (shown != null) ShownScreen(shown = shown, hasPending = pending != null, rendering = rendering)
        if (pending != null) PendingScreen(pending = pending, shown = shown?.document, rendering = rendering)
    }
}

@Composable
private fun ShownScreen(
    shown: SessionState.Showing,
    hasPending: Boolean,
    rendering: ScreenRendering,
    modifier: Modifier = Modifier,
) {
    if (!rememberIsMeasurable(document = shown.document)) {
        UnreadableReportEffect(revision = shown.revision, report = rendering.reports.onUnreadable)
        return
    }
    val firstDraw = remember(shown.revision) { CompletableDeferred<Unit>() }
    HandledEffect(revision = shown.revision, drawn = firstDraw, onHandled = rendering.reports.onHandled)
    val sources = remember(rendering.shownSizes, rendering.stateLed) {
        MeasureSources(shown = rendering.shownSizes, stateLed = rendering.stateLed)
    }
    rememberShownCollector(
        shown = shown,
        sources = sources,
        enabled = !hasPending,
        onReport = rendering.reports.onReport,
    )
    val problems = rememberPlacedProblems(
        revision = shown.revision,
        document = shown.document,
        onMismatch = rendering.reports.onMismatch,
    )
    val tree = rememberMeasuredTree(
        components = rendering.components,
        problems = problems,
        sizes = rendering.shownSizes,
    )
    val placedModifier = remember(modifier, problems, shown.document, firstDraw) {
        modifier
            .placedOnlyWithoutProblems(problems = problems, document = shown.document)
            .completingOnDraw(drawn = firstDraw)
    }
    DrawnDocument(
        document = shown.document,
        fonts = rendering.components.fonts,
        modifier = placedModifier,
        component = { node -> tree.Component(node = node) },
    )
}

@Composable
internal fun rememberIsMeasurable(document: ScreenDocument): Boolean {
    val density = LocalDensity.current
    return remember(document, density) { document.isMeasurableAt(density = density) }
}

@Composable
internal fun UnreadableReportEffect(revision: Long, report: (Long) -> Unit) {
    val latest = rememberUpdatedState(newValue = report)
    LaunchedEffect(revision) { latest.value(revision) }
}

/** Keeps content with a reported problem off the screen in the frame that composed it. */
private fun Modifier.placedOnlyWithoutProblems(problems: PlacedProblems, document: ScreenDocument): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints = constraints)
        layout(width = placeable.width, height = placeable.height) {
            if (problems.firstComponent(document = document) == null) placeable.place(x = 0, y = 0)
        }
    }
