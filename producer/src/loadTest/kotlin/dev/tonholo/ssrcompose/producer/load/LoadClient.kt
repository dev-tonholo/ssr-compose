package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.FakeDeviceDocuments
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.memory.LARGE_SCREEN_ROWS
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource

/** One fake app. It answers the producer inside [send]. */
internal class LoadClient(
    val number: Int,
    private val screen: LoadScreen,
    private val listener: ClientListener,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    private val answer: UpdateAnswer? = null,
) : Connection {
    private val outgoing = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    private val documents: FakeDeviceDocuments? = if (answer == null) FakeDeviceDocuments() else null
    private var hasFirstScreen: Boolean = false

    override val incoming: Flow<ByteArray> = outgoing.receiveAsFlow()

    fun introduce() {
        val introduction = loadIntroduction(number = number, contractVersion = CODEC.contractVersion)
        val introduce = ConsumerMessage.Introduce(introduction = introduction)
        outgoing.trySend(CODEC.encodeFirstFrame(introduce = introduce))
    }

    override suspend fun send(frame: ByteArray) {
        val arrived = timeSource.markNow()
        val message = try {
            CODEC.decodeProducerMessage(frame = frame)
        } catch (error: MessageDecodingException) {
            report(problem = "got a frame it cannot read: ${error.message}")
            return
        }
        when (message) {
            is ProducerMessage.Answered -> receive(answer = message.answer)
            is ProducerMessage.Screen if answer != null -> receiveNoDocument(screen = message, arrived = arrived)
            is ProducerMessage.ScreenPatch if answer != null ->
                receiveNoDocument(revision = message.revision, arrived = arrived)
            is ProducerMessage.Screen ->
                receive(screen = checkNotNull(documents).received(screen = message), arrived = arrived)
            is ProducerMessage.ScreenPatch ->
                receive(screen = checkNotNull(documents).received(patch = message), arrived = arrived)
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
        outgoing.trySend(CODEC.encode(message = request))
    }

    private fun receiveNoDocument(screen: ProducerMessage.Screen, arrived: ComparableTimeMark) {
        if (screen.pending) {
            report(problem = "got a screen that waits for component sizes")
            return
        }
        receiveNoDocument(revision = screen.revision, arrived = arrived)
    }

    private fun receiveNoDocument(revision: Long, arrived: ComparableTimeMark) {
        val shown = answerFor(isFirst = !hasFirstScreen, answer = answer)
        hasFirstScreen = true
        if (shown != null) {
            val applied = ConsumerMessage.ScreenApplied(revision = revision, shown = shown)
            outgoing.trySend(CODEC.encode(message = applied))
        }
        val screen = ShownScreen(revision = revision, texts = emptyList(), arrived = arrived)
        listener.onScreen(client = this, shown = screen)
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
        checkNotNull(documents).answered(revision = screen.revision, isShown = true)
        val applied = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = true)
        outgoing.trySend(CODEC.encode(message = applied))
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
        LoadScreen.Rows1000 -> rowsScreenTexts(number = number, count = count, rows = LARGE_SCREEN_ROWS)
        LoadScreen.Empty -> emptyList()
    }

    private fun report(problem: String) {
        listener.onProblem(client = this, problem = "session $number $problem")
    }
}

private fun answerFor(isFirst: Boolean, answer: UpdateAnswer?): Boolean? = when {
    isFirst -> true
    answer == UpdateAnswer.Shown -> true
    answer == UpdateAnswer.Declined -> false
    else -> null
}
