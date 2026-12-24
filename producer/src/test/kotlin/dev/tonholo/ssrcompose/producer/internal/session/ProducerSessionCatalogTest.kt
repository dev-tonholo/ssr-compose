package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.mutableStateOf
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest

private const val COMPONENT = "Card"
private val OTHER_CATALOG = CatalogVersion(value = "2")

class ProducerSessionCatalogTest {
    @Test
    fun `given a shown screen, when state places another catalog's component, then it stops and is disposed`() =
        runTest {
            // Arrange
            val isOther = mutableStateOf(value = false)
            val disposed = CompletableDeferred<Unit>()
            val producer = screenProducer(
                HOME to {
                    DisposeInto(disposed = disposed)
                    if (isOther.value) ConsumerComponent(catalogVersion = OTHER_CATALOG, name = COMPONENT)
                },
                DETAILS to {},
            )
            turbineScope {
                val events = producer.events.testIn(scope = backgroundScope)
                withClient(producer = producer) { client ->
                    val first = client.open(screen = HOME)
                    client.send(message = ConsumerMessage.ScreenApplied(revision = first.revision, shown = true))

                    // Act
                    isOther.value = true
                    val reply = client.awaitReply()
                    val event = events.awaitItem()

                    // Assert
                    assertUnavailable(actual = reply)
                    assertEquals(
                        expected = ProducerEvent.ComponentFromOtherCatalog(
                            component = COMPONENT,
                            screen = HOME,
                            session = CATALOG,
                            bridge = OTHER_CATALOG,
                        ),
                        actual = event,
                    )
                    disposed.awaitCompleted()
                    assertEquals(expected = DETAILS, actual = client.open(screen = DETAILS).screen)
                }
                events.cancel()
            }
        }
}
