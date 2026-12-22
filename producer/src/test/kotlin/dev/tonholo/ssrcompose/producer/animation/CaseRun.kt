package dev.tonholo.ssrcompose.producer.animation

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import dev.tonholo.ssrcompose.producer.testing.texts
import java.lang.management.ManagementFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource.Monotonic.ValueTimeMark
import kotlin.time.TimeSource.Monotonic.markNow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private val WRITE_INTERVAL = 200.milliseconds
private val SESSION_INTERVAL = 1.seconds
private const val TEXTS_PER_ROW = 2
private const val TITLE_TEXTS = 1

private data class Arrival(val write: Int, val at: ValueTimeMark)

private class Reading(val at: ValueTimeMark, val busy: Duration, val collecting: Duration)

private class Window(
    val start: Reading,
    val end: Reading,
    val frames: List<ScreenFrames>,
    val writes: Latencies,
    val firstScreens: Latencies,
)

private class Client(
    private val session: LoadSession,
    private val receiving: Job,
    private val documents: DocumentLog,
) {
    suspend fun stop() {
        receiving.cancelAndJoin()
        session.close()
    }

    /** Call it after [stop], when every document that arrived in the window is decoded. */
    fun documentsIn(window: Window): Int = documents.countBetween(start = window.start.at, end = window.end.at)
}

/** Opens the screens of one [case], lets them warm up, measures for the scenario's length and closes them. */
internal class CaseRun(private val scenario: AnimationScenario, private val case: AnimationCase) {
    private val written: MutableIntState = mutableIntStateOf(value = 0)
    private val frames = FrameLog()
    private val scene = SceneBusyDispatcher()
    private val producer = loadProducer(
        screens = AnimationScreens(rows = scenario.rows, written = written, frames = frames).byName(),
        sceneContext = scene,
    )
    private val arrivals = MutableStateFlow<List<Arrival>>(emptyList())

    suspend fun measure(): CaseResult = coroutineScope {
        val quiet = openSession(screen = QUIET_SCREEN, ackDelay = Duration.ZERO)
        val animating = List(case.screens) { openSession(screen = case.kind.label, ackDelay = case.ackDelay) }
        delay(duration = scenario.warmup)
        val window = window()
        (animating + quiet).forEach { it.stop() }
        CaseResult(
            case = case,
            length = window.end.at - window.start.at,
            frames = window.frames,
            documents = animating.sumOf { it.documentsIn(window = window) },
            writes = window.writes,
            firstScreens = window.firstScreens,
            busy = window.end.busy - window.start.busy,
            collecting = window.end.collecting - window.start.collecting,
        )
    }

    private suspend fun CoroutineScope.openSession(screen: String, ackDelay: Duration): Client {
        val session = LoadSession(producer = producer, scope = this, ackDelay = ackDelay)
        val first = session.open(screen = screen)
        checkAllRows(received = first)
        val documents = DocumentLog()
        val receiving = launch {
            var latest = first
            while (true) {
                documents.arrived(at = latest.at)
                if (screen == QUIET_SCREEN) arrivals.update { it + arrivalOf(received = latest) }
                session.acknowledge(received = latest)
                latest = session.receive()
            }
        }
        return Client(session = session, receiving = receiving, documents = documents)
    }

    private fun arrivalOf(received: Received): Arrival {
        val title = received.screen.content.root.texts().first()
        return Arrival(write = title.removePrefix(WRITE_PREFIX).toInt(), at = received.at)
    }

    private suspend fun CoroutineScope.window(): Window {
        val start = withContext(context = scene) { reading().also { frames.start(at = it.at) } }
        val writes = async { writeEveryInterval(from = start.at) }
        val opens = openEveryInterval(from = start.at)
        delay(duration = scenario.length - start.at.elapsedNow())
        val [end, rendered] = withContext(context = scene) { reading().let { it to frames.stop(at = it.at) } }
        return Window(
            start = start,
            end = end,
            frames = rendered,
            writes = waits(writes = writes.await()).latencies(),
            firstScreens = opens.awaitAll().latencies(),
        )
    }

    private fun reading() = Reading(at = markNow(), busy = scene.busy, collecting = collectionTime())

    private suspend fun writeEveryInterval(from: ValueTimeMark): List<Pair<Int, ValueTimeMark>> {
        val writes = mutableListOf<Pair<Int, ValueTimeMark>>()
        while (from.elapsedNow() < scenario.length) {
            val write = written.intValue + 1
            writes += write to markNow()
            written.intValue = write
            delay(duration = WRITE_INTERVAL)
        }
        return writes
    }

    private suspend fun CoroutineScope.openEveryInterval(from: ValueTimeMark): List<Deferred<Duration>> {
        val opens = mutableListOf<Deferred<Duration>>()
        while (from.elapsedNow() < scenario.length) {
            opens += async { firstScreen() }
            delay(duration = SESSION_INTERVAL)
        }
        return opens
    }

    private suspend fun CoroutineScope.firstScreen(): Duration {
        val start = markNow()
        val session = LoadSession(producer = producer, scope = this, ackDelay = Duration.ZERO)
        val received = session.open(screen = NEW_SCREEN)
        val wait = received.at - start
        checkAllRows(received = received)
        session.close()
        return wait
    }

    /** The wait from each write to the first document that shows it or a later one. */
    private suspend fun waits(writes: List<Pair<Int, ValueTimeMark>>): List<Duration> {
        val last = writes.last().first
        val all = withTimeout(timeout = ANSWER_TIMEOUT) {
            arrivals.first { shown -> shown.lastOrNull()?.let { it.write >= last } == true }
        }
        return writes.map { [write, at] -> all.first { it.write >= write }.at - at }
    }

    private fun checkAllRows(received: Received) {
        val texts = received.screen.content.root.texts().size
        check(texts == scenario.rows * TEXTS_PER_ROW + TITLE_TEXTS) { "The document holds $texts texts" }
    }

    private fun collectionTime(): Duration =
        ManagementFactory.getGarbageCollectorMXBeans().sumOf { it.collectionTime }.milliseconds
}
