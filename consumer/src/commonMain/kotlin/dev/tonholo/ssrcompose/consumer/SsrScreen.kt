package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import dev.tonholo.ssrcompose.consumer.internal.device.MeasuredScreenSpace
import dev.tonholo.ssrcompose.consumer.internal.device.ShownContent
import dev.tonholo.ssrcompose.consumer.internal.device.recordingSpace
import dev.tonholo.ssrcompose.consumer.internal.device.rememberDeviceValues
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocument
import dev.tonholo.ssrcompose.consumer.internal.document.LocalRemoteClick
import dev.tonholo.ssrcompose.consumer.internal.document.LocalSwitched
import dev.tonholo.ssrcompose.consumer.internal.document.LocalSwitcherChoices
import dev.tonholo.ssrcompose.consumer.internal.document.ScrollIndexes
import dev.tonholo.ssrcompose.consumer.internal.document.SwitcherChoices
import dev.tonholo.ssrcompose.consumer.internal.document.isMeasurableAt
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.consumer.internal.document.rememberSwitcherRaising
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasureSources
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.StateLedMeasurementState
import dev.tonholo.ssrcompose.consumer.internal.measure.UnsettledComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberDocumentComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredTree
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberPlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberShownCollector
import dev.tonholo.ssrcompose.consumer.internal.screen.HandledEffect
import dev.tonholo.ssrcompose.consumer.internal.screen.PendingHost
import dev.tonholo.ssrcompose.consumer.internal.screen.PendingMeasure
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.screen.completingOnDraw
import dev.tonholo.ssrcompose.consumer.internal.screen.placedOnlyWithoutProblems
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.consumer.internal.session.SessionTiming
import dev.tonholo.ssrcompose.consumer.internal.session.switched
import dev.tonholo.ssrcompose.consumer.problem.ScreenProblemMessage
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.MessageCodec
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers

private val productionTiming = SessionTiming(decodingContext = Dispatchers.Default, clock = TimeSource.Monotonic)

private val defaultUnavailable: @Composable (problem: ScreenProblem, retry: () -> Unit) -> Unit = { problem, retry ->
    ScreenProblemMessage(problem = problem, retry = retry, modifier = Modifier.fillMaxSize())
}

