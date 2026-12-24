package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.flow.MutableSharedFlow

private const val FIRST = 7
private const val SECOND = 9
private const val UNKNOWN = 8
private const val SIZE = 10f

class SwitchesTest {
    private val time = TestTimeSource()
    private val events = MutableSharedFlow<ProducerEvent>(replay = 2)
    private val switches = Switches(budget = TriggerBudget(perSecond = 1, timeSource = time), events = events)
    private val screen = FakeSwitchableScreen()

    @Test
    fun `given held switches of two switchers, when the window starts, then both apply for one unit`() {
        // Arrange
        switches.sending(frame = frameOf(switcher(id = FIRST), switcher(id = SECOND)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = FIRST, variant = 2)
        switch(switcher = SECOND, variant = 1)
        time += 1.seconds

        // Act
        switches.applyDue(screen = screen)

        // Assert
        assertEquals(expected = listOf(FIRST to 1, FIRST to 2, SECOND to 1), actual = screen.selected)
    }

    @Test
    fun `given a held value, when a newer one of the same switcher passes, then the old one never applies`() {
        // Arrange
        switches.sending(frame = frameOf(switcher(id = FIRST)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = FIRST, variant = 2)
        time += 1.seconds

        // Act
        switch(switcher = FIRST, variant = 0)
        time += 1.seconds
        switches.applyDue(screen = screen)

        // Assert
        assertEquals(expected = listOf(FIRST to 1, FIRST to 0), actual = screen.selected)
    }

    @Test
    fun `given a held value, when the next frame has no such switcher, then it is forgotten`() {
        // Arrange
        switches.sending(frame = frameOf(switcher(id = FIRST), switcher(id = SECOND)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = SECOND, variant = 1)

        // Act
        switches.sending(frame = frameOf(switcher(id = FIRST)))
        time += 1.seconds
        switches.applyDue(screen = screen)

        // Assert
        assertEquals(expected = listOf(FIRST to 1), actual = screen.selected)
    }

    @Test
    fun `given a held value, when the screen is cleared, then it is never applied`() {
        // Arrange
        switches.sending(frame = frameOf(switcher(id = FIRST)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = FIRST, variant = 2)

        // Act
        switches.clear()
        time += 1.seconds
        switches.applyDue(screen = screen)

        // Assert
        assertEquals(expected = listOf(FIRST to 1), actual = screen.selected)
    }

    @Test
    fun `given a switcher inside a variant, when one is switched, then it is applied`() {
        // Arrange
        val inner = switcher(id = SECOND)
        val outer = switcher(id = FIRST, inFirstVariant = listOf(inner))
        switches.sending(frame = frameOf(outer))

        // Act
        switch(switcher = SECOND, variant = 2)

        // Assert
        assertEquals(expected = listOf(SECOND to 2), actual = screen.selected)
    }

    @Test
    fun `given no unit left, when a switch for an unknown switcher arrives, then nothing is reported`() {
        // Arrange
        switches.sending(frame = frameOf(switcher(id = FIRST)))
        switch(switcher = FIRST, variant = 1)

        // Act
        switch(switcher = UNKNOWN, variant = 1)

        // Assert
        assertEquals(expected = emptyList(), actual = events.replayCache)
    }

    private fun switch(switcher: Int, variant: Int) =
        switches.receive(screen = screen, message = ConsumerMessage.Switched(switcher = switcher, variant = variant))

    private fun switcher(id: Int, inFirstVariant: List<DocumentNode> = emptyList()) = DocumentNode.Switcher(
        id = id, x = 0f, y = 0f, width = SIZE, height = SIZE,
        selected = 0, largestWidth = SIZE, largestHeight = SIZE,
        variants = listOf(inFirstVariant, emptyList(), emptyList()),
    )

    private fun frameOf(vararg nodes: DocumentNode): ScreenFrame.Sent {
        val root = DocumentNode.Box(id = 1, x = 0f, y = 0f, width = SIZE, height = SIZE, children = nodes.toList())
        return ScreenFrame.Sent(revision = 1, document = ScreenDocument(root = root), pending = false, fontVersion = null)
    }

    private class FakeSwitchableScreen : SwitchableScreen {
        override val name = HOME
        val selected = mutableListOf<Pair<Int, Int>>()

        override fun select(switcher: Int, variant: Int) {
            selected.add(element = switcher to variant)
        }
    }
}
