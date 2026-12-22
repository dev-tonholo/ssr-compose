package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.internal.Revisions
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput
import dev.tonholo.ssrcompose.producer.internal.reader.ReadComponent
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val SIDE = 10f
private const val CARD = "Card"
private const val CARD_ID = 1
private const val CARD_LEVEL = 1
private val VERSION = FontBundleVersion(value = "1")

class FrameNumberingFontVersionTest {
    @Test
    fun `given a shown pending frame of version 1, when the same document is read again, then no frame is sent`() {
        // Arrange
        val numbering = FrameNumbering(revisions = Revisions(), records = ComponentRecords())
        val root = DocumentNode.Box(id = 0, x = 0f, y = 0f, width = SIDE, height = SIDE, children = emptyList())
        val document = ScreenDocument(root = root)
        val pendingRead = ScreenRead.Document(document = document, components = listOf(unmeasuredComponent()))
        val pending = assertIs<ScreenFrame.Sent>(
            value = numbering.frameToSend(read = pendingRead, fontVersion = VERSION),
        )
        assertEquals(expected = true, actual = pending.pending)
        numbering.deviceShowed(revision = pending.revision)

        // Act
        val settledRead = ScreenRead.Document(document = document, components = emptyList())
        val actual = numbering.frameToSend(read = settledRead, fontVersion = VERSION)

        // Assert
        assertNull(actual = actual)
    }

    private fun unmeasuredComponent(): ReadComponent = ReadComponent(
        id = CARD_ID,
        input = ComponentInput(
            name = CARD,
            values = emptyMap(),
            callbacks = emptyMap(),
            minWidth = 0f,
            maxWidth = SIDE,
            minHeight = 0f,
            maxHeight = SIDE,
            slots = emptyMap(),
            measuringContext = 0L,
        ),
        hole = ComponentHole(),
        level = CARD_LEVEL,
        inUnspacedSlot = false,
    )
}