/**
 * Connects to the producer, opens the server screen called [screen] and shows what the server renders for it.
 * [bindings] draws the app's own composables that the server placed.
 * On JVM desktop the caller needs a [Dispatchers.Main] provider such as `kotlinx-coroutines-swing`.
 *
 * @param catalogVersion the catalog version this build of the app holds.
 * @param connection opens a new connection for this screen alone. It is called again when the app is introduced again
 * after a retry. Two screens must not share a connection, because the producer refuses a second introduction.
 * @param app who the app says it is.
 * @param fonts the app's own fonts, which draw the server text that names one of their families. Null when the app
 * declares no font. Their version is sent to the producer, and so is each change of it. A producer that does not hold
 * the version ends the conversation with [ScreenProblem.Refused]. Each screen is drawn with the fonts of the version it
 * names, so the one on screen keeps its fonts until the server sends one for the new version. A change does not clear
 * a [ScreenProblem.Mismatch] for a family that was missing: the next screen of the server or a retry does.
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
    fonts: AppFonts? = null,
    unavailable: @Composable (problem: ScreenProblem, retry: () -> Unit) -> Unit = defaultUnavailable,
) {
    TimedSsrScreen(
        screen = screen,
        bindings = bindings,
        catalogVersion = catalogVersion,
        connection = connection,
        app = app,
        timing = productionTiming,
        modifier = modifier,
        fonts = fonts,
        unavailable = unavailable,
    )
}

/** [SsrScreen] with a session that decodes where [timing] says and paces its reports on the clock of [timing]. */
@Composable
internal fun TimedSsrScreen(
    screen: String,
    bindings: ComponentBindings,
    catalogVersion: CatalogVersion,
    connection: suspend () -> Connection,
    app: AppIdentity,
    timing: SessionTiming,
    modifier: Modifier = Modifier,
    fonts: AppFonts? = null,
    unavailable: @Composable (problem: ScreenProblem, retry: () -> Unit) -> Unit = defaultUnavailable,
) {
    val deviceValues = rememberDeviceValues()
    val latestConnection by rememberUpdatedState(newValue = connection)
    val latestFonts by rememberUpdatedState(newValue = fonts)
    val (screenSpace, session) = remember(screen, catalogVersion, app) {
        val space = MeasuredScreenSpace()
        space to ConsumerSession(
            screen = screen,
            catalogVersion = catalogVersion,
            app = app,
            deviceValues = deviceValues,
            screenSpace = space,
            openConnection = { latestConnection() },
            codec = MessageCodec.cbor(),
            decodingContext = timing.decodingContext,
            clock = timing.clock,
            fonts = { latestFonts },
        )
    }
    LaunchedEffect(session) { session.run() }
    val state by session.state.collectAsState()
    val pendingMeasure = rememberPendingMeasure(session = session)
    val bundledFonts = rememberBundledFonts()
    val components = remember(bindings, bundledFonts) { AppComponents(bindings = bindings, fonts = bundledFonts) }
    val reports = rememberScreenReports(session = session)

    val current = state
    ScreenContent(
        shown = current as? SessionState.Showing,
        pending = pendingMeasure.held,
        components = components,
        reports = reports,
        modifier = modifier.recordingSpace(
            space = screenSpace,
            windowSize = LocalWindowInfo.current.containerSize,
            content = when (current) {
                SessionState.Connecting -> ShownContent.Loading
                is SessionState.Showing -> ShownContent.Document
                is SessionState.Problem -> ShownContent.Problem
            },
        ),
        unavailable = {
            if (current is SessionState.Problem) {
                val retry = remember(session) { { if (session.offersRetry) session.retry() } }
                unavailable(current.problem, retry)
            }
        },
        offScreen = { shownApplied, rendering ->
            PendingHost(measure = pendingMeasure, shown = shownApplied, rendering = rendering)
        },
    )
}

@Composable
private fun rememberScreenReports(session: ConsumerSession): ScreenReports = remember(session) {
    ScreenReports(
        onReport = session::reportMeasurements,
        onMismatch = session::reportMismatch,
        onUnreadable = session::reportUnreadable,
        onHandled = session::reportHandled,
        onConfirmed = session::confirmPending,
        onRemoteClick = session::trigger,
        switcherChoices = session.switches.choices,
        onSwitched = session::switched,
        stateLed = session.stateLed,
    )
}

/** Hands each pending document of [session] to the off-screen tree as soon as it arrives. */
@Composable
private fun rememberPendingMeasure(session: ConsumerSession): PendingMeasure {
    val pendingMeasure = remember(session) {
        PendingMeasure(
            isPending = { document -> session.pendingDocument.value === document },
            onConfirmed = session::confirmPending,
        )
    }
    LaunchedEffect(session) {
        session.pendingDocument.collect { next ->
            pendingMeasure.follow(next = next, shown = session.shownDocument)
        }
    }
    return pendingMeasure
}

/** Reports from either rendering tree to the screen's session. */
internal class ScreenReports(
    val onReport: (Long, List<Measurement>) -> Unit = { _, _ -> },
    val onMismatch: (Long, String) -> Unit = { _, _ -> },
    val onUnreadable: (Long) -> Unit = {},
    val onHandled: (Long, Boolean) -> Unit = { _, _ -> },
    val onConfirmed: (Long) -> Unit = {},
    val onRemoteClick: (ActionId) -> Unit = {},
    val switcherChoices: SwitcherChoices? = null,
    val onSwitched: (Int, Int) -> Unit = { _, _ -> },
    val stateLed: StateLedMeasurementState? = null,
)

