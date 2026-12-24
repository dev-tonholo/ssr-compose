package dev.tonholo.ssrcompose.contracttests

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal const val PATCH_COUNTER = "Counter"
internal const val PATCH_COUNT_PARAM = "count"
internal const val PATCH_COMPONENT_WIDTH_DP = 120f
internal const val PATCH_COMPONENT_HEIGHT_DP = 40f
private const val TEXT_SP = 14
private val FRAME_TIMEOUT = 5.seconds

internal fun limitedProducer(measurementsPerSecond: Int, content: @Composable () -> Unit) = Producer {
    limits = ProducerLimits(measurementsPerSecond = measurementsPerSecond)
    catalog(version = CATALOG) {
        screen(name = HOME, content = content)
    }
}

@Composable
internal fun ServerText(text: String) {
    ScaledBasicText(
        text = text,
        style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp),
    )
}

internal suspend fun ConsumerSession.awaitPendingFrom(revision: Long): PendingDocument =
    pendingDocument.filterNotNull().first { pending -> pending.revision > revision }

/** Gives what [action] returns, or fails with [message] when it does not return in real time. */
internal suspend fun <T : Any> awaitOrFail(message: String, action: suspend () -> T): T = assertNotNull(
    actual = withContext(context = Dispatchers.Default) { withTimeoutOrNull(timeout = FRAME_TIMEOUT) { action() } },
    message = message,
)

/** Everything the producer sent, as it was on the wire. */
internal fun RecordingConnection.messages(): List<ProducerMessage> =
    sentFrames.map { frame -> CODEC.decodeProducerMessage(frame = frame) }

internal suspend fun RecordingConnection.awaitSentAfter(revision: Long): ProducerMessage {
    recorded.first { exchanges -> exchanges.any { it is Exchange.ScreenSent && it.revision > revision } }
    return messages().last()
}

internal fun DocumentNode.components(): List<DocumentNode.Component> = when (this) {
    is DocumentNode.Box -> children.flatMap { child -> child.components() }
    is DocumentNode.Scroll -> children.flatMap { child -> child.components() }
    is DocumentNode.Switcher -> variants.flatten().flatMap { child -> child.components() }
    is DocumentNode.Component ->
        listOf(this) + slots.values.flatMap { slot -> slot.nodes.flatMap { child -> child.components() } }
    is DocumentNode.Text -> emptyList()
}

internal fun DocumentNode.texts(): List<String> = when (this) {
    is DocumentNode.Box -> children.flatMap { child -> child.texts() }
    is DocumentNode.Text -> listOf(text)
    else -> emptyList()
}

internal fun measurement(id: Int, height: Float = PATCH_COMPONENT_HEIGHT_DP): Measurement =
    Measurement(id = id, width = PATCH_COMPONENT_WIDTH_DP, height = height)

/** Measures the one component of a first document, declines it, and returns the measured screen once shown. */
internal suspend fun ConsumerSession.measureFirstScreen(): SessionState.Showing {
    val first = awaitPending()
    val component = first.document.root.components().single()
    reportMeasurements(revision = first.revision, components = listOf(measurement(id = component.id)))
    reportHandled(revision = first.revision, shown = false)
    return awaitShown()
}
