package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch

/** One open screen and the child that collects its frames. */
internal class OpenedScreen(
    override val name: String,
    private val screen: LiveScreen,
    private val setupFor: (Viewport) -> SceneSetup,
    scope: CoroutineScope,
) : AcknowledgementTarget, SwitchableScreen {
    /** The space the app last gave this screen. Set it when the screen opens. */
    lateinit var viewport: Viewport

    private val frames = Channel<ScreenEvent>(capacity = Channel.CONFLATED)
    private val collecting = scope.launch {
        screen.frames(bufferCapacity = Channel.RENDEZVOUS)
            .map<ScreenFrame, ScreenEvent> { frame -> ScreenEvent.Frame(frame = frame) }
            .catch { cause -> emit(ScreenEvent.Stopped(cause = cause)) }
            .transformWhile { event ->
                emit(event)
                event is ScreenEvent.Frame && event.frame is ScreenFrame.Sent
            }
            .collect { event -> frames.send(element = event) }
    }

    val events: ReceiveChannel<ScreenEvent> get() = frames

    /** Passes the device's measurements to the hosted screen. */
    fun measured(report: LimitedReport.Measured) =
        screen.measured(revision = report.revision, components = report.components)

    /** Gives the hosted screen the space the app now gives it, on the session's device. */
    fun resize(report: LimitedReport.ViewportSet) {
        viewport = report.viewport
        followDevice()
    }

    /** Lays the hosted screen out again in its space, with the session's device as it is now. */
    fun followDevice() = screen.resize(setup = setupFor(viewport))

    /** Tells the hosted screen the device is done with a frame, so it may send the next one. */
    override fun applied(message: ConsumerMessage.ScreenApplied) =
        screen.applied(revision = message.revision, shown = message.shown)

    /** Tells the hosted screen that something every component is measured with changed. */
    fun contextChanged() = screen.contextChanged()

    /** Queues a trigger for the hosted screen. False when its queue is full. */
    fun trigger(action: ActionId): Boolean = screen.trigger(action = action)

    /** Gives the hosted screen the variant the device switched to. */
    override fun select(switcher: Int, variant: Int) = screen.select(switcher = switcher, variant = variant)

    /** Stops collecting and waits for the screen to dispose. */
    suspend fun close() {
        collecting.cancelAndJoin()
        frames.cancel()
    }

    /** Stops collecting while the session's scope is closing. */
    fun cancel() {
        collecting.cancel()
        frames.cancel()
    }
}