/** Shared rendering inputs and the measurements of the live screen. */
internal class ScreenRendering(
    val components: AppComponents,
    val reports: ScreenReports,
    val shownSizes: MeasuredSizes,
    val stateLed: StateLedMeasurementState?,
    val unsettled: UnsettledComponents,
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
    offScreen: @Composable (AppliedDocument?, ScreenRendering) -> Unit = { _, _ -> },
) {
    val density = LocalDensity.current
    val stateLed = reports.stateLed.takeIf { LocalStateLedMeasurements.current }
    val sizes = rememberMeasuredSizes(stateLed = stateLed)
    val unsettled = remember(sizes, density) { UnsettledComponents() }
    val rendering = remember(components, reports, sizes, stateLed, unsettled) {
        ScreenRendering(
            components = components,
            reports = reports,
            shownSizes = sizes,
            stateLed = stateLed,
            unsettled = unsettled,
        )
    }
    val measurable = shown != null && rememberIsMeasurable(applied = shown.applied)
    if (shown != null && measurable) {
        ShownCollector(shown = shown, rendering = rendering, enabled = pending == null)
    }
    Box(modifier = modifier) {
        unavailable()
        if (shown != null) ShownScreen(shown = shown, measurable = measurable, rendering = rendering)
        offScreen(shown?.applied, rendering)
    }
}

@Composable
private fun ShownCollector(shown: SessionState.Showing, rendering: ScreenRendering, enabled: Boolean) {
    val sources = remember(rendering.shownSizes, rendering.stateLed) {
        MeasureSources(shown = rendering.shownSizes, stateLed = rendering.stateLed)
    }
    rememberShownCollector(
        shown = shown,
        sources = sources,
        enabled = enabled,
        onReport = rendering.reports.onReport,
        unsettled = rendering.unsettled,
    )
}

@Composable
private fun ShownScreen(
    shown: SessionState.Showing,
    measurable: Boolean,
    rendering: ScreenRendering,
    modifier: Modifier = Modifier,
) {
    if (!measurable) {
        UnreadableReportEffect(revision = shown.revision, report = rendering.reports.onUnreadable)
        return
    }
    val firstDraw = remember(shown.revision) { CompletableDeferred<Unit>() }
    HandledEffect(revision = shown.revision, drawn = firstDraw, onHandled = rendering.reports.onHandled)
    val problems = rememberPlacedProblems(
        revision = shown.revision,
        applied = shown.applied,
        onMismatch = rendering.reports.onMismatch,
    )
    val components = rememberDocumentComponents(components = rendering.components, fonts = shown.fonts)
    val tree = rememberMeasuredTree(
        components = components,
        problems = problems,
        sizes = rendering.shownSizes,
    )
    val component: @Composable (DocumentNode.Component) -> Unit = remember(tree) {
        { node -> tree.Component(node = node) }
    }
    val scrollIndexes = remember { ScrollIndexes() }
    scrollIndexes.update(indexes = shown.applied.scrollIndexes)
    CompositionLocalProvider(
        LocalRemoteClick provides rendering.reports.onRemoteClick,
        LocalSwitcherChoices provides rendering.reports.switcherChoices,
        LocalSwitched provides rendering.reports.onSwitched,
    ) {
        val switcherRaising = rememberSwitcherRaising(document = shown.applied)
        DrawnDocument(
            document = shown.document,
            fonts = components.fonts,
            scrollIndexes = scrollIndexes,
            switcherRaising = switcherRaising,
            modifier = modifier
                .placedOnlyWithoutProblems(problems = problems, applied = shown.applied)
                .completingOnDraw(drawn = firstDraw),
            component = component,
        )
    }
}

@Composable
internal fun rememberIsMeasurable(applied: AppliedDocument): Boolean {
    val density = LocalDensity.current
    val checked = applied.measurable
    if (checked.density == density.density) return checked.isMeasurable
    return remember(applied, density) { applied.document.isMeasurableAt(density = density) }
}

@Composable
internal fun UnreadableReportEffect(revision: Long, report: (Long) -> Unit) {
    val latest = rememberUpdatedState(newValue = report)
    LaunchedEffect(revision) { latest.value(revision) }
}
