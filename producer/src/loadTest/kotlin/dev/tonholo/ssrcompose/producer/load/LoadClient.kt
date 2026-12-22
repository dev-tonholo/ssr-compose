package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.memory.SCREEN_ROWS
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** One fake app. It answers the producer inside [send]. */
internal class LoadClient(
    val number: Int,
    private val screen: LoadScreen,
    private val listener: ClientListener,
) : Connection {
    private val codec = MessageCodec.json()
    private val outgoing = Channel<ByteArray>(capacity = Channel.UNLIMITED)

    override val incoming: Flow<ByteArray> = outgoing.receiveAsFlow()

    fun introduce() {
        val introduction = loadIntroduction(number = number, contractVersion = codec.contractVersion)
        val introduce = ConsumerMessage.Introduce(introduction = introduction)
        outgoing.trySend(codec.encodeFirstFrame(introduce = introduce))
    }

    override suspend fun send(frame: ByteArray) {
        val message = try {
            codec.decodeProducerMessage(frame = frame)
        } catch (error: MessageDecodingException) {
            report(problem = "got a frame it cannot read: ${error.message}")
            return
        }
        when (message) {
            is ProducerMessage.Answered -> receive(answer = message.answer)
            is ProducerMessage.Screen -> receive(screen = message)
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

    private fun receive(screen: ProducerMessage.Screen) {
        if (screen.pending) {
            report(problem = "got a screen that waits for component sizes")
            return
        }
        val texts = screen.content.root.texts()
        val wrong = wrongRow(texts = texts)
        if (wrong != null) {
            report(problem = wrong)
            return
        }
        val applied = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = true)
        outgoing.trySend(codec.encode(message = applied))
        listener.onScreen(client = this, shown = ShownScreen(revision = screen.revision, texts = texts))
    }

    private fun wrongRow(texts: List<String>): String? {
        val rows = texts.filter { it.startsWith(ROW_TEXT_START) }
        val expected = List(size = expectedRows()) { row -> rowText(row = row, number = number) }
        if (rows == expected) return null
        val stranger = rows.firstOrNull { it !in expected }
        return if (stranger != null) {
            "got a row that is not its own: '$stranger'"
        } else {
            "got ${rows.size} rows of its own, not ${expected.size}"
        }
    }

    private fun expectedRows(): Int = when (screen) {
        LoadScreen.Rows -> SCREEN_ROWS
        LoadScreen.Empty -> 0
    }

    private fun report(problem: String) {
        listener.onProblem(client = this, problem = "session $number $problem")
    }
}
