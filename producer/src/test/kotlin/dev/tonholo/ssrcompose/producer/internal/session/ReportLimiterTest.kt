package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.DeviceChanged
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ViewportChanged
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlin.time.TimeMark
import kotlin.time.TimeSource

class ReportLimiterTest {
    private val clock = TestTimeSource()
    private val limiter = ReportLimiter(perSecond = MESSAGES_PER_SECOND, clock = clock)

    @Test
    fun `given 31 messages in one window, when the next window starts, then the merged latest of each comes out`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID, SECOND_ID))
        val withinLimit = List(MESSAGES_PER_SECOND) { index ->
            measured(revision = REVISION, size(id = FIRST_ID, height = index.toFloat()))
        }
        val overLimit = measured(
            revision = REVISION,
            size(id = FIRST_ID, height = LATEST_HEIGHT),
            size(id = SECOND_ID, height = OTHER_HEIGHT),
        )

        // Act
        val passed = withinLimit.flatMap { limiter.offer(message = it) }
        val atOnce = limiter.offer(message = overLimit)
        clock += WINDOW - TICK
        val beforeNextWindow = limiter.takeDue()
        clock += TICK
        val atNextWindow = limiter.takeDue()
        clock += WINDOW
        val afterwards = limiter.takeDue()

        // Assert
        assertEquals(expected = withinLimit.map { reportOf(message = it) }, actual = passed)
        assertEquals(expected = emptyList(), actual = atOnce)
        assertEquals(expected = emptyList(), actual = beforeNextWindow)
        val merged = atNextWindow.singleOrNull() as? LimitedReport.Measured
        assertEquals(expected = overLimit.revision, actual = merged?.revision)
        assertEquals(expected = overLimit.components.toSet(), actual = merged?.components?.toSet())
        assertEquals(expected = emptyList(), actual = afterwards)
    }

    @Test
    fun `given a held value is overdue, when a new message arrives, then the held one comes out first`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID))
        repeat(times = MESSAGES_PER_SECOND) {
            limiter.offer(message = measured(revision = REVISION, size(id = FIRST_ID, height = it.toFloat())))
        }
        val held = measured(revision = REVISION, size(id = FIRST_ID, height = OTHER_HEIGHT))
        val next = measured(revision = REVISION, size(id = FIRST_ID, height = LATEST_HEIGHT))
        limiter.offer(message = held)
        clock += WINDOW

        // Act
        val result = limiter.offer(message = next)

        // Assert
        assertEquals(expected = listOf(reportOf(message = held), reportOf(message = next)), actual = result)
    }

    @Test
    fun `given a busy window and nothing held, when the next window starts, then 30 more pass at once`() {
        // Arrange
        val messages = List(MESSAGES_PER_SECOND) {
            measured(revision = REVISION, size(id = FIRST_ID, height = it.toFloat()))
        }
        messages.forEach { limiter.offer(message = it) }
        clock += WINDOW

        // Act
        val passed = messages.flatMap { limiter.offer(message = it) }

        // Assert
        assertEquals(expected = messages.map { reportOf(message = it) }, actual = passed)
    }

    @Test
    fun `given a window ended with nothing held, when asked what is due, then no window starts`() {
        // Arrange
        val message = measured(revision = REVISION, size(id = FIRST_ID, height = LATEST_HEIGHT))
        limiter.offer(message = message)
        clock += WINDOW
        limiter.takeDue()
        clock += WINDOW / 2
        repeat(times = MESSAGES_PER_SECOND) { limiter.offer(message = message) }
        clock += WINDOW / 2

        // Act
        val result = limiter.offer(message = message)

        // Assert
        assertEquals(expected = emptyList(), actual = result)
    }

    @Test
    fun `given the limit is used up, when several viewports arrive, then only the latest one comes out`() {
        // Arrange
        useUpTheLimit()

        // Act
        val atOnce = listOf(OTHER_HEIGHT, LATEST_HEIGHT).flatMap {
            limiter.offer(message = viewportChanged(height = it))
        }
        clock += WINDOW
        val atNextWindow = limiter.takeDue()
        clock += WINDOW
        val afterwards = limiter.takeDue()

        // Assert
        assertEquals(expected = emptyList(), actual = atOnce)
        assertEquals(
            expected = listOf<LimitedReport>(LimitedReport.ViewportSet(viewport = viewport(height = LATEST_HEIGHT))),
            actual = atNextWindow,
        )
        assertEquals(expected = emptyList(), actual = afterwards)
    }

    @Test
    fun `given the limit is used up, when two revisions name components, then each keeps its own revision`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID, SECOND_ID))
        useUpTheLimit()
        val first = size(id = FIRST_ID, height = LATEST_HEIGHT)
        val second = size(id = SECOND_ID, height = OTHER_HEIGHT)

        // Act
        limiter.offer(message = measured(revision = REVISION, first, size(id = SECOND_ID, height = LATEST_HEIGHT)))
        limiter.offer(message = measured(revision = NEXT_REVISION, second))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(
            expected = setOf<LimitedReport>(
                LimitedReport.Measured(revision = REVISION, components = listOf(first)),
                LimitedReport.Measured(revision = NEXT_REVISION, components = listOf(second)),
            ),
            actual = atNextWindow.toSet(),
        )
    }

    @Test
    fun `given a device naming new ids in every message, when the window ends, then only shown ids come out`() {
        // Arrange
        val shown = (1..SHOWN_COMPONENTS).toSet()
        limiter.showing(components = shown.associateWith { emptySet() })
        useUpTheLimit()
        val named = (1..SHOWN_COMPONENTS * NAMED_PER_SHOWN).chunked(size = IDS_PER_MESSAGE)

        // Act
        named.forEach { ids ->
            val components = ids.map { size(id = it, height = OTHER_HEIGHT) }
            limiter.offer(message = ComponentMeasured(revision = REVISION, components = components))
        }
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        val released = atNextWindow.filterIsInstance<LimitedReport.Measured>().flatMap { it.components }
        assertEquals(expected = SHOWN_COMPONENTS, actual = released.size)
        assertEquals(expected = shown, actual = released.map { it.id }.toSet())
    }

    @Test
    fun `given no screen was shown, when measurements arrive over the limit, then none is held`() {
        // Arrange
        useUpTheLimit()

        // Act
        limiter.offer(message = measured(revision = REVISION, size(id = FIRST_ID, height = LATEST_HEIGHT)))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = emptyList(), actual = atNextWindow)
    }

    @Test
    fun `given a component left the screen, when it is reported over the limit, then it is not held`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID, SECOND_ID))
        limiter.showing(components = withoutSlots(FIRST_ID))
        useUpTheLimit()

        // Act
        limiter.offer(message = measured(revision = REVISION, size(id = SECOND_ID, height = OTHER_HEIGHT)))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = emptyList(), actual = atNextWindow)
    }

    @Test
    fun `given a component is not shown, when it is reported within the limit, then the report passes whole`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID))
        val message = measured(
            revision = REVISION,
            size(id = FIRST_ID, height = LATEST_HEIGHT).copy(slots = mapOf(UNNAMED_SLOT to SPACE)),
            size(id = SECOND_ID, height = OTHER_HEIGHT),
        )

        // Act
        val result = limiter.offer(message = message)

        // Assert
        assertEquals(expected = listOf(reportOf(message = message)), actual = result)
    }

    @Test
    fun `given held measurements, when a component leaves the screen, then only the staying one comes out`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID, SECOND_ID))
        useUpTheLimit()
        val staying = size(id = FIRST_ID, height = LATEST_HEIGHT)
        limiter.offer(message = measured(revision = REVISION, staying, size(id = SECOND_ID, height = OTHER_HEIGHT)))

        // Act
        limiter.showing(components = withoutSlots(FIRST_ID))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(
            expected = listOf<LimitedReport>(
                LimitedReport.Measured(revision = REVISION, components = listOf(staying)),
            ),
            actual = atNextWindow,
        )
    }

    @Test
    fun `given merged values given out, when 30 messages follow in that window, then the last one is held`() {
        // Arrange
        useUpTheLimit()
        limiter.offer(message = viewportChanged(height = LATEST_HEIGHT))
        clock += WINDOW
        limiter.takeDue()
        val following = List(MESSAGES_PER_SECOND) { viewportChanged(height = OTHER_HEIGHT + it) }

        // Act
        val passed = following.flatMap { limiter.offer(message = it) }
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        val reports = following.map { LimitedReport.ViewportSet(viewport = it.viewport) }
        assertEquals(expected = reports.dropLast(n = 1), actual = passed)
        assertEquals<List<LimitedReport>>(expected = reports.takeLast(n = 1), actual = atNextWindow)
    }

    @Test
    fun `given a held value part way into a window, when asked how long until it is due, then the rest is told`() {
        // Arrange
        useUpTheLimit()
        val whenNothingIsHeld = limiter.untilDue()
        clock += TICK
        limiter.offer(message = viewportChanged(height = LATEST_HEIGHT))

        // Act
        val whileHeld = limiter.untilDue()
        clock += WINDOW
        val whenOverdue = limiter.untilDue()

        // Assert
        assertEquals(expected = null, actual = whenNothingIsHeld)
        assertEquals(expected = WINDOW - TICK, actual = whileHeld)
        assertEquals(expected = Duration.ZERO, actual = whenOverdue)
    }

    @Test
    fun `given only a measurement is held, when asked how long until it is due, then the rest is told`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID))
        useUpTheLimit()
        clock += TICK
        limiter.offer(message = measured(revision = REVISION, size(id = FIRST_ID, height = LATEST_HEIGHT)))

        // Act
        val result = limiter.untilDue()

        // Assert
        assertEquals(expected = WINDOW - TICK, actual = result)
    }

    @Test
    fun `given 10000 shown components with one slot each, when 118 slots are reported, then one each comes out`() {
        // Arrange
        val ids = (1..SHOWN_COMPONENTS).toList()
        limiter.showing(components = ids.associateWith { setOf(STAYING_SLOT) })
        useUpTheLimit()
        val otherSlots = List(SLOTS_PER_COMPONENT - 1) { "other$it" }
        val slots = (otherSlots + STAYING_SLOT).associateWith { SPACE }

        // Act
        ids.chunked(size = COMPONENTS_PER_FULL_MESSAGE).forEach { chunk ->
            val components = chunk.map { size(id = it, height = OTHER_HEIGHT).copy(slots = slots) }
            limiter.offer(message = ComponentMeasured(revision = REVISION, components = components))
        }
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        val released = atNextWindow.filterIsInstance<LimitedReport.Measured>().flatMap { it.components }
        val slotCount = released.sumOf { it.slots.size }
        val slotNames = released.flatMap { it.slots.keys }.toSet()
        assertEquals(expected = SHOWN_COMPONENTS, actual = slotCount)
        assertEquals(expected = setOf(STAYING_SLOT), actual = slotNames)
    }

    @Test
    fun `given a held slot space, when its slot leaves the next frame, then only the staying slot comes out`() {
        // Arrange
        limiter.showing(components = mapOf(FIRST_ID to setOf(STAYING_SLOT, LEAVING_SLOT)))
        useUpTheLimit()
        val measurement = size(id = FIRST_ID, height = LATEST_HEIGHT)
        val reported = measurement.copy(slots = mapOf(STAYING_SLOT to SPACE, LEAVING_SLOT to SPACE))
        limiter.offer(message = measured(revision = REVISION, reported))

        // Act
        limiter.showing(components = mapOf(FIRST_ID to setOf(STAYING_SLOT)))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        val expected = measurement.copy(slots = mapOf(STAYING_SLOT to SPACE))
        assertEquals(
            expected = listOf<LimitedReport>(
                LimitedReport.Measured(revision = REVISION, components = listOf(expected)),
            ),
            actual = atNextWindow,
        )
    }

    @Test
    fun `given a held viewport, when it is dropped, then only measurements come out and the count stays`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID, SECOND_ID))
        useUpTheLimit()
        val first = size(id = FIRST_ID, height = LATEST_HEIGHT)
        val second = size(id = SECOND_ID, height = OTHER_HEIGHT)
        limiter.offer(message = measured(revision = REVISION, first))
        limiter.offer(message = viewportChanged(height = LATEST_HEIGHT))

        // Act
        clock += TICK
        limiter.dropViewport()
        val atOnce = limiter.offer(message = measured(revision = REVISION, second))
        clock += WINDOW - TICK
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = emptyList(), actual = atOnce)
        assertEquals(expected = emptyList(), actual = atNextWindow.filterIsInstance<LimitedReport.ViewportSet>())
        val released = atNextWindow.filterIsInstance<LimitedReport.Measured>().flatMap { it.components }
        assertEquals(expected = setOf(first, second), actual = released.toSet())
    }

    @Test
    fun `given a held viewport, when a frame without components is shown, then the viewport still comes out`() {
        // Arrange
        useUpTheLimit()
        limiter.offer(message = viewportChanged(height = LATEST_HEIGHT))

        // Act
        limiter.showing(components = emptyMap())
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(
            expected = listOf<LimitedReport>(LimitedReport.ViewportSet(viewport = viewport(height = LATEST_HEIGHT))),
            actual = atNextWindow,
        )
    }

    @Test
    fun `given a slot left before the report, when it is reported over the limit, then it is not held`() {
        // Arrange
        limiter.showing(components = mapOf(FIRST_ID to setOf(STAYING_SLOT, LEAVING_SLOT)))
        limiter.showing(components = mapOf(FIRST_ID to setOf(STAYING_SLOT)))
        useUpTheLimit()
        val measurement = size(id = FIRST_ID, height = LATEST_HEIGHT)

        // Act
        limiter.offer(message = measured(revision = REVISION, measurement.copy(slots = bothSlots())))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = stayingSlotOnly(measurement), actual = atNextWindow)
    }

    @Test
    fun `given a slot named for another component, when it is reported over the limit, then it is not held`() {
        // Arrange
        limiter.showing(components = mapOf(FIRST_ID to setOf(STAYING_SLOT), SECOND_ID to setOf(LEAVING_SLOT)))
        useUpTheLimit()
        val measurement = size(id = FIRST_ID, height = LATEST_HEIGHT)

        // Act
        limiter.offer(message = measured(revision = REVISION, measurement.copy(slots = bothSlots())))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = stayingSlotOnly(measurement), actual = atNextWindow)
    }

    @Test
    fun `given a held device and viewport, when they are released, then the device comes first`() {
        // Arrange
        useUpTheLimit()
        val device = testDevice()
        limiter.offer(message = viewportChanged(height = LATEST_HEIGHT))
        limiter.offer(message = DeviceChanged(device = device))

        // Act
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(
            expected = listOf(
                LimitedReport.DeviceSet(device = device),
                LimitedReport.ViewportSet(viewport = viewport(height = LATEST_HEIGHT)),
            ),
            actual = atNextWindow,
        )
    }

    @Test
    fun `given a held device that was given out, when a window passes, then it does not come out again`() {
        // Arrange
        repeat(times = MESSAGES_PER_SECOND) { limiter.offer(message = DeviceChanged(device = testDevice())) }
        limiter.offer(message = DeviceChanged(device = testDevice()))
        clock += WINDOW
        limiter.takeDue()

        // Act
        val untilNext = limiter.untilDue()
        clock += WINDOW
        val afterwards = limiter.takeDue()

        // Assert
        assertEquals(expected = null, actual = untilNext)
        assertEquals(expected = emptyList(), actual = afterwards)
    }

    @Test
    fun `given a held device, when the viewport is dropped, then the device stays`() {
        // Arrange
        useUpTheLimit()
        val device = testDevice()
        limiter.offer(message = DeviceChanged(device = device))

        // Act
        limiter.dropViewport()
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = listOf<LimitedReport>(LimitedReport.DeviceSet(device = device)), actual = atNextWindow)
    }

    @Test
    fun `given the limit is used up, when a frame is shown, then the next message is still over the limit`() {
        // Arrange
        useUpTheLimit()

        // Act
        limiter.showing(components = emptyMap())
        val atOnce = limiter.offer(message = viewportChanged(height = LATEST_HEIGHT))

        // Assert
        assertEquals(expected = emptyList(), actual = atOnce)
    }

    @Test
    fun `given a held slot space, when its slot moves to another component, then it is removed from the first`() {
        // Arrange
        limiter.showing(components = mapOf(FIRST_ID to setOf(STAYING_SLOT, LEAVING_SLOT)))
        useUpTheLimit()
        val measurement = size(id = FIRST_ID, height = LATEST_HEIGHT)
        limiter.offer(message = measured(revision = REVISION, measurement.copy(slots = bothSlots())))

        // Act
        limiter.showing(components = mapOf(FIRST_ID to setOf(STAYING_SLOT), SECOND_ID to setOf(LEAVING_SLOT)))
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = stayingSlotOnly(measurement), actual = atNextWindow)
    }

    @Test
    fun `given a held viewport, when a measurement is held after it, then both come out`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID))
        useUpTheLimit()
        limiter.offer(message = viewportChanged(height = LATEST_HEIGHT))
        val message = measured(revision = REVISION, size(id = FIRST_ID, height = LATEST_HEIGHT))

        // Act
        limiter.offer(message = message)
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(
            expected = setOf(
                LimitedReport.ViewportSet(viewport = viewport(height = LATEST_HEIGHT)),
                reportOf(message = message),
            ),
            actual = atNextWindow.toSet(),
        )
    }

    @Test
    fun `given a component new in a later frame, when it is reported over the limit, then it is held`() {
        // Arrange
        limiter.showing(components = withoutSlots(FIRST_ID))
        limiter.showing(components = withoutSlots(FIRST_ID, SECOND_ID))
        useUpTheLimit()
        val message = measured(revision = REVISION, size(id = SECOND_ID, height = OTHER_HEIGHT))

        // Act
        limiter.offer(message = message)
        clock += WINDOW
        val atNextWindow = limiter.takeDue()

        // Assert
        assertEquals(expected = listOf(reportOf(message = message)), actual = atNextWindow)
    }

    @Test
    fun `given the window ends during a call, when the next call comes, then the held reports are given out`() {
        // Arrange
        val steppingClock = SteppingTimeSource(clock = clock)
        val limiter = ReportLimiter(perSecond = MESSAGES_PER_SECOND, clock = steppingClock)
        limiter.showing(components = withoutSlots(FIRST_ID))
        repeat(times = MESSAGES_PER_SECOND) {
            limiter.offer(message = measured(revision = REVISION, size(id = FIRST_ID, height = it.toFloat())))
        }
        limiter.offer(message = measured(revision = REVISION, size(id = FIRST_ID, height = OTHER_HEIGHT)))
        val latest = measured(revision = REVISION, size(id = FIRST_ID, height = LATEST_HEIGHT))
        clock += WINDOW - TICK
        steppingClock.stepPerReading = TICK

        // Act
        val duringTheCall = limiter.offer(message = latest)
        val atNextCall = limiter.takeDue()

        // Assert
        assertEquals(expected = emptyList(), actual = duringTheCall)
        assertEquals(expected = listOf(reportOf(message = latest)), actual = atNextCall)
    }

    private fun useUpTheLimit() {
        repeat(times = MESSAGES_PER_SECOND) { limiter.offer(message = viewportChanged(height = OTHER_HEIGHT + it)) }
    }

    private fun viewport(height: Float) = Viewport(width = WIDTH, height = height)

    private fun viewportChanged(height: Float) = ViewportChanged(viewport = viewport(height = height))

    private fun measured(revision: Long, vararg components: Measurement) =
        ComponentMeasured(revision = revision, components = components.toList())

    private fun size(id: Int, height: Float) = Measurement(id = id, width = WIDTH, height = height)

    private fun reportOf(message: ComponentMeasured): LimitedReport =
        LimitedReport.Measured(revision = message.revision, components = message.components)

    private fun withoutSlots(vararg ids: Int): Map<Int, Set<String>> = ids.associate { it to emptySet() }

    private fun bothSlots() = mapOf(STAYING_SLOT to SPACE, LEAVING_SLOT to SPACE)

    private fun stayingSlotOnly(measurement: Measurement) = listOf<LimitedReport>(
        LimitedReport.Measured(
            revision = REVISION,
            components = listOf(measurement.copy(slots = mapOf(STAYING_SLOT to SPACE))),
        ),
    )

    private class SteppingTimeSource(private val clock: TestTimeSource) : TimeSource {
        var stepPerReading = Duration.ZERO

        override fun markNow(): TimeMark {
            val mark = clock.markNow()
            return object : TimeMark {
                override fun elapsedNow(): Duration = mark.elapsedNow().also { clock += stepPerReading }
            }
        }
    }

    private companion object {
        const val MESSAGES_PER_SECOND = 30
        val WINDOW = 1.seconds
        val TICK = 1.milliseconds
        const val REVISION = 5L
        const val NEXT_REVISION = 6L
        const val SHOWN_COMPONENTS = 10_000
        const val NAMED_PER_SHOWN = 10
        const val IDS_PER_MESSAGE = 1_000
        const val FIRST_ID = 1
        const val SECOND_ID = 2
        const val WIDTH = 100f
        const val LATEST_HEIGHT = 500f
        const val OTHER_HEIGHT = 700f
        const val SLOTS_PER_COMPONENT = 118
        const val COMPONENTS_PER_FULL_MESSAGE = 84
        const val STAYING_SLOT = "staying"
        const val LEAVING_SLOT = "leaving"
        const val UNNAMED_SLOT = "unnamed"
        val SPACE = SlotSpace(maxWidth = WIDTH, maxHeight = null)
    }
}
