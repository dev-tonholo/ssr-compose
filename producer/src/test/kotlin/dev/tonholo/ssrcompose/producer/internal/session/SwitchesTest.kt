package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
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
    fun `given held switches of two switchers, when the window starts, then both apply at once for one unit`() {
        // Arrange
        switches.sending(document = documentOf(switcher(id = FIRST), switcher(id = SECOND)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = FIRST, variant = 2)
        switch(switcher = SECOND, variant = 1)
        time += 1.seconds

        // Act
        switches.applyDue(screen = screen)
        switch(switcher = FIRST, variant = 0)

        // Assert
        val batches = listOf(mapOf(FIRST to 1), mapOf(FIRST to 2, SECOND to 1))
        assertEquals(expected = batches, actual = screen.selected)
    }

    @Test
    fun `given a held value, when a newer one of the same switcher passes, then the old one never applies`() {
        // Arrange
        switches.sending(document = documentOf(switcher(id = FIRST)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = FIRST, variant = 2)
        time += 1.seconds

        // Act
        switch(switcher = FIRST, variant = 0)
        time += 1.seconds
        switches.applyDue(screen = screen)

        // Assert
        assertEquals(expected = listOf(mapOf(FIRST to 1), mapOf(FIRST to 0)), actual = screen.selected)
    }

    @Test
    fun `given a held value, when the next frame has no such switcher, then it is forgotten`() {
        // Arrange
        switches.sending(document = documentOf(switcher(id = FIRST), switcher(id = SECOND)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = SECOND, variant = 1)

        // Act
        switches.sending(document = documentOf(switcher(id = FIRST)))
        time += 1.seconds
        switches.applyDue(screen = screen)

        // Assert
        assertEquals(expected = listOf(mapOf(FIRST to 1)), actual = screen.selected)
    }

    @Test
    fun `given a held value, when the screen is cleared, then it is never applied`() {
        // Arrange
        switches.sending(document = documentOf(switcher(id = FIRST)))
        switch(switcher = FIRST, variant = 1)
        switch(switcher = FIRST, variant = 2)

        // Act
        switches.clear()
        time += 1.seconds
        switches.applyDue(screen = screen)

        // Assert
        assertEquals(expected = listOf(mapOf(FIRST to 1)), actual = screen.selected)
    }

    @Test
    fun `given a switcher inside a variant, when one is switched, then it is applied`() {
        // Arrange
        val inner = switcher(id = SECOND)
        val outer = switcher(id = FIRST, inFirstVariant = listOf(inner))
        switches.sending(document = documentOf(outer))

        // Act
        switch(switcher = SECOND, variant = 2)

        // Assert
        assertEquals(expected = listOf(mapOf(SECOND to 2)), actual = screen.selected)
    }

    @Test
    fun `given no unit left, when a switch for an unknown switcher arrives, then nothing is reported`() {
        // Arrange
        switches.sending(document = documentOf(switcher(id = FIRST)))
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

    private fun documentOf(vararg nodes: DocumentNode): IndexedDocument {
        val root = DocumentNode.Box(id = 1, x = 0f, y = 0f, width = SIZE, height = SIZE, children = nodes.toList())
        return IndexedDocument.of(document = ScreenDocument(root = root))
    }

    private class FakeSwitchableScreen : SwitchableScreen {
        override val name = HOME
        val selected = mutableListOf<Map<Int, Int>>()

        override fun select(variants: Map<Int, Int>) {
            selected.add(element = variants)
        }
    }
}
