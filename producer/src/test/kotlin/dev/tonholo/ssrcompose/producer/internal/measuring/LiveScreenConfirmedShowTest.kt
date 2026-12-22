package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.testing.FakeFrameTimeSource
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val SECOND_CARD = "SecondCard"
private const val VALUE = "value"
private const val INITIAL_VALUE = 0
private const val UPDATED_VALUE = 1
private const val CARD_SIZE = 40f
private const val CARD_SIZE_IN_SAME_PIXEL = 40.15f
private const val DEVICE_DENSITY = 2.5f
private const val SMALLER_SIZE = 20f
private const val LARGER_SIZE = 60f
private const val ZERO_SIZE = 0f
private const val LOW_ROUND_LIMIT = 0
private const val EXTRA_ROUND = 1
private const val TICKS_PER_FRAME = 5
private const val CONTENT_SLOT = "content"
private const val OTHER_SLOT = "footer"
private const val SLOT_DP = 20f
private const val SLOT_DP_ONE_PIXEL_LARGER = 20.4f
private val CATALOG = CatalogVersion(value = "1.0.0")
private val SLOT_SPACE = SlotSpace(maxWidth = SLOT_DP, maxHeight = SLOT_DP)
private val SLOT_SPACE_ONE_PIXEL_LARGER = SlotSpace(maxWidth = SLOT_DP_ONE_PIXEL_LARGER, maxHeight = SLOT_DP)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenConfirmedShowTest {
    @Test
    fun `given a fresh hole, when its minimum is reported and shown, then it needs no second document`() = runTest {
        // Arrange
        val clock = FakeFrameTimeSource()
        val setup = liveSetup().copy(density = Density(density = DEVICE_DENSITY))
        val screen = testLiveScreen(setup = setup, options = singleFrame().copy(frameTime = clock)) {
            BoundedCard(min = CARD_SIZE)
        }
        val device = FakeMeasuringDevice(screen = screen)
        device.screen.frames().test {
            val pending = awaitItem().sent()
            assertEquals(expected = CARD_SIZE, actual = pending.component(name = CARD).width)
            advanceUntilIdle()
            val rendersBeforeReport = clock.reads

            // Act
            device.report(frame = pending, size = CARD_SIZE_IN_SAME_PIXEL)
            device.applied(frame = pending, shown = true)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = rendersBeforeReport, actual = clock.reads)
            expectNoEvents()
        }
    }

    @Test
    fun `given a clamped hole, when the cached size is reported and shown, then it gets a correction`() = runTest {
        // Arrange
        val min = mutableIntStateOf(value = ZERO_SIZE.toInt())
        val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) {
            BoundedCard(min = min.intValue.toFloat())
        })
        device.screen.frames().test {
            val first = awaitItem().sent()
            device.report(frame = first, size = SMALLER_SIZE)
            device.applied(frame = first, shown = false)
            device.applied(frame = awaitItem().sent(), shown = true)
            min.intValue = CARD_SIZE.toInt()
            val pending = awaitItem().sent()
            assertTrue(actual = pending.pending)
            assertEquals(expected = CARD_SIZE, actual = pending.component(name = CARD).width)

            // Act
            device.report(frame = pending, size = SMALLER_SIZE)
            device.applied(frame = pending, shown = true)
            advanceUntilIdle()
            val corrected = expectMostRecentItem().sent()

            // Assert
            assertFalse(actual = corrected.pending)
            assertEquals(expected = CARD_SIZE, actual = corrected.component(name = CARD).width)
        }
    }

    @Test
    fun `given an equal report first, when the device did not show it, then it gets a measured document`() = runTest {
        // Arrange
        val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) { BoundedCard() })
        device.screen.frames().test {
            val pending = awaitItem().sent()
            device.report(frame = pending, size = ZERO_SIZE)
            advanceUntilIdle()
            expectNoEvents()

            // Act
            device.applied(frame = pending, shown = false)
            advanceUntilIdle()
            val settled = expectMostRecentItem().sent()

            // Assert
            assertFalse(actual = settled.pending)
            assertTrue(actual = settled.component(name = CARD).measured)
        }
    }

    @Test
    fun `given the device did not show it, when an equal report arrives, then it gets a measured document`() = runTest {
        // Arrange
        val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) { BoundedCard() })
        device.screen.frames().test {
            val pending = awaitItem().sent()
            device.applied(frame = pending, shown = false)
            advanceUntilIdle()
            expectNoEvents()

            // Act
            device.report(frame = pending, size = ZERO_SIZE)
            advanceUntilIdle()
            val settled = expectMostRecentItem().sent()

            // Assert
            assertFalse(actual = settled.pending)
            assertTrue(actual = settled.component(name = CARD).measured)
        }
    }

    @Test
    fun `given no report, when the device claims shown, then the producer still asks for a measurement`() = runTest {
        // Arrange
        val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) { BoundedCard() })
        device.screen.frames().test {
            val pending = awaitItem().sent()

            // Act
            device.applied(frame = pending, shown = true)
            advanceUntilIdle()
            val retry = expectMostRecentItem().sent()

            // Assert
            assertTrue(actual = retry.revision > pending.revision)
            assertTrue(actual = retry.pending)
            assertFalse(actual = retry.component(name = CARD).measured)
        }
    }

    @Test
    fun `given a different reported size, when the device claims shown, then it gets the corrected size`() = runTest {
        // Arrange
        val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) { BoundedCard() })
        device.screen.frames().test {
            val pending = awaitItem().sent()

            // Act
            device.report(frame = pending, size = CARD_SIZE)
            device.applied(frame = pending, shown = true)
            advanceUntilIdle()
            val corrected = expectMostRecentItem().sent()

            // Assert
            assertFalse(actual = corrected.pending)
            assertEquals(expected = CARD_SIZE, actual = corrected.component(name = CARD).width)
        }
    }

    @Test
    fun `given a different size, when a pending document is measured, then a second document places that size`() =
        runTest {
            // Arrange
            val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) { BoundedCard() })
            device.screen.frames().test {
                val pending = awaitItem().sent()
                assertTrue(actual = pending.pending)

                // Act
                device.report(frame = pending, size = CARD_SIZE)
                device.applied(frame = pending, shown = false)
                advanceUntilIdle()
                val settled = expectMostRecentItem().sent()
                device.applied(frame = settled, shown = true)
                runCurrent()

                // Assert
                assertFalse(actual = settled.pending)
                assertEquals(expected = CARD_SIZE, actual = settled.component(name = CARD).width)
                expectNoEvents()
            }
        }

    @Test
    fun `given faster ticks than acknowledgements, when sizes stay equal, then the screen never holds reports`() =
        runTest {
            // Arrange
            val value = mutableIntStateOf(value = INITIAL_VALUE)
            val observer = FakeMeasuringObserver()
            val options = singleFrame().copy(measuringRounds = LOW_ROUND_LIMIT, measuringObserver = observer)
            val device = FakeMeasuringDevice(screen = testLiveScreen(options = options) {
                BoundedCard(value = value.intValue)
            })
            device.screen.frames().test {
                val first = awaitItem().sent()
                device.report(frame = first, size = CARD_SIZE)
                device.applied(frame = first, shown = false)
                device.applied(frame = awaitItem().sent(), shown = true)
                value.intValue++
                val changed = awaitItem().sent()

                // Act
                repeat(times = TICKS_PER_FRAME) {
                    value.intValue++
                    runCurrent()
                    expectNoEvents()
                }
                device.report(frame = changed, size = CARD_SIZE)
                device.applied(frame = changed, shown = true)
                runCurrent()
                val latest = awaitItem().sent()

                // Assert
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
                assertTrue(actual = latest.pending)
            }
        }

    @Test
    fun `given a measuring round, when a pending frame is confirmed, then the next update starts fresh`() = runTest {
        // Arrange
        val value = mutableIntStateOf(value = INITIAL_VALUE)
        val observer = FakeMeasuringObserver()
        val options = singleFrame().copy(measuringRounds = EXTRA_ROUND, measuringObserver = observer)
        val device = FakeMeasuringDevice(screen = testLiveScreen(options = options) {
            TwoBoundedCards(value = value.intValue)
        })
        device.screen.frames().test {
            val initial = awaitItem().sent()
            device.report(frame = initial, size = CARD_SIZE)
            device.report(frame = initial, size = CARD_SIZE, name = SECOND_CARD)
            device.applied(frame = initial, shown = false)
            device.applied(frame = awaitItem().sent(), shown = true)
            value.intValue++
            val beforeRound = awaitItem().sent()
            device.report(frame = beforeRound, size = SMALLER_SIZE)
            device.applied(frame = beforeRound, shown = false)
            val afterRound = awaitItem().sent()

            // Act
            device.report(frame = afterRound, size = CARD_SIZE, name = SECOND_CARD)
            device.applied(frame = afterRound, shown = true)
            value.intValue++
            val nextPending = awaitItem().sent()
            device.report(frame = nextPending, size = CARD_SIZE)
            device.applied(frame = nextPending, shown = false)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = 0, actual = observer.layoutNotSettled)
            assertTrue(actual = expectMostRecentItem().sent().pending)
        }
    }

    @Test
    fun `given a confirmed size, when a later size comes before the shown answer, then the new size is placed`() =
        runTest {
            // Arrange
            val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) {
                BoundedCard(min = CARD_SIZE)
            })
            device.screen.frames().test {
                val pending = awaitItem().sent()

                // Act
                device.report(frame = pending, size = CARD_SIZE)
                device.report(frame = pending, size = LARGER_SIZE)
                device.applied(frame = pending, shown = true)
                advanceUntilIdle()
                val resized = expectMostRecentItem().sent()

                // Assert
                assertFalse(actual = resized.pending)
                assertEquals(expected = LARGER_SIZE, actual = resized.component(name = CARD).width)
            }
        }

    @Test
    fun `given a shown answer, when the confirming report arrives late with it, then no document is sent`() = runTest {
        // Arrange
        val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) {
            BoundedCard(min = CARD_SIZE)
        })
        device.screen.frames().test {
            val pending = awaitItem().sent()

            // Act
            device.applied(frame = pending, shown = true)
            device.report(frame = pending, size = CARD_SIZE)
            advanceUntilIdle()

            // Assert
            expectNoEvents()
        }
    }

    @Test
    fun `given a measuring round, when a later size arrives with the confirmation, then the next update starts fresh`() =
        runTest {
            // Arrange
            val value = mutableIntStateOf(value = INITIAL_VALUE)
            val observer = FakeMeasuringObserver()
            val options = singleFrame().copy(measuringRounds = EXTRA_ROUND, measuringObserver = observer)
            val device = FakeMeasuringDevice(screen = testLiveScreen(options = options) {
                TwoBoundedCards(value = value.intValue)
            })
            device.screen.frames().test {
                val initial = awaitItem().sent()
                device.report(frame = initial, size = CARD_SIZE)
                device.report(frame = initial, size = CARD_SIZE, name = SECOND_CARD)
                device.applied(frame = initial, shown = false)
                device.applied(frame = awaitItem().sent(), shown = true)
                value.intValue++
                val beforeRound = awaitItem().sent()
                device.report(frame = beforeRound, size = SMALLER_SIZE)
                device.applied(frame = beforeRound, shown = false)
                val confirmed = awaitItem().sent()

                // Act
                device.report(frame = confirmed, size = CARD_SIZE, name = SECOND_CARD)
                device.applied(frame = confirmed, shown = true)
                device.report(frame = confirmed, size = SMALLER_SIZE, name = SECOND_CARD)
                value.intValue++
                val nextPending = awaitItem().sent()
                device.report(frame = nextPending, size = CARD_SIZE)
                device.applied(frame = nextPending, shown = false)
                advanceUntilIdle()

                // Assert
                assertEquals(expected = 0, actual = observer.layoutNotSettled)
                assertTrue(actual = expectMostRecentItem().sent().pending)
            }
        }

    @Test
    fun `given a confirmed frame, when an observed state changes its calculation only, then no frame is sent`() =
        runTest {
            // Arrange
            val value = mutableIntStateOf(value = INITIAL_VALUE)
            val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame()) {
                BoundedCard(min = CARD_SIZE, value = value.intValue % TICKS_PER_FRAME)
            })
            device.screen.frames().test {
                val pending = awaitItem().sent()
                device.report(frame = pending, size = CARD_SIZE)
                device.applied(frame = pending, shown = true)
                runCurrent()

                // Act
                value.intValue += TICKS_PER_FRAME
                advanceUntilIdle()

                // Assert
                expectNoEvents()
            }
        }

    @Test
    fun `given a shown frame, when the device reports its laid out size again, then the producer does not render`() =
        runTest {
            // Arrange
            val clock = FakeFrameTimeSource()
            val device = FakeMeasuringDevice(screen = testLiveScreen(options = singleFrame().copy(frameTime = clock)) {
                BoundedCard()
            })
            device.screen.frames().test {
                val first = awaitItem().sent()
                device.report(frame = first, size = CARD_SIZE)
                device.applied(frame = first, shown = false)
                val shown = awaitItem().sent()
                device.applied(frame = shown, shown = true)
                advanceUntilIdle()
                val rendersBeforeReport = clock.reads

                // Act
                device.report(frame = shown, size = CARD_SIZE)
                advanceUntilIdle()

                // Assert
                assertEquals(expected = rendersBeforeReport, actual = clock.reads)
                expectNoEvents()
            }
        }

    @Test
    fun `given a confirmed change, when the device shows it, then one document is sent`() = runTest {
        // Arrange
        val value = mutableIntStateOf(value = INITIAL_VALUE)
        val screen = testLiveScreen(options = singleFrame()) {
            ConsumerComponent(
                catalogVersion = CATALOG,
                name = CARD,
                values = mapOf(VALUE to DataValue.WholeNumber(value = value.intValue.toLong())),
            )
        }
        val device = FakeMeasuringDevice(screen = screen)

        screen.frames().test {
            val first = awaitItem().sent()
            device.report(frame = first, size = CARD_SIZE)
            device.applied(frame = first, shown = false)
            val measured = awaitItem().sent()
            device.applied(frame = measured, shown = true)
            value.intValue = UPDATED_VALUE
            val changed = awaitItem().sent()
            assertTrue(actual = changed.pending)
            assertFalse(actual = changed.component(name = CARD).measured)

            // Act
            device.report(frame = changed, size = CARD_SIZE)
            device.applied(frame = changed, shown = true)
            advanceUntilIdle()

            // Assert
            expectNoEvents()
        }
    }

    @Test
    fun `given a pending slot, when another slot name is reported and shown, then it gets a corrected document`() =
        runTest {
            // Arrange
            val setup = liveSetup().copy(density = Density(density = DEVICE_DENSITY))
            val value = mutableIntStateOf(value = INITIAL_VALUE)
            val device = FakeMeasuringDevice(screen = testLiveScreen(setup = setup, options = singleFrame()) {
                SlotCard(value = value.intValue)
            })
            device.screen.frames().test {
                val first = awaitItem().sent()
                device.report(frame = first, size = CARD_SIZE, slots = mapOf(CONTENT_SLOT to SLOT_SPACE))
                device.applied(frame = first, shown = false)
                device.applied(frame = awaitItem().sent(), shown = true)
                value.intValue = UPDATED_VALUE
                val pending = awaitItem().sent()
                assertTrue(actual = pending.pending)
                assertEquals(expected = SLOT_SPACE, actual = pending.slotSpace(name = CONTENT_SLOT))

                // Act
                device.report(frame = pending, size = CARD_SIZE, slots = mapOf(OTHER_SLOT to SLOT_SPACE))
                device.applied(frame = pending, shown = true)
                advanceUntilIdle()
                val corrected = expectMostRecentItem().sent()

                // Assert
                assertTrue(actual = corrected.revision > pending.revision)
            }
        }

    @Test
    fun `given a pending slot, when its space is one pixel off and shown, then it gets a corrected document`() =
        runTest {
            // Arrange
            val setup = liveSetup().copy(density = Density(density = DEVICE_DENSITY))
            val value = mutableIntStateOf(value = INITIAL_VALUE)
            val device = FakeMeasuringDevice(screen = testLiveScreen(setup = setup, options = singleFrame()) {
                SlotCard(value = value.intValue)
            })
            device.screen.frames().test {
                val first = awaitItem().sent()
                device.report(frame = first, size = CARD_SIZE, slots = mapOf(CONTENT_SLOT to SLOT_SPACE))
                device.applied(frame = first, shown = false)
                device.applied(frame = awaitItem().sent(), shown = true)
                value.intValue = UPDATED_VALUE
                val pending = awaitItem().sent()
                assertTrue(actual = pending.pending)
                assertEquals(expected = SLOT_SPACE, actual = pending.slotSpace(name = CONTENT_SLOT))

                // Act
                device.report(
                    frame = pending,
                    size = CARD_SIZE,
                    slots = mapOf(CONTENT_SLOT to SLOT_SPACE_ONE_PIXEL_LARGER),
                )
                device.applied(frame = pending, shown = true)
                advanceUntilIdle()
                val corrected = expectMostRecentItem().sent()

                // Assert
                assertTrue(actual = corrected.revision > pending.revision)
            }
        }

    @Test
    fun `given a pending slot, when the same name and space are reported and shown, then no document is sent`() =
        runTest {
            // Arrange
            val setup = liveSetup().copy(density = Density(density = DEVICE_DENSITY))
            val value = mutableIntStateOf(value = INITIAL_VALUE)
            val device = FakeMeasuringDevice(screen = testLiveScreen(setup = setup, options = singleFrame()) {
                SlotCard(value = value.intValue)
            })
            device.screen.frames().test {
                val first = awaitItem().sent()
                device.report(frame = first, size = CARD_SIZE, slots = mapOf(CONTENT_SLOT to SLOT_SPACE))
                device.applied(frame = first, shown = false)
                device.applied(frame = awaitItem().sent(), shown = true)
                value.intValue = UPDATED_VALUE
                val pending = awaitItem().sent()
                assertTrue(actual = pending.pending)
                assertEquals(expected = SLOT_SPACE, actual = pending.slotSpace(name = CONTENT_SLOT))

                // Act
                device.report(frame = pending, size = CARD_SIZE, slots = mapOf(CONTENT_SLOT to SLOT_SPACE))
                device.applied(frame = pending, shown = true)
                advanceUntilIdle()

                // Assert
                expectNoEvents()
            }
        }
}

