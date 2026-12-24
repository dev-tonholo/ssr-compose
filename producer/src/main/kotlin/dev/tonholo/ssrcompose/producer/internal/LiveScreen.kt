package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.action.ActionRun
import dev.tonholo.ssrcompose.producer.internal.action.findRemoteClick
import dev.tonholo.ssrcompose.producer.internal.action.remoteActions
import dev.tonholo.ssrcompose.producer.internal.action.runInSnapshot
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.measuring.ComponentRecords
import dev.tonholo.ssrcompose.producer.internal.measuring.FrameNumbering
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringEvent
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringEventQueue
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringObserver
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringRounds
import dev.tonholo.ssrcompose.producer.internal.measuring.ReportApplier
import dev.tonholo.ssrcompose.producer.internal.measuring.ScreenInput
import dev.tonholo.ssrcompose.producer.internal.measuring.ScreenInputQueue
import dev.tonholo.ssrcompose.producer.internal.measuring.SendWindow
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenReading
import dev.tonholo.ssrcompose.producer.internal.reader.readScreen
import dev.tonholo.ssrcompose.producer.internal.scene.FrameTimeSource
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.internal.switcher.selectSwitches
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.yield

private val FRAME_INTERVAL = 16.milliseconds
private const val DEFAULT_MEASURING_ROUNDS = 4

/**
 * One screen of one session, hosted in a scene while something collects [frames].
 *
 * @param content the screen, as the server developer wrote it.
 * @param setup the size, density and direction the scene lays the screen out with, until [resize] gives another.
 * @param scaledTextScene the device's font scale curve and font scale, read in composition so a device change
 * recomposes the texts.
 * @param catalogVersion the session's catalog version. A screen with a component from another version's bridge is not
 * sent.
 * @param fonts the session's fonts, read on the scene thread with each read of the screen.
 * @param dispatcher creates, drives and closes the scene, and runs its effects. By default the producer's one scene
 * thread; a test may pass its own, which must run one thing at a time. One that resumes the screen inside the call
 * that wakes it, such as `Dispatchers.Unconfined`, is safe only when every state write is applied on that same thread:
 * [WatchedReads] wakes the screen under its observer's lock, and with writes applied on two threads that lock can
 * deadlock against the scene lock.
 * @param notifier tells the screen about state writes.
 * @param revisions numbers the documents sent.
 * @param frameTime gives the scene the time of each frame it renders.
 * @param framePause waits between two frames of a screen that keeps asking for frames, 16 ms by default.
 * @param measuringObserver hears about the measurements and triggers the screen had to ignore, and about the calls
 * that failed.
 * @param window the frames sent and not yet acknowledged. The screen reads and sends only while it has room.
 * @param applyContext writes the state that [contextChanged] announced. Called on the scene thread inside one mutable
 * snapshot, before the reports taken with that announcement.
 * @param applyDevice writes the device of a new setup where the screen reads it. Called on the scene thread inside one
 * mutable snapshot, before the first frame with that setup.
 * @param taskMarks added to every context the screen's coroutines run with on the scene thread. By default nothing
 * watches them.
 */
