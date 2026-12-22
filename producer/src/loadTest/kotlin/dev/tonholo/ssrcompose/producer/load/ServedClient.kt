package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private val testLimit = 10.seconds

/** Runs [block] while [producer] serves [client], on real threads and in real time. */
internal suspend fun <T> served(
    producer: Producer,
    client: LoadClient,
    connection: Connection = client,
    block: suspend () -> T,
): T =
    withContext(context = Dispatchers.Default) {
        val session = launch { producer.serve(connection = connection) }
        client.introduce()
        try {
            withTimeout(timeout = testLimit) { block() }
        } finally {
            client.close()
            session.cancelAndJoin()
        }
    }
