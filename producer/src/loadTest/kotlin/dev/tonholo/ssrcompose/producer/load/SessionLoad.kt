package dev.tonholo.ssrcompose.producer.load

import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs the load test with the arguments of [LoadSettings.parse] and exits with the status of [LoadRun.run]. Start it
 * with the `loadTest` task, which fixes the heap and touches it up front.
 */
suspend fun main(arguments: Array<String>) {
    val run = LoadRun(
        settings = LoadSettings.parse(arguments = arguments.toList()),
        producer = LoadProducer().producer,
        print = ::printNow,
    )
    exitProcess(withContext(context = Dispatchers.Default) { run.run() })
}

private fun printNow(line: String) {
    println(line)
    System.out.flush()
}
