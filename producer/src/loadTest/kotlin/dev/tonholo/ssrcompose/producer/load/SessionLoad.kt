package dev.tonholo.ssrcompose.producer.load

import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Opens real sessions in stages and prints the memory after each. The arguments are those of [LoadSettings.parse]. It
 * exits with 0 when every check passed, 1 when one failed and 3 when the machine ran low on memory. Run it with the
 * heap fixed and touched up front, as the `loadTest` task does.
 */
suspend fun main(arguments: Array<String>) {
    val settings = LoadSettings.parse(arguments = arguments.toList())
    settings.guard.startWatching()
    val load = LoadProducer()
    val run = LoadRun(
        settings = settings,
        producer = load.producer,
        countUp = load::countUp,
        stages = MemoryStages(),
        host = MachineHost(guard = settings.guard),
        report = LoadReport(print = ::printNow),
    )
    exitProcess(withContext(context = Dispatchers.Default) { run.run() })
}

private fun printNow(line: String) {
    println(line)
    System.out.flush()
}
