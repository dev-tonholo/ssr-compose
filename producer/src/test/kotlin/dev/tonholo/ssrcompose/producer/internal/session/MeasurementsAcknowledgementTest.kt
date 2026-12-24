package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.TestTimeSource
import kotlinx.coroutines.flow.MutableSharedFlow

private const val MEASUREMENTS_PER_SECOND = 10
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val SIDE = 10f

class MeasurementsAcknowledgementTest {
    private val measurements = Measurements(
        perSecond = MEASUREMENTS_PER_SECOND,
        clock = TestTimeSource(),
        deviceChanges = DeviceChanges(
            consumer = Consumer(
                device = testDevice(),
                app = AppIdentity(version = "1.0.0", variant = "release"),
                catalogVersion = CatalogVersion(value = "1"),
            ),
            events = MutableSharedFlow(),
            budget = TriggerBudget(perSecond = MEASUREMENTS_PER_SECOND, timeSource = TestTimeSource()),
        ),
    )
    private val screen = FakeAcknowledgementTarget()

    @Test
    fun `given a frame sent, when its acknowledgement arrives twice, then the screen is told once`() {
        // Arrange
        measurements.sending(frame = sentFrame(revision = FIRST_REVISION))

        // Act
        repeat(times = 2) { measurements.applied(screen = screen, message = applied(revision = FIRST_REVISION)) }

        // Assert
        assertEquals(expected = listOf(FIRST_REVISION), actual = screen.told)
    }

    @Test
    fun `given each frame acknowledged once, when another is sent, then the screen is told again`() {
        // Arrange
        measurements.sending(frame = sentFrame(revision = FIRST_REVISION))
        measurements.applied(screen = screen, message = applied(revision = FIRST_REVISION))
        measurements.sending(frame = sentFrame(revision = SECOND_REVISION))

        // Act
        measurements.applied(screen = screen, message = applied(revision = SECOND_REVISION))

        // Assert
        assertEquals(expected = listOf(FIRST_REVISION, SECOND_REVISION), actual = screen.told)
    }

    @Test
    fun `given a frame of a screen that closed, when its acknowledgement arrives for the next screen, then it is dropped`() {
        // Arrange
        measurements.sending(frame = sentFrame(revision = FIRST_REVISION))
        measurements.openingScreen()

        // Act
        measurements.applied(screen = screen, message = applied(revision = FIRST_REVISION))

        // Assert
        assertEquals(expected = emptyList(), actual = screen.told)
    }
}

private class FakeAcknowledgementTarget : AcknowledgementTarget {
    val told = mutableListOf<Long>()

    override fun applied(message: ConsumerMessage.ScreenApplied) {
        told += message.revision
    }
}

private fun applied(revision: Long) = ConsumerMessage.ScreenApplied(revision = revision, shown = true)

private fun sentFrame(revision: Long) = ScreenFrame.Sent(
    revision = revision,
    document = ScreenDocument(
        root = DocumentNode.Box(id = 0, x = 0f, y = 0f, width = SIDE, height = SIDE, children = emptyList()),
    ),
    pending = false,
    fontVersion = null,
)
