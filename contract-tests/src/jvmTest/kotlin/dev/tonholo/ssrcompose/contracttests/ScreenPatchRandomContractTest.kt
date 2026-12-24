package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private val SEEDS = listOf(1, 2, 3)
private const val FRAMES = 16
private const val EVERY_PATCH = 1
private const val EVERY_FOURTH_PATCH = 4
private const val ONE_REPORT_PER_SECOND = 1
private const val FIRST_ROWS = 8
private const val CARD = "Card"
private const val CONTENT = "content"
private const val CARD_SLOT_WIDTH_DP = 100f
private const val GROWTH_DP = 4f
private const val GROWS_EVERY = 3
private const val CONFIRMS_IN = 4
private const val KINDS_OF_CHANGE = 6

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenPatchRandomContractTest {
    @Test
    fun `given random changes and reports, when each is answered, then both sides hold equal documents`() = runTest {
        // Arrange
        val runs = SEEDS.flatMap { seed ->
            listOf(EVERY_PATCH, EVERY_FOURTH_PATCH).map { every -> RandomRun(seed = seed, comparedEvery = every) }
        }

        // Act
        runs.forEach { run -> serveRandomChanges(run = run) }

        // Assert
        runs.forEach { run ->
            run.held.forEach { [revision, documents] ->
                val [server, device] = documents
                assertEquals(expected = server, actual = device, message = "$run, revision $revision")
            }
        }
        assertTrue(actual = runs.sumOf { run -> run.patches } >= FRAMES, message = "too few patches were compared")
        assertTrue(actual = runs.sumOf { run -> run.patchesAfterDeclined } > 0, message = "none after a declined one")
        assertTrue(actual = runs.sumOf { run -> run.heldReports } > 0, message = "no report was held back")
    }
}

/**
 * What one seeded run saw: for each compared revision, the server's document and the one the device holds. Comparing a
 * patch makes the producer start again from a whole screen, so a run with a larger [comparedEvery] has longer chains.
 */
private data class RandomRun(val seed: Int, val comparedEvery: Int) {
    val held = mutableMapOf<Long, Pair<ScreenDocument, ScreenDocument>>()
    var patches = 0
    var patchesAfterDeclined = 0
    var heldReports = 0
}

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.serveRandomChanges(run: RandomRun) {
    val random = Random(seed = run.seed)
    val server = RandomServer()
    lateinit var truth: WholeOfSomePatches
    withSession(
        producer = limitedProducer(measurementsPerSecond = ONE_REPORT_PER_SECOND) { server.Screen() },
        clock = testScheduler.timeSource,
        serverSide = { connection ->
            WholeOfSomePatches(delegate = connection, every = run.comparedEvery).also { truth = it }
        },
    ) { session ->
        var frame = session.awaitFrameAfter(revision = 0L)
        run.record(frame = frame, truth = truth)
        repeat(times = FRAMES) {
            val answered = frame
            server.change(random = random)
            session.answer(frame = answered, random = random)
            frame = session.awaitFrameAfter(revision = answered.revision)
            run.record(frame = frame, truth = truth)
            if (isReportHeld(answered = answered, next = frame)) run.heldReports++
        }
        run.patches = truth.patches.value
        run.patchesAfterDeclined = truth.patchesAfterDeclined.value
    }
}

private fun RandomRun.record(frame: Frame, truth: WholeOfSomePatches) {
    truth.documents.value[frame.revision]?.let { document -> held[frame.revision] = document to frame.document }
}

private class Frame(val revision: Long, val document: ScreenDocument, val isPending: Boolean) {
    val counter: DocumentNode.Component
        get() = document.root.components().first { node -> node.name == PATCH_COUNTER }
}

/** Whether the app reported the counter's size for [answered] and the server built [next] without it. */
private fun isReportHeld(answered: Frame, next: Frame): Boolean =
    answered.isPending && next.counter.values == answered.counter.values && !next.counter.measured

private suspend fun ConsumerSession.awaitFrameAfter(revision: Long): Frame =
    state.combine(flow = pendingDocument) { current, pending ->
        when {
            pending != null && pending.revision > revision ->
                Frame(revision = pending.revision, document = pending.document, isPending = true)
            current is SessionState.Showing && current.revision > revision ->
                Frame(revision = current.revision, document = current.document, isPending = false)
            else -> current as? SessionState.Problem
        }
    }.first { found -> found != null }.let { found -> assertIs<Frame>(value = found) }

/**
 * Answers [frame] as an app would. A pending one is shown only when every component already has the size the app
 * measures, and then not always.
 */
