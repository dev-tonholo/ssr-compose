package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** One fake app. It answers the producer inside [send]. */
internal class LoadClient(
    val number: Int,
    private val screen: LoadScreen,
    private val listener: ClientListener,
    private val codec: MessageCodec = MessageCodec.json(),
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    private val clientWork: ClientWork = ClientWork(),
) : Connection {
    private val outgoing = Channel<ByteArray>(capacity = Channel.UNLIMITED)

    override val incoming: Flow<ByteArray> = outgoing.receiveAsFlow()

    fun introduce() {
        val introduction = loadIntroduction(number = number, contractVersion = codec.contractVersion)
        val introduce = ConsumerMessage.Introduce(introduction = introduction)
        outgoing.trySend(codec.encodeFirstFrame(introduce = introduce))
    }

    override suspend fun send(frame: ByteArray) {
        val arrived = timeSource.markNow()
        clientWork.measured { answer(frame = frame, arrived = arrived) }
    }

    private fun answer(frame: ByteArray, arrived: ComparableTimeMark) {
        val message = try {
            codec.decodeProducerMessage(frame = frame)
        } catch (error: MessageDecodingException) {
            report(problem = "got a frame it cannot read: ${error.message}")
            return
        }
        when (message) {
            is ProducerMessage.Answered -> receive(answer = message.answer)
            is ProducerMessage.Screen -> receive(screen = message, arrived = arrived)
            is ProducerMessage.ScreenUnavailable ->
                report(problem = "was told that screen '${message.screen}' is unavailable: ${message.reason}")
        }
    }

    override fun close() {
        outgoing.close()
    }

    private fun receive(answer: Answer) {
        when (answer) {
            is Answer.Accepted -> open()
            is Answer.Refused -> report(problem = "was refused: ${answer.kind}")
        }
    }

    private fun open() {
        val request = ConsumerMessage.OpenScreen(screen = screen.label, viewport = loadViewport)
        outgoing.trySend(codec.encode(message = request))
    }

    private fun receive(screen: ProducerMessage.Screen, arrived: ComparableTimeMark) {
        if (screen.pending) {
            report(problem = "got a screen that waits for component sizes")
            return
        }
        val texts = screen.content.root.texts()
        val wrong = wrongText(texts = texts)
        if (wrong != null) {
            report(problem = wrong)
            return
        }
        val applied = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = true)
        outgoing.trySend(codec.encode(message = applied))
        val shown = ShownScreen(revision = screen.revision, texts = texts, arrived = arrived)
        listener.onScreen(client = this, shown = shown)
    }

    private fun wrongText(texts: List<String>): String? {
        val expected = expectedTexts(count = texts.firstNotNullOfOrNull(String::shownCount) ?: 0)
        if (texts == expected) return null
        val stranger = texts.firstOrNull { it !in expected }
        return if (stranger != null) {
            "got a text that is not its own: '$stranger'"
        } else {
            "got ${texts.size} texts that are not the ${expected.size} of its screen, in their order"
        }
    }

    private fun expectedTexts(count: Int): List<String> = when (screen) {
        LoadScreen.Rows -> rowsScreenTexts(number = number, count = count)
        LoadScreen.Empty -> emptyList()
    }

    private fun report(problem: String) {
        listener.onProblem(client = this, problem = "session $number $problem")
    }
}