internal class LiveScreen(
    private val content: @Composable () -> Unit,
    setup: SceneSetup,
    private val textLayout: ServerTextLayout,
    private val scaledTextScene: () -> ScaledTextScene,
    private val catalogVersion: CatalogVersion,
    private val fonts: () -> ConsumerFonts,
    private val dispatcher: CoroutineDispatcher = sceneDispatcher,
    private val notifier: SnapshotNotifier = SnapshotNotifier.shared,
    private val revisions: Revisions = Revisions(),
    private val frameTime: FrameTimeSource = FrameTimeSource.Monotonic,
    private val framePause: suspend () -> Unit = { delay(FRAME_INTERVAL) },
    private val measuringObserver: MeasuringObserver = object : MeasuringObserver {},
    private val measuringRounds: Int = DEFAULT_MEASURING_ROUNDS,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val window: SendWindow = SendWindow(),
    private val applyContext: () -> Unit = {},
    private val applyDevice: (DeviceContext) -> Unit = {},
    private val taskMarks: CoroutineContext = EmptyCoroutineContext,
) {
    init {
        require(measuringRounds >= 0) { "measuringRounds must be non-negative: $measuringRounds" }
    }
    private val inputs = ScreenInputQueue(initial = setup)
    private val events = MeasuringEventQueue()

    internal val queuedMeasurementCount: Int get() = events.queuedMeasurements

    internal val queuedEventCount: Int get() = events.queuedEventCount

    /**
     * Lays the screen out for each collector and emits what it shows. It lays it out again whenever a state it reads
     * changes, an effect asks for a frame, a report from [measured] is applied to a component, [resize] gives another
     * setup, or [contextChanged] is called, but only while the window has room: after a frame is emitted, it waits for
     * [applied] to name that frame, takes reports meanwhile, and then renders once with the latest state. It emits a
     * frame when the document, whether it is pending or its font version differs, or a component it shows changed
     * in a way no frame has shown, as after [contextChanged]. Another screen's change renders this one only if this
     * one reads it. A switch given to [select] and a trigger given to [trigger] run without waiting for [applied],
     * switches first, and the screen renders before a trigger when something changed. A setup given to [resize] is
     * applied without waiting for [applied] too. While an effect keeps asking for frames, such as an animation, the
     * scene renders at most one frame per 16 ms. By default, a collector that falls behind gets the latest frame only.
     * The flow fails with the error of a composition or an effect that throws. The scene is closed when the flow
     * ends, however it ends.
     */
    fun frames(bufferCapacity: Int = Channel.CONFLATED): Flow<ScreenFrame> =
        channelFlow { host() }
            .buffer(capacity = bufferCapacity)
            .flowOn(dispatcher + taskMarks)

    /**
     * Gives the screen the size, density, layout direction and device of [setup], and keeps its state. Call it from any
     * thread. The screen applies it whole on its scene thread, in the order of this call among the calls to
     * [trigger], so of the setups given with no trigger between them, it takes the newest only. Another device makes
     * earlier reports stale. A size that Compose cannot hold as constraints fails [frames].
     */
    fun resize(setup: SceneSetup) = inputs.offerSetup(setup = setup)

    /**
     * Gives the screen what the device measured in the document it holds at [revision]. Call it from any thread. The
     * screen applies it on its scene thread before it renders again, so everything given before a render costs one
     * layout. A report that is applied to no component costs no layout. [components] is kept and read later on that
     * thread, so the caller must not change it. Only one collector of [frames] at a time takes the reports.
     *
     * @param revision at most the latest revision the session gave a `Screen` or a `ScreenPatch`.
     */
    fun measured(revision: Long, components: List<Measurement>) {
        events.offer(event = MeasuringEvent.Reported(revision = revision, components = components))
    }

    /**
     * Tells the screen the device is done with the frame at [revision], so it may send the next one. Call it from any
     * thread. A revision that is not waiting for an acknowledgement is ignored.
     *
     * @param shown whether the device showed that frame.
     */
    fun applied(revision: Long, shown: Boolean) {
        events.offer(event = MeasuringEvent.Applied(revision = revision, shown = shown))
    }

    /**
     * Says that something every component is measured with changed and is not in the setup, such as the app's fonts.
     * Call it from any thread, after the new values are where `applyContext` reads them. Before it renders again, the
     * screen raises the measuring context, which is part of every component's input, and calls `applyContext`, so
     * reports for what it showed before are stale.
     */
    fun contextChanged() {
        events.offer(event = MeasuringEvent.ContextChanged)
    }

    /**
     * Runs the remote click of [action] on the scene thread, when the latest frame sent offers it. Call it from any
     * thread. Triggers run in the order they are given, each with the setup given to [resize] before it.
     *
     * @return false when too many triggers wait, and this one is dropped.
     */
    fun trigger(action: ActionId): Boolean = inputs.offerTap(action = action)

    /** Selects the variant [variants] has for each switcher node id, all at once. Call it from any thread. */
    fun select(variants: Map<Int, Int>) = events.switches.offer(variants = variants)

    private suspend fun ProducerScope<ScreenFrame>.host() {
        val changes = Channel<Unit>(capacity = Channel.CONFLATED)
        launch(start = CoroutineStart.UNDISPATCHED) { notifier.applyWritesWhileWaiting() }
        val failEffects = CoroutineExceptionHandler { _, error -> changes.close(cause = error) }
        val wake: () -> Unit = { changes.trySend(Unit) }
        val setup = inputs.takeNewestSetup()
        Snapshot.withMutableSnapshot { applyDevice(setup.device) }
        ScreenScene(
            setup = setup,
            coroutineContext = dispatcher + taskMarks + failEffects,
            frameTime = frameTime,
            textLayout = textLayout,
            readScaledTextScene = scaledTextScene,
            onInvalidated = wake,
        ).use { scene ->
            scene.setContent(content = content)
            WatchedReads(onChanged = wake).use { reads ->
                sendChanges(scene = scene, reads = reads, changes = changes)
            }
        }
    }

    private suspend fun ProducerScope<ScreenFrame>.sendChanges(
        scene: ScreenScene,
        reads: WatchedReads,
        changes: Channel<Unit>,
    ): Nothing {
        val records = ComponentRecords()
        val rounds = MeasuringRounds(
            limitOffset = measuringRounds,
            clock = clock,
            observer = measuringObserver,
        )
        val numbering = FrameNumbering(revisions = revisions, records = records, rounds = rounds)
        val applier = ReportApplier(records = records, observer = measuringObserver, rounds = rounds, window = window)
        var markedHoles = emptyList<ComponentHole>()
        var measuringContext = 0L
        var offered = emptySet<ActionId>()
        while (true) {
            applier.cacheConfirmedMeasurements()
            markedHoles.requestMeasure()
            scene.render()
            val context = measuringContext
            val [reading, fontVersion] = reads.readWatched(scene = scene, records = records, context = context)
            numbering.frameToSend(read = reading.outcome, fontVersion = fontVersion)?.let { frame ->
                if (frame is ScreenFrame.Sent) {
                    applier.sent(frame = frame, measuringContext = context)
                    offered = frame.document.remoteActions()
                }
                send(element = frame)
            }
            markedHoles = reading.markedHoles
            val applySetup: (SceneSetup) -> Boolean = { setup ->
                if (setup.device != scene.setup.device) {
                    measuringContext++
                    Snapshot.withMutableSnapshot { applyDevice(setup.device) }
                }
                scene.applyIfNew(setup = setup) {
                    rounds.startNewChange(records = records, measuringContext = measuringContext)
                }
            }
            awaitWork(
                changes = changes,
                takeWork = {
                    val arrived = events.takeAll()
                    if (MeasuringEvent.ContextChanged in arrived) {
                        measuringContext++
                        Snapshot.withMutableSnapshot(block = applyContext)
                    }
                    val arrivedInputs = inputs.takeAll()
                    scene.selectSwitches(switches = events.switches.take())
                    val tookInputs = takeInputs(arrived = arrivedInputs, applySetup = applySetup) { action ->
                        scene.runClick(action = action, offered = offered, observer = measuringObserver)
                    }
                    val result = applier.apply(
                        events = arrived, density = scene.density, measuringContext = measuringContext,
                    )
                    result.shownRevision?.let { revision -> numbering.deviceShowed(revision = revision) }
                    result.correctionRevision?.let { revision -> numbering.deviceNeedsCorrection(revision = revision) }
                    tookInputs || result.needsARead
                },
                untilHoldRelease = rounds::untilRelease,
                hasOtherWork = { reads.haveChanged || scene.hasInvalidations() || inputs.hasSetupWaiting },
            )
        }
    }

    private fun WatchedReads.readWatched(
        scene: ScreenScene,
        records: ComponentRecords,
        context: Long,
    ): Pair<ScreenReading, FontBundleVersion?> = read {
        val held = fonts()
        scene.read { roots ->
            readScreen(
                roots = roots,
                density = scene.density,
                fontScaleCurve = scene.fontScaleCurve,
                catalogVersion = catalogVersion,
                measuringContext = context,
                fonts = held,
                isMeasured = records::isMeasured,
            )
        } to held.version
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun awaitWork(
        changes: Channel<Unit>,
        takeWork: suspend () -> Boolean,
        untilHoldRelease: () -> Duration?,
        hasOtherWork: () -> Boolean,
    ) {
        changes.dropLeftoverSignal()
        if (hasOtherWork()) framePause()
        var readOwed = false
        while (true) {
            readOwed = takeWork() || readOwed
            val canRead = window.hasRoom && !inputs.hasSetupWaiting
            if (canRead && (readOwed || hasOtherWork())) return
            val releaseAfter = untilHoldRelease()
            select {
                changes.onReceive { }
                events.onWake { }
                inputs.onWake { }
                if (releaseAfter != null) onTimeout(timeout = releaseAfter) { }
            }
        }
    }
}

private fun Channel<Unit>.dropLeftoverSignal() {
    tryReceive()
}

private fun List<ComponentHole>.requestMeasure() {
    if (isEmpty()) return
    Snapshot.withMutableSnapshot { forEach { hole -> hole.requestMeasure() } }
}

private inline fun ScreenScene.applyIfNew(setup: SceneSetup, onNewSetup: () -> Unit): Boolean {
    if (setup == this.setup) return false
    onNewSetup()
    resize(setup = setup)
    return true
}

/**
 * Takes each input on the screen as the ones before it left it, and says whether the screen has to be read again. After
 * each tap the other work of the scene thread gets its turn.
 */
private suspend fun takeInputs(
    arrived: List<ScreenInput>,
    applySetup: (SceneSetup) -> Boolean,
    runTap: (ActionId) -> Boolean,
): Boolean {
    var readOwed = false
    arrived.forEach { input ->
        when (input) {
            is ScreenInput.Resize -> readOwed = applySetup(input.setup) || readOwed
            is ScreenInput.Tap -> {
                readOwed = runTap(input.action) || readOwed
                yield()
            }
        }
    }
    return readOwed
}

private fun ScreenScene.runClick(action: ActionId, offered: Set<ActionId>, observer: MeasuringObserver): Boolean {
    Snapshot.sendApplyNotifications()
    val rendered = hasInvalidations()
    if (rendered) render()
    val call = read { roots -> findRemoteClick(roots = roots, action = action, offered = offered) }
    if (call == null) {
        observer.onActionIgnored(action = action)
        return rendered
    }
    val run = runInSnapshot(call = call)
    if (run is ActionRun.Failed) observer.onActionFailed(action = action, cause = run.cause)
    return true
}
