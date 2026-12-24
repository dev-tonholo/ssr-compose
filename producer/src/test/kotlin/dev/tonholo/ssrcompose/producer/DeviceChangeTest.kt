package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import app.cash.turbine.test
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.internal.measuring.SendWindow
import dev.tonholo.ssrcompose.producer.internal.session.CATALOG
import dev.tonholo.ssrcompose.producer.internal.session.HOME
import dev.tonholo.ssrcompose.producer.internal.session.ScreenClient
import dev.tonholo.ssrcompose.producer.internal.session.VIEWPORT
import dev.tonholo.ssrcompose.producer.internal.session.screenEnvironment
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import dev.tonholo.ssrcompose.producer.internal.session.screenProducer
import dev.tonholo.ssrcompose.producer.internal.session.withClient
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.Tappable
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.reportUnmeasured
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.tapActions
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import dev.tonholo.ssrcompose.producer.testing.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val THEME = "theme"
private const val MOVED_COUNT = 5
private const val CARD_HEIGHT_DP = 40f
private const val LATER_HEIGHT_DP = 60f
private const val OTHER_DENSITY = 10f
private const val DENSITY_OUT_OF_BOUNDS = 11f
private const val OTHER_WIDTH_PX = 720
private const val OTHER_FONT_SCALE = 2f
private const val ONE_MESSAGE_PER_SECOND = 1
private const val FIRST_LANGUAGE = "fr"
private const val HELD_LANGUAGE = "de"
private const val LATEST_LANGUAGE = "it"
private val WINDOW = 1.seconds
private val TICK = 1.milliseconds
private val SEVERAL_FRAMES = 100.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceChangeTest {
    private val device = screenIntroduction().device

    @Test
    fun `given a screen with moved state, when the theme changes, then it shows the theme and keeps its state`() =
        runTest {
            // Arrange
            lateinit var counter: MutableIntState
            val producer = deviceProducer(screen = {
                val count = remember { mutableIntStateOf(value = 0) }.also { counter = it }
                val consumer = LocalConsumer.current
                val connected = "${consumer.app.version} ${consumer.catalogVersion.value}"
                ShownText(text = "${consumer.device.theme.name} $connected ${count.intValue}")
            })
            withClient(producer = producer) { client ->
                client.acknowledge(screen = client.open(screen = HOME))
                counter.intValue = MOVED_COUNT
                client.acknowledge(screen = client.awaitScreen())

                // Act
                client.change(device = device.copy(theme = Theme.Dark))
                val themed = client.awaitScreen()

                // Assert
                assertEquals(expected = "Dark 1.0.0 1 $MOVED_COUNT", actual = themed.text())
            }
        }

    @Test
    fun `given a screen, when the density changes, then it uses the new density at the same size in dp`() = runTest {
        // Arrange
        val producer = deviceProducer(screen = { ShownText(text = "${LocalDensity.current.density}") })
        withClient(producer = producer) { client ->
            client.acknowledge(screen = client.open(screen = HOME))

            // Act
            client.change(device = device.copy(density = OTHER_DENSITY))
            val denser = client.awaitScreen()

            // Assert
            assertEquals(expected = "$OTHER_DENSITY", actual = denser.text())
            assertEquals(
                expected = VIEWPORT,
                actual = Viewport(width = denser.content.root.width, height = denser.content.root.height),
            )
        }
    }

    @Test
    fun `given a settled app component, when the theme changes, then the next screen is pending`() = runTest {
        // Arrange
        val producer = deviceProducer(screen = { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        withClient(producer = producer) { client ->
            val settled = client.openSettled()

            // Act
            client.change(device = device.copy(theme = Theme.Dark))
            val changed = client.awaitScreen()
            client.send(message = settled.measurement(height = LATER_HEIGHT_DP))
            client.acknowledge(screen = changed)
            advanceUntilIdle()

            // Assert
            assertTrue(actual = changed.pending)
            client.expectNoReply()
        }
    }

    @Test
    fun `given a scene that renders at once, when the device changes, then the pending screen has the new values`() =
        runTest {
            // Arrange
            val producer = screenProducer(
                HOME to {
                    ConsumerComponent(
                        catalogVersion = CATALOG,
                        name = CARD,
                        values = mapOf(THEME to DataValue.Text(value = LocalConsumer.current.device.theme.name)),
                    )
                },
                environment = screenEnvironment(sceneContext = UnconfinedTestDispatcher(scheduler = testScheduler)),
            )
            withClient(producer = producer) { client ->
                client.openSettled()

                // Act
                client.change(device = device.copy(theme = Theme.Dark))
                val changed = client.awaitScreen()

                // Assert
                assertTrue(actual = changed.pending)
                assertEquals(expected = DataValue.Text(value = "Dark"), actual = changed.card().values[THEME])
            }
        }

    @Test
    fun `given no open screen, when the device changes, then the next screen reads the new values`() = runTest {
        // Arrange
        val producer = deviceProducer(screen = { ShownText(text = LocalConsumer.current.device.theme.name) })
        withClient(producer = producer) { client ->
            // Act
            client.change(device = device.copy(theme = Theme.Dark))
            val opened = client.open(screen = HOME)

            // Assert
            assertEquals(expected = "Dark", actual = opened.text())
        }
    }

    @Test
    fun `given the limit is reached, when the device changes twice, then the last applies next window`() = runTest {
        // Arrange
        val producer = deviceProducer(
            screen = { ShownText(text = LocalConsumer.current.device.language) },
            limits = ProducerLimits(measurementsPerSecond = ONE_MESSAGE_PER_SECOND),
        )
        withClient(producer = producer) { client ->
            client.acknowledge(screen = client.open(screen = HOME))
            val windowEnd = currentTime + WINDOW.inWholeMilliseconds
            client.change(device = device.copy(language = FIRST_LANGUAGE))
            client.acknowledge(screen = client.awaitScreen())

            // Act
            client.change(device = device.copy(language = HELD_LANGUAGE))
            client.change(device = device.copy(language = LATEST_LANGUAGE))
            runCurrent()
            advanceTimeBy(delayTimeMillis = windowEnd - currentTime - TICK.inWholeMilliseconds)
            client.expectNoReply()
            advanceTimeBy(delayTime = TICK)
            val updated = client.awaitScreen()

            // Assert
            assertTrue(actual = currentTime - windowEnd <= SEVERAL_FRAMES.inWholeMilliseconds)
            assertEquals(expected = LATEST_LANGUAGE, actual = updated.text())
        }
    }

    @Test
    fun `given an invalid device, when it arrives, then it is reported and the screen is unchanged`() = runTest {
        // Arrange
        val producer = deviceProducer(screen = { ShownText(text = LocalConsumer.current.device.theme.name) })
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                client.acknowledge(screen = client.open(screen = HOME))

                // Act
                client.change(device = device.copy(theme = Theme.Dark, density = DENSITY_OUT_OF_BOUNDS))
                advanceUntilIdle()
                client.expectNoReply()
                val refused = events.awaitItem()
                val reopened = client.open(screen = HOME)

                // Assert
                assertEquals(
                    expected = "a device value out of bounds",
                    actual = assertIs<ProducerEvent.MessageRefused>(value = refused).reason,
                )
                assertEquals(expected = HOME, actual = refused.screen)
                assertEquals(expected = "Light", actual = reopened.text())
            }
            events.cancel()
        }
    }

    @Test
    fun `given a tap, a theme change and a tap, when sent back to back, then each tap sees its own theme`() = runTest {
        // Arrange
        val seen = mutableListOf<Theme>()
        val producer = deviceProducer(screen = { ThemeRecorder(seen = seen) })
        withClient(producer = producer) { client ->
            val tap = client.openAndTapAction()

            // Act
            client.tap(action = tap)
            client.change(device = device.copy(theme = Theme.Dark))
            client.tap(action = tap)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = listOf(Theme.Light, Theme.Dark), actual = seen)
        }
    }

    @Test
    fun `given a theme change, when a tap is sent right after it, then the tap sees the new theme`() = runTest {
        // Arrange
        val seen = mutableListOf<Theme>()
        val producer = deviceProducer(screen = { ThemeRecorder(seen = seen) })
        withClient(producer = producer) { client ->
            val tap = client.openAndTapAction()

            // Act
            client.change(device = device.copy(theme = Theme.Dark))
            client.tap(action = tap)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = listOf(Theme.Dark), actual = seen)
        }
    }

    @Test
    fun `given two theme changes with a tap after each, when sent back to back, then both themes are seen`() = runTest {
        // Arrange
        val seen = mutableListOf<Theme>()
        val producer = deviceProducer(screen = { ThemeRecorder(seen = seen) })
        withClient(producer = producer) { client ->
            val tap = client.openAndTapAction()

            // Act
            client.change(device = device.copy(theme = Theme.Dark))
            client.tap(action = tap)
            client.change(device = device.copy(theme = Theme.Light))
            client.tap(action = tap)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = listOf(Theme.Dark, Theme.Light), actual = seen)
        }
    }

    @Test
    fun `given a frame not acknowledged, when the theme changes and a tap follows, then one frame shows both`() =
        runTest {
            // Arrange
            val seen = mutableListOf<Theme>()
            val producer = deviceProducer(screen = { ThemeRecorder(seen = seen) })
            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)
                val tap = first.content.root.tapActions().single()

                // Act
                client.change(device = device.copy(theme = Theme.Dark))
                client.tap(action = tap)
                advanceUntilIdle()
                client.expectNoReply()
                assertEquals(expected = listOf(Theme.Dark), actual = seen)
                client.acknowledge(screen = first)
                val next = client.awaitScreen()
                client.acknowledge(screen = next)
                advanceUntilIdle()

                // Assert
                assertEquals(expected = listOf("Dark after 1 taps"), actual = next.content.root.texts())
                client.expectNoReply()
            }
        }

    @Test
    fun `given a report and then a device change, when both wait, then the report is stale`() = runTest {
        // Arrange
        val screen = testLiveScreen(options = LiveScreenTestOptions(window = SendWindow())) {
            ConsumerComponent(catalogVersion = SESSION_CATALOG, name = CARD)
        }
        val setup = liveSetup()
        screen.frames().test {
            val first = awaitItem()

            // Act
            screen.reportUnmeasured(frame = first)
            screen.resize(setup = setup.copy(device = setup.device.copy(theme = Theme.Dark)))
            screen.applied(revision = first.sent().revision, shown = false)

            // Assert
            assertEquals(expected = 0f, actual = awaitItem().component(name = CARD).width)
        }
    }

    @Test
    fun `given the same device, when it arrives again, then no frame is sent`() = runTest {
        // Arrange
        val producer = deviceProducer(screen = { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        withClient(producer = producer) { client ->
            client.openSettled()

            // Act
            client.change(device = device)
            advanceUntilIdle()

            // Assert
            client.expectNoReply()
        }
    }

    @Test
    fun `given a settled app component, when any other device value changes, then the next screen is pending`() =
        runTest {
            // Arrange
            val changes = listOf(
                device.copy(screenWidthPx = OTHER_WIDTH_PX),
                device.copy(language = FIRST_LANGUAGE),
                device.copy(fontScale = OTHER_FONT_SCALE),
                device.copy(layoutDirection = LayoutDirection.Rtl),
            )
            val producer = deviceProducer(screen = { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })

            // Act
            val pending = changes.map { changed ->
                var isPending = false
                withClient(producer = producer) { client ->
                    client.openSettled()
                    client.change(device = changed)
                    isPending = client.awaitScreen().pending
                }
                isPending
            }

            // Assert
            assertEquals(expected = changes.map { true }, actual = pending)
        }
}

private fun TestScope.deviceProducer(screen: @Composable () -> Unit, limits: ProducerLimits = ProducerLimits()) =
    screenProducer(HOME to screen, limits = limits, environment = screenEnvironment(virtualScene = true))

@Composable
private fun ThemeRecorder(seen: MutableList<Theme>) {
    val consumer = LocalConsumer.current
    var taps by remember { mutableIntStateOf(value = 0) }
    Tappable {
        seen += consumer.device.theme
        taps++
    }
    ShownText(text = "${consumer.device.theme.name} after $taps taps")
}

private suspend fun ScreenClient.openAndTapAction(): ActionId {
    val first = open(screen = HOME)
    acknowledge(screen = first)
    return first.content.root.tapActions().single()
}

private suspend fun ScreenClient.tap(action: ActionId) =
    send(message = ConsumerMessage.Trigger(action = action, arguments = emptyList()))

private suspend fun ScreenClient.change(device: DeviceContext) =
    send(message = ConsumerMessage.DeviceChanged(device = device))

private suspend fun ScreenClient.acknowledge(screen: ProducerMessage.Screen) =
    send(message = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = false))

private suspend fun ScreenClient.openSettled(): ProducerMessage.Screen {
    val first = open(screen = HOME)
    send(message = first.measurement(height = CARD_HEIGHT_DP))
    acknowledge(screen = first)
    return awaitScreen().also { acknowledge(screen = it) }
}

private fun ProducerMessage.Screen.measurement(height: Float): ConsumerMessage.ComponentMeasured {
    val card = card()
    return ConsumerMessage.ComponentMeasured(
        revision = revision,
        components = listOf(
            Measurement(id = card.id, width = VIEWPORT.width, height = height, slots = emptyMap()),
        ),
    )
}

private fun ProducerMessage.Screen.card(): DocumentNode.Component =
    assertIs<DocumentNode.Component>(value = content.root.children.single())

private fun ProducerMessage.Screen.text(): String =
    assertIs<DocumentNode.Text>(value = content.root.children.single()).text
