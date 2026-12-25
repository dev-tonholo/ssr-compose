package dev.tonholo.ssrcompose.producer.load

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.memory.LARGE_SCREEN_ROWS

internal const val LOAD_CATALOG = "1"

/** The producer of one run, with the screens of the load test and a counter that every rows screen shows. */
internal class LoadProducer {
    private val counter = mutableIntStateOf(value = 0)

    val producer: Producer = Producer {
        catalog(version = LOAD_CATALOG) {
            screen(name = LoadScreen.Rows.label) { RowsScreen(counter = { CounterText(count = counter.intValue) }) }
            screen(name = LoadScreen.Rows1000.label) {
                RowsScreen(counter = { CounterText(count = counter.intValue) }, rows = LARGE_SCREEN_ROWS)
            }
            screen(name = LoadScreen.Empty.label) {}
        }
    }

    /** Writes the counter once and returns the value it has then. */
    fun countUp(): Int = Snapshot.withMutableSnapshot { ++counter.intValue }
}
