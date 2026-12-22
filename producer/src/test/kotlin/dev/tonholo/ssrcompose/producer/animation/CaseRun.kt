package dev.tonholo.ssrcompose.producer.animation

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import dev.tonholo.ssrcompose.producer.DefaultProducer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.internal.session.CATALOG
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import dev.tonholo.ssrcompose.producer.testing.testServerTextLayout
import java.lang.management.ManagementFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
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
import kotlinx.coroutines.withTimeout

private val WRITE_INTERVAL = 200.milliseconds
private val SESSION_INTERVAL = 1.seconds
private val ANSWER_TIMEOUT = 2.minutes
private const val TEXTS_PER_ROW = 2
private const val TITLE_TEXTS = 1

private data class Arrival(val write: Int, val at: ValueTimeMark)

/** Opens the screens of one [case], lets them warm up, measures for the scenario's length and closes them. */
internal class CaseRun(private val scenario: AnimationScenario, private val case: AnimationCase) {
    private val written: MutableIntState = mutableIntStateOf(value = 0)
    private val frames = FrameLog()
    private val scene = SceneBusyDispatcher()
    private val producer = producer()
    private val arrivals = MutableStateFlow<List<Arrival>>(emptyList())
    private val documents = MutableStateFlow(0)

    suspend fun measure(): CaseResult = coroutineScope {
        val quiet = openSession(screen = QUIET_SCREEN)
        val animating = List(case.screens) { openSession(screen = case.kind.label) }
        delay(duration = scenario.warmup)
        val result = window()
        (animating + quiet).forEach { (session, receiving) ->
            receiving.cancelAndJoin()
            session.close()
        }
        result
    }

    private suspend fun CoroutineScope.openSession(screen: String): Pair<LoadSession, Job> {
        val session = LoadSession(producer = producer, scope = this, ackDelay = case.ackDelay)
        session.open(screen = screen)
        val first = withTimeout(timeout = ANSWER_TIMEOUT) { session.receive() }
        checkAllRows(received = first)
        record(screen = screen, received = first)
        val receiving = launch {
            var latest = first
            while (true) {
                session.acknowledge(received = latest)
                latest = session.receive()
                record(screen = screen, received = latest)
            }
        }
        return session to receiving
    }

    private fun record(screen: String, received: Received) {
        if (screen == QUIET_SCREEN) {
            val title = received.screen.content.root.texts().first()
            val arrival = Arrival(write = title.removePrefix(WRITE_PREFIX).toInt(), at = received.at)
            arrivals.update { it + arrival }
        } else {
            documents.update { it + 1 }
        }
    }

    private suspend fun CoroutineScope.window(): CaseResult {
        val from = markNow()
        val busyBefore = scene.busy
        val collectedBefore = collectionTime()
        val documentsBefore = documents.value
        frames.start(at = from)
        val writes = async { writeEveryInterval(from = from) }
        val opens = openEveryInterval(from = from)
        delay(duration = scenario.length - from.elapsedNow())
        val length = from.elapsedNow()
        val busy = scene.busy - busyBefore
        val collecting = collectionTime() - collectedBefore
        val sent = documents.value - documentsBefore
        val rendered = frames.stop()
        check(case.screens == 0 || rendered.sumOf { it.count } > 0) { "No animating screen got a frame: $case" }
        check((case.kind == AnimationKind.Text) == (sent > 0) || case.screens == 0) {
            "$case sent $sent documents"
        }
        return CaseResult(
            case = case,
            length = length,
            frames = rendered,
            documents = sent,
            writes = waits(writes = writes.await()).latencies(),
            firstScreens = opens.awaitAll().latencies(),
            busy = busy,
            collecting = collecting,
        )
    }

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
        val session = LoadSession(producer = producer, scope = this, ackDelay = case.ackDelay)
        session.open(screen = NEW_SCREEN)
        val received = withTimeout(timeout = ANSWER_TIMEOUT) { session.receive() }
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

    private fun producer(): Producer {
        val screens = AnimationScreens(rows = scenario.rows, written = written, frames = frames).byName()
        return DefaultProducer(
            registration = Registration(
                screens = ScreenRegistry(screens = mapOf(CATALOG to screens)),
                contractVersions = setOf(screenIntroduction().contractVersion),
                fontVersions = emptySet(),
            ),
            limits = ProducerLimits(),
            environment = ProducerEnvironment(
                textLayout = testServerTextLayout(),
                codecs = mapOf(screenIntroduction().contractVersion to CODEC),
                sceneContext = scene,
            ),
        )
    }
}