private fun ConsumerSession.answer(frame: Frame, random: Random) {
    if (!frame.isPending) {
        reportHandled(revision = frame.revision, shown = true)
        return
    }
    val components = frame.document.root.components()
    val sizes = components.map { node -> node.size() }
    reportMeasurements(revision = frame.revision, components = sizes)
    val isShown = components.zip(other = sizes).all { [node, size] -> node.holds(size = size) } &&
        random.nextInt(until = CONFIRMS_IN) != 0
    if (isShown) confirmPending(revision = frame.revision)
    reportHandled(revision = frame.revision, shown = isShown)
}

/** The size the app gives a component. A counter grows with some of its counts. */
private fun DocumentNode.Component.size(): Measurement {
    val count = (values[PATCH_COUNT_PARAM] as? DataValue.WholeNumber)?.value ?: 0L
    val growth = if (count % GROWS_EVERY == 0L) GROWTH_DP else 0f
    return Measurement(
        id = id,
        width = PATCH_COMPONENT_WIDTH_DP,
        height = PATCH_COMPONENT_HEIGHT_DP + growth,
        slots = slots.keys.associateWith { SlotSpace(maxWidth = CARD_SLOT_WIDTH_DP, maxHeight = null) },
    )
}

private fun DocumentNode.Component.holds(size: Measurement): Boolean =
    width == size.width && height == size.height && slots.all { [name, slot] -> slot.space == size.slots[name] }

/** Rows with keys, a component with a count, and a component with a text in its slot. */
private class RandomServer {
    private var rows by mutableStateOf(value = List(size = FIRST_ROWS) { row -> row to "Row $row" })
    private var step by mutableIntStateOf(value = 0)
    private var count by mutableIntStateOf(value = 1)
    private var slotText by mutableIntStateOf(value = 0)

    fun change(random: Random) = Snapshot.withMutableSnapshot {
        step++
        val at = random.nextInt(until = rows.size)
        val added = FIRST_ROWS + step to "Added $step"
        when (random.nextInt(until = KINDS_OF_CHANGE)) {
            0 -> rows = rows.toMutableList().apply { set(index = at, element = get(index = at).first to "At $step") }
            1 -> rows = rows.toMutableList().apply { add(index = at, element = added) }
            2 if rows.size > 1 -> rows = rows.filterIndexed { index, _ -> index != at }
            2 -> Unit
            3 -> rows = rows.toMutableList().apply { add(element = removeAt(index = at)) }
            4 -> slotText++
            else -> count++
        }
    }

    @Composable
    fun Screen() {
        val version = CatalogVersion(value = CATALOG)
        Column {
            ServerText(text = "Step $step")
            ConsumerComponent(
                catalogVersion = version,
                name = PATCH_COUNTER,
                values = mapOf(PATCH_COUNT_PARAM to DataValue.WholeNumber(value = count.toLong())),
            )
            ConsumerComponent(
                catalogVersion = version,
                name = CARD,
                slots = mapOf(CONTENT to { ServerText(text = "Slot $slotText") }),
            )
            rows.forEach { [id, text] -> key(id) { ServerText(text = text) } }
        }
    }
}

/**
 * Wraps the producer's end and asks for one in [every] patches as a whole screen before the app gets it, so that
 * [documents] holds what the server has for that revision. The app still gets each patch.
 */
private class WholeOfSomePatches(private val delegate: Connection, private val every: Int) : Connection by delegate {
    private val refusals = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    private var heldBack: Pair<Long, ByteArray>? = null
    val documents = MutableStateFlow(value = emptyMap<Long, ScreenDocument>())
    val patches = MutableStateFlow(value = 0)
    val patchesAfterDeclined = MutableStateFlow(value = 0)

    override val incoming: Flow<ByteArray> = merge(delegate.incoming, refusals.receiveAsFlow())

    override suspend fun send(frame: ByteArray) {
        when (val message = CODEC.decodeProducerMessage(frame = frame)) {
            is ProducerMessage.ScreenPatch -> {
                patches.update { count -> count + 1 }
                if (message.base < message.revision - 1) patchesAfterDeclined.update { count -> count + 1 }
                val isCompared = patches.value % every == 0
                if (isCompared) askWhole(patch = message, frame = frame) else delegate.send(frame = frame)
            }
            is ProducerMessage.Screen -> {
                documents.update { known -> known + (message.revision to message.content) }
                val patch = heldBack?.takeIf { [revision, _] -> revision == message.revision }
                heldBack = null
                delegate.send(frame = patch?.second ?: frame)
            }
            else -> delegate.send(frame = frame)
        }
    }

    private fun askWhole(patch: ProducerMessage.ScreenPatch, frame: ByteArray) {
        heldBack = patch.revision to frame
        val refusal = ConsumerMessage.PatchNotApplied(revision = patch.revision)
        refusals.trySend(element = CODEC.encode(message = refusal))
    }
}
