package dev.tonholo.ssrcompose.producer.testing

import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val GUARDED_THREAD_NAME = "scene-thread-test"
private val GUARD_TIMEOUT = 60.seconds
private val CANCEL_TIMEOUT = 70.seconds

/**
 * Runs [block] on a thread of its own, and fails with every thread's stack if it hangs.
 * If [block] is still running ten seconds later, `runTest` cancels it.
 */
internal fun withGuard(block: suspend CoroutineScope.() -> Unit) {
    val test = FutureTask {
        runTest(timeout = CANCEL_TIMEOUT) { withContext(context = Dispatchers.Default) { block() } }
    }
    Thread(test, GUARDED_THREAD_NAME).apply { isDaemon = true }.start()
    try {
        test.get(GUARD_TIMEOUT.inWholeSeconds, TimeUnit.SECONDS)
    } catch (timeout: TimeoutException) {
        dumpAllThreads()
        throw timeout
    } catch (failure: ExecutionException) {
        throw failure.cause ?: failure
    }
}

private fun dumpAllThreads() {
    val report = buildString {
        Thread.getAllStackTraces().forEach { [thread, frames] ->
            appendLine("Thread \"${thread.name}\" state=${thread.state}")
            frames.forEach { frame -> appendLine("    at $frame") }
        }
    }
    System.err.println(report)
}