private fun ScreenFrame.Sent.slotSpace(name: String): SlotSpace? =
    component(name = CARD).slots.getValue(key = name).space

private fun singleFrame() = LiveScreenTestOptions(window = SendWindow(), frameTime = FakeFrameTimeSource())

@Composable
private fun BoundedCard(min: Float = ZERO_SIZE, value: Int = INITIAL_VALUE, name: String = CARD) {
    Box(modifier = Modifier.sizeIn(minWidth = min.dp, minHeight = min.dp), propagateMinConstraints = true) {
        ConsumerComponent(
            catalogVersion = CATALOG,
            name = name,
            values = mapOf(VALUE to DataValue.WholeNumber(value = value.toLong())),
        )
    }
}

@Composable
private fun TwoBoundedCards(value: Int) {
    Box {
        BoundedCard(value = value)
        BoundedCard(value = value, name = SECOND_CARD)
    }
}

@Composable
private fun SlotCard(value: Int = INITIAL_VALUE) {
    ConsumerComponent(
        catalogVersion = CATALOG,
        name = CARD,
        values = mapOf(VALUE to DataValue.WholeNumber(value = value.toLong())),
        slots = mapOf(CONTENT_SLOT to {}),
    )
}

private class FakeMeasuringDevice(val screen: LiveScreen) {
    fun report(frame: ScreenFrame.Sent, size: Float, name: String = CARD, slots: Map<String, SlotSpace> = emptyMap()) {
        screen.measured(
            revision = frame.revision,
            components = listOf(frame.reportOf(name = name, width = size, height = size, slots = slots)),
        )
    }

    fun applied(frame: ScreenFrame.Sent, shown: Boolean) {
        screen.applied(revision = frame.revision, shown = shown)
    }
}
