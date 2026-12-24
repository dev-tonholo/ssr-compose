package dev.tonholo.ssrcompose.producer.probe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.internal.session.HOME
import dev.tonholo.ssrcompose.producer.internal.session.screenProducer
import dev.tonholo.ssrcompose.producer.internal.session.withClient
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Probe only: a real session on the real scene thread, whose screen replaces its rows again and again. */
internal class SessionProbeTest {
    @Test
    fun `given a session whose screen replaces its rows, when it fails, then record what survives`() = runTest(timeout = 15.minutes) {
        // Arrange
        val seconds = System.getenv("PROBE_SECONDS")?.toLong() ?: 0L
        if (seconds == 0L) return@runTest
        val deadline = System.nanoTime() + seconds * 1_000_000_000
        val log = StringBuilder()
        var generation by mutableIntStateOf(value = 0)
        val ticks = AtomicInteger()
        val disposed = AtomicInteger()
        val composed = AtomicInteger()
        var failures = 0
        var sessions = 0
        var frames = 0
        val screen: @Composable () -> Unit = {
            LaunchedEffect(Unit) {
                while (true) {
                    delay(timeMillis = 10)
                    ticks.incrementAndGet()
                }
            }
            DisposableEffect(Unit) {
                composed.incrementAndGet()
                onDispose { disposed.incrementAndGet() }
            }
            ScaledBasicText(text = "generation $generation", style = robotoStyle(sizeSp = 16))
            Column {
                repeat(times = 30_000) { Box(modifier = Modifier.size(size = 1.dp)) }
            }
            Column {
                Box(modifier = Modifier.size(size = if (generation % 2 == 0) 4.dp else 5.dp))
                key(generation) {
                    repeat(times = 200) { row ->
                        val gate = if (row == 0) gateOnPlace else Modifier
                        Box(modifier = gate.size(size = 10.dp))
                    }
                }
            }
        }
        val producer = screenProducer(HOME to screen)

        // Act
        while (System.nanoTime() < deadline && failures < 3) {
            sessions++
            withClient(producer = producer) { client ->
                var stopped: ProducerEvent.ScreenStopped? = null
                val watching = backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                    stopped = producer.events.first { it is ProducerEvent.ScreenStopped } as ProducerEvent.ScreenStopped
                }
                client.request(screen = HOME)
                var steps = 0
                while (steps < 40) {
                    val reply = client.awaitReply()
                    if (reply !is ProducerMessage.Screen) {
                        failures++
                        log.appendLine("session $sessions step $steps reply=$reply")
                        testScheduler.runCurrent()
                        val before = ticks.get()
                        realDelay(millis = 500)
                        log.appendLine("effect ticks 500 ms after the failure: ${ticks.get() - before}")
                        log.appendLine("disposed=${disposed.get()} of ${composed.get()} compositions")
                        log.appendLine(stopped?.cause?.stackTraceToString())
                        stopped?.cause?.suppressed?.forEach { log.appendLine("suppressed: ${it.stackTraceToString()}") }
                        client.request(screen = HOME)
                        val again = client.awaitReply()
                        log.appendLine("same session opens the screen again: ${again.javaClass.simpleName}")
                        break
                    }
                    frames++
                    steps++
                    client.send(message = ConsumerMessage.ScreenApplied(revision = reply.revision, shown = true))
                    Snapshot.withMutableSnapshot { generation++ }
                }
                watching.cancel()
            }
        }
        val before = ticks.get()
        realDelay(millis = 500)
        val sceneAlive = withContext(context = Dispatchers.Default) {
            withTimeoutOrNull(timeMillis = 5_000) { withContext(sceneDispatcher) { true } } ?: false
        }

        // Assert
        log.appendLine("sessions=$sessions frames=$frames failures=$failures mode=${IndexProbe.mode}")
        log.appendLine("ticks in 500 ms after all sessions ended: ${ticks.get() - before} composed=${composed.get()} disposed=${disposed.get()}")
        log.appendLine("scene thread alive=$sceneAlive")
        IndexProbe.counts.forEach { (key, count) -> log.appendLine("${count.get()} x $key") }
        java.io.File(System.getenv("PROBE_OUT")).writeText(text = log.toString())
    }

    private suspend fun realDelay(millis: Long) = withContext(context = Dispatchers.Default) { delay(millis) }

    private val gateOnPlace = Modifier.layout { measurable, limits ->
        val placeable = measurable.measure(limits)
        layout(placeable.width, placeable.height) {
            if (System.getenv("PROBE_NOGATE") == null) IndexProbe.awaitCallback()
            placeable.place(0, 0)
        }
    }
}
