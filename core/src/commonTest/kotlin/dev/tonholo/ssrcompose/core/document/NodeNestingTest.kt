package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.test.Test
import kotlin.test.assertEquals

private const val FEWEST_BOXES = 50
private const val MOST_BOXES = 62
private const val INSERTED = 3

/** The codec is what counts the levels of a frame, so a patch fits exactly when the whole screen can be read. */
class NodeNestingTest {
    private val depths = (FEWEST_BOXES..MOST_BOXES).flatMap { boxes -> listOf(boxes to false, boxes to true) }

    private val black = DocumentColor(argb = 0xFF000000u)

    private val values = listOf(
        DataValue.Text(value = "a"),
        DataValue.WholeNumber(value = 1L),
        DataValue.DecimalNumber(value = 1.5),
        DataValue.Flag(value = true),
        DataValue.Choice(entry = "a"),
        DataValue.Bytes(value = byteArrayOf(1)),
        DataValue.None,
        DataValue.ListValue(items = emptyList()),
        DataValue.ListValue(items = listOf(DataValue.None)),
        DataValue.ListValue(items = listOf(DataValue.Flag(value = true), DataValue.ListValue(items = emptyList()))),
    )

    private fun decorated(decoration: Decoration) = box(id = INSERTED).copy(decoration = decoration)

    private val shapes: List<DocumentNode> = listOf(
        box(id = INSERTED),
        box(id = INSERTED, children = listOf(box(id = 4))),
        decorated(decoration = Decoration()),
        decorated(decoration = Decoration(background = black)),
        decorated(decoration = Decoration(border = Decoration.Border(width = 1f, color = black))),
        decorated(
            decoration = Decoration(
                shape = Decoration.Shape.Rounded(topStart = 1f, topEnd = 1f, bottomEnd = 1f, bottomStart = 1f),
            ),
        ),
        box(id = INSERTED).copy(click = Click.Remote(action = ActionId(value = "a"), role = NodeRole.Button)),
        box(id = INSERTED).copy(semantics = NodeSemantics()),
        box(
            id = INSERTED,
            children = listOf(
                switcher(id = 4, variants = listOf(emptyList(), emptyList())),
                text(id = 5, click = Click.Local(switcher = 4, variant = 1)),
            ),
        ),
        text(id = INSERTED),
        text(id = INSERTED).copy(semantics = NodeSemantics(heading = true)),
        scroll(id = INSERTED),
        scroll(id = INSERTED, children = listOf(box(id = 4))),
        switcher(id = INSERTED, variants = listOf(emptyList(), emptyList())),
        switcher(id = INSERTED, variants = listOf(emptyList(), listOf(box(id = 4)))),
        component(id = INSERTED),
        component(id = INSERTED).copy(callbacks = mapOf("onClick" to ActionId(value = "a"))),
        component(id = INSERTED, slots = mapOf("content" to slot())),
        component(
            id = INSERTED,
            slots = mapOf("content" to slot().copy(space = SlotSpace(maxWidth = 1f, maxHeight = null))),
        ),
        component(id = INSERTED, slots = mapOf("content" to slot(nodes = listOf(box(id = 4))))),
    ) + values.map { value -> component(id = INSERTED).copy(values = mapOf("value" to value)) }

    private fun fits(base: ScreenDocument, patch: DocumentPatch): Boolean = try {
        base.patched(patch = patch)
        true
    } catch (_: PatchDoesNotFitException) {
        false
    }

    @Test
    fun `given each kind of node at each depth, when inserted, then it fits when the whole screen can be read`() {
        // Arrange
        val cases = shapes.flatMap { shape -> depths.map { depth -> shape to depth } }
        val readable = cases.map { [shape, depth] ->
            val holder = box(id = HOLDER_ID, children = listOf(shape))
            wholeScreenReads(
                document = holderDocument(boxes = depth.first, underSwitcher = depth.second, holder = holder),
            )
        }

        // Act
        val fitting = cases.map { [shape, depth] ->
            val base = holderDocument(boxes = depth.first, underSwitcher = depth.second)
            fits(base = base, patch = inserting(parent = HOLDER_ID, shape))
        }

        // Assert
        assertEquals(expected = setOf(true, false), actual = readable.toSet())
        assertEquals(expected = readable, actual = fitting)
    }

    @Test
    fun `given each value at each depth, when nodes gives it, then it fits when the whole screen can be read`() {
        // Arrange
        val card = component(id = HOLDER_ID, slots = mapOf("content" to slot()))
        val bare = component(id = HOLDER_ID)
        val changed = values.map { value -> card to card.copy(values = mapOf("value" to value)) } +
            values.map { value -> bare to bare.copy(values = mapOf("value" to value)) } +
            (bare to card)
        val cases = changed.flatMap { change -> depths.map { depth -> change to depth } }
        val readable = cases.map { [change, depth] ->
            wholeScreenReads(
                document = holderDocument(boxes = depth.first, underSwitcher = depth.second, holder = change.second),
            )
        }

        // Act
        val fitting = cases.map { [change, depth] ->
            val base = holderDocument(boxes = depth.first, underSwitcher = depth.second, holder = change.first)
            val bare = change.second.copy(slots = emptied(card = change.second))
            fits(base = base, patch = DocumentPatch(nodes = listOf(bare)))
        }

        // Assert
        assertEquals(expected = setOf(true, false), actual = readable.toSet())
        assertEquals(expected = readable, actual = fitting)
    }

    private fun emptied(card: DocumentNode.Component) =
        card.slots.mapValues { [_, content] -> content.copy(nodes = emptyList()) }
}
