package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.Places
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.Splice
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.testing.RandomDocuments
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead
import dev.tonholo.ssrcompose.producer.testing.READ_DENSITY
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.readWithNoReports
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import java.lang.reflect.Modifier as JavaModifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PAIR_SEEDS = 500
private const val OTHER_SEED_OFFSET = 10_000
private const val FEWEST_PATCHED_PAIRS = 100

private const val ROOT_ID = 1
private const val SCROLL_ID = 2
private const val FIRST_ROW_ID = 10
private const val NEW_ROW_ID = 20_000
private const val SIDE = 400f
private const val ROW_HEIGHT = 9f
private const val MANY_ROWS = 1_000
private const val HUGE_ROWS = 10_000
private const val READS_PER_ROW = 10
private const val REAL_ROWS = 20

class DocumentDiffTest {
    @Test
    fun `given two random documents, when compared and applied, then the second one results`() {
        // Arrange
        val pairs = (0 until PAIR_SEEDS).flatMap { seed ->
            val random = RandomDocuments(seed = seed)
            val base = random.document()
            val unrelated = RandomDocuments(seed = seed + OTHER_SEED_OFFSET).document()
            listOf(base to random.changed(base = base).result, base to unrelated)
        }

        // Act
        val applied = pairs.mapNotNull { [base, next] ->
            changesBetween(base = base, next = next)?.let { patch -> next to base.withPatch(patch = patch) }
        }

        // Assert
        assertTrue(actual = applied.size >= FEWEST_PATCHED_PAIRS, message = "Only ${applied.size} pairs had a patch")
        applied.forEach { [next, result] ->
            assertEquals(expected = next, actual = result)
            assertEquals(expected = slotOrders(document = next), actual = slotOrders(document = result))
        }
    }

    @Test
    fun `given a change in each field of each kind of node, when compared, then the patch holds it`() {
        // Arrange
        val changes = fieldChanges()
        val unchangedFields = changes.flatMap { [old, changed] ->
            val fields = fieldNames(node = old)
            (fields - changed.keys).map { "${old.javaClass.simpleName}.$it" }
        }
        assertEquals(expected = emptyList(), actual = unchangedFields, message = "Give each field a change")

        changes.forEach { [old, changed] ->
            changed.forEach { [field, new] ->
                val base = among(node = old)
                val next = among(node = new)

                // Act
                val patch = changesBetween(base = base, next = next)

                // Assert
                val what = "${old.javaClass.simpleName}.$field"
                assertNotNull(actual = patch, message = what)
                assertEquals(expected = next, actual = base.withPatch(patch = patch), message = what)
            }
        }
    }

    @Test
    fun `given 1,000 rows and one more on top, when compared, then only that row and the scroll are written`() {
        // Arrange
        val rows = rows(count = MANY_ROWS)
        val added = row(id = NEW_ROW_ID)
        val base = scrollScreen(rows = rows)
        val next = scrollScreen(rows = stacked(rows = listOf(added) + rows))

        // Act
        val patch = assertNotNull(actual = changesBetween(base = base, next = next))

        // Assert
        assertEquals(expected = listOf(SCROLL_ID), actual = patch.nodes.map { it.id })
        assertEquals(expected = listOf(NEW_ROW_ID), actual = insertedIds(patch = patch))
    }

    @Test
    fun `given the first row at the end, when compared, then one row is written`() {
        // Arrange
        val rows = rows(count = MANY_ROWS)
        val base = scrollScreen(rows = rows)
        val next = scrollScreen(rows = stacked(rows = rows.drop(n = 1) + rows.first()))

        // Act
        val patch = assertNotNull(actual = changesBetween(base = base, next = next))

        // Assert
        assertEquals(expected = emptyList(), actual = patch.nodes)
        assertEquals(expected = listOf(FIRST_ROW_ID), actual = insertedIds(patch = patch))
    }

    @Test
    fun `given a list where rows 3 and 900 are new, when compared, then two rows are written`() {
        // Arrange
        val rows = rows(count = MANY_ROWS)
        val changed = rows.toMutableList()
        changed[3] = row(id = NEW_ROW_ID)
        changed[900] = row(id = NEW_ROW_ID + 1)
        val base = scrollScreen(rows = rows)
        val next = scrollScreen(rows = changed)

        // Act
        val patch = assertNotNull(actual = changesBetween(base = base, next = next))

        // Assert
        assertEquals(expected = emptyList(), actual = patch.nodes)
        assertEquals(expected = listOf(NEW_ROW_ID, NEW_ROW_ID + 1), actual = insertedIds(patch = patch))
    }

    @Test
    fun `given a row that only moved, when compared, then it is in places and not in nodes`() {
        // Arrange
        val rows = rows(count = 3)
        val base = scrollScreen(rows = rows)
        val moved = rows[1].copy(y = rows[1].y + 1f)
        val next = scrollScreen(rows = listOf(rows[0], moved, rows[2]))

        // Act
        val patch = changesBetween(base = base, next = next)

        // Assert
        val places = Places(from = 1, y = listOf(moved.y))
        val expected = DocumentPatch(lists = listOf(ChildListPatch(parent = SCROLL_ID, places = listOf(places))))
        assertEquals(expected = expected, actual = patch)
    }

    @Test
    fun `given more changed nodes than allowed, when compared, then there is no patch`() {
        // Arrange
        val rows = rows(count = 8)
        val base = scrollScreen(rows = rows)
        val half = scrollScreen(rows = rows.mapIndexed { index, row -> if (index < 5) row.retitled() else row })
        val more = scrollScreen(rows = rows.mapIndexed { index, row -> if (index < 6) row.retitled() else row })

        // Act
        val atTheLimit = changesBetween(base = base, next = half)
        val overTheLimit = changesBetween(base = base, next = more)

        // Assert
        assertNotNull(actual = atTheLimit)
        assertNull(actual = overTheLimit)
    }

    @Test
    fun `given real rows with a key, when one is added on top, then the patch is small`() {
        // Arrange
        val items = mutableStateOf((1..REAL_ROWS).toList())
        val spec = SceneSpec(density = Density(density = READ_DENSITY))
        val [base, next] = openTestScene(
            spec = spec,
            content = {
                Column(modifier = Modifier.verticalScroll(state = rememberScrollState())) {
                    items.value.forEach { item ->
                        key(item) { ScaledBasicText(text = "Row $item", style = robotoStyle(sizeSp = 14)) }
                    }
                }
            },
        ).use { scene ->
            scene.render()
            val before = assertIs<ScreenRead.Document>(value = scene.readWithNoReports()).document
            items.value = listOf(0) + items.value
            Snapshot.sendApplyNotifications()
            scene.render()
            before to assertIs<ScreenRead.Document>(value = scene.readWithNoReports()).document
        }

        // Act
        val patch = assertNotNull(actual = changesBetween(base = base, next = next))

        // Assert
        val inserted = patch.lists.flatMap { it.splices }.flatMap { it.insert }
        assertEquals(expected = listOf("Row 0"), actual = inserted.map { assertIs<DocumentNode.Text>(it).text })
        assertEquals(expected = listOf(true), actual = patch.nodes.map { it is DocumentNode.Scroll })
        assertEquals(expected = next, actual = base.withPatch(patch = patch))
    }

    @Test
    fun `given a text change and two slots that change places, when applied, then the slots are in the new order`() {
        // Arrange
        val header = slot(node = row(id = FIRST_ROW_ID))
        val footer = slot(node = row(id = FIRST_ROW_ID + 1))
        val base = screen(component().copy(slots = mapOf("header" to header, "footer" to footer)), label())
        val swapped = component().copy(slots = mapOf("footer" to footer, "header" to header))
        val next = screen(swapped, label().retitled())

        // Act
        val patch = assertNotNull(actual = changesBetween(base = base, next = next))
        val result = base.withPatch(patch = patch)

        // Assert
        assertEquals(expected = next, actual = result)
        assertEquals(expected = listOf(listOf("footer", "header")), actual = slotOrders(document = result))
    }

    @Test
    fun `given a first child of another kind with the same id, when compared, then a splice replaces it`() {
        // Arrange
        val rows = rows(count = 3)
        val other = component().copy(id = FIRST_ROW_ID)
        val base = scrollScreen(rows = rows)
        val next = scrollScreen(rows = listOf(other) + rows.drop(n = 1))

        // Act
        val patch = changesBetween(base = base, next = next)

        // Assert
        val splice = Splice(at = 0, remove = 1, insert = listOf(other))
        val expected = DocumentPatch(lists = listOf(ChildListPatch(parent = SCROLL_ID, splices = listOf(splice))))
        assertEquals(expected = expected, actual = patch)
    }

    @Test
    fun `given 10,000 rows, when one text changes or the order reverses, then no child is searched for`() {
        // Arrange
        val rows = rows(count = HUGE_ROWS)
        val retitled = rows.toMutableList()
        retitled[HUGE_ROWS / 2] = rows[HUGE_ROWS / 2].retitled()
        val reads = ReadCount()
        val base = scrollScreen(rows = CountedList(items = rows, reads = reads))
        val changedText = scrollScreen(rows = CountedList(items = retitled, reads = reads))
        val reversed = scrollScreen(rows = CountedList(items = rows.asReversed(), reads = reads))

        // Act
        reads.value = 0
        val small = changesBetween(base = base, next = changedText)
        val readsForOneText = reads.value
        reads.value = 0
        val none = changesBetween(base = base, next = reversed)
        val readsForReversed = reads.value

        // Assert
        assertEquals(expected = DocumentPatch(nodes = listOf(retitled[HUGE_ROWS / 2])), actual = small)
        assertNull(actual = none)
        assertTrue(actual = readsForOneText <= READS_PER_ROW * HUGE_ROWS, message = "$readsForOneText reads")
        assertTrue(actual = readsForReversed <= READS_PER_ROW * HUGE_ROWS, message = "$readsForReversed reads")
    }
}

private class ReadCount(var value: Int = 0)

private class CountedList<T>(private val items: List<T>, private val reads: ReadCount) : AbstractList<T>() {
    override val size: Int get() = items.size

    override fun get(index: Int): T {
        reads.value++
        return items[index]
    }
}

private fun row(id: Int, position: Int = 0) = DocumentNode.Text(
    id = id,
    x = 0f,
    y = position * ROW_HEIGHT,
    width = SIDE,
    height = ROW_HEIGHT,
    text = "Row $id",
    style = TextStyleSpec(size = 14f, weight = 400, color = DocumentColor(argb = 0xFF000000u)),
)

private fun rows(count: Int): List<DocumentNode.Text> =
    List(size = count) { row(id = FIRST_ROW_ID + it, position = it) }

private fun stacked(rows: List<DocumentNode.Text>): List<DocumentNode.Text> =
    rows.mapIndexed { position, row -> row.copy(y = position * ROW_HEIGHT) }

private fun DocumentNode.Text.retitled(): DocumentNode.Text = copy(text = "$text!")

private fun label() = row(id = FIRST_ROW_ID + 2)

private fun screen(vararg children: DocumentNode) = ScreenDocument(
    root = DocumentNode.Box(id = ROOT_ID, x = 0f, y = 0f, width = SIDE, height = SIDE, children = children.toList()),
)

private fun scrollScreen(rows: List<DocumentNode>): ScreenDocument = screen(
    DocumentNode.Scroll(
        id = SCROLL_ID,
        x = 0f,
        y = 0f,
        width = SIDE,
        height = SIDE,
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentWidth = SIDE,
        contentHeight = rows.size * ROW_HEIGHT,
        children = rows,
    ),
)

private fun component() = DocumentNode.Component(
    id = 3,
    x = 0f,
    y = 0f,
    width = 100f,
    height = 40f,
    maxWidth = 200f,
    maxHeight = 200f,
    name = "Card",
)

private fun slot(node: DocumentNode) = SlotContent(width = 100f, height = 20f, nodes = listOf(node))

/** The node with enough unchanged nodes beside it that a patch of it stays under the limit. */
private fun among(node: DocumentNode): ScreenDocument =
    screen(*(listOf(node) + List(size = 20) { row(id = 100 + it, position = it) }).toTypedArray())

private fun fieldNames(node: DocumentNode): Set<String> = node.javaClass.declaredFields
    .filterNot { JavaModifier.isStatic(it.modifiers) }
    .map { it.name }
    .toSet()

private fun fieldChanges(): List<Pair<DocumentNode, Map<String, DocumentNode>>> =
    listOf(boxChanges(), textChanges(), scrollChanges(), switcherChanges(), componentChanges())

private fun boxChanges(): Pair<DocumentNode, Map<String, DocumentNode>> {
    val box = DocumentNode.Box(id = 3, x = 0f, y = 0f, width = 100f, height = 40f)
    return box to mapOf(
        "id" to box.copy(id = 4),
        "x" to box.copy(x = 1f),
        "y" to box.copy(y = 1f),
        "width" to box.copy(width = 101f),
        "height" to box.copy(height = 41f),
        "decoration" to box.copy(decoration = Decoration(background = DocumentColor(argb = 0xFF000000u))),
        "click" to box.copy(click = Click.Remote(action = ActionId(value = "tap"))),
        "semantics" to box.copy(semantics = NodeSemantics(description = "box")),
        "children" to box.copy(children = listOf(row(id = FIRST_ROW_ID))),
    )
}

private fun textChanges(): Pair<DocumentNode, Map<String, DocumentNode>> {
    val text = row(id = 3)
    return text to mapOf(
        "id" to text.copy(id = 4),
        "x" to text.copy(x = 1f),
        "y" to text.copy(y = 1f),
        "width" to text.copy(width = 101f),
        "height" to text.copy(height = 41f),
        "text" to text.copy(text = "other"),
        "style" to text.copy(style = text.style.copy(size = 15f)),
        "maxLines" to text.copy(maxLines = 2),
        "overflow" to text.copy(overflow = DocumentNode.Text.Overflow.Ellipsis),
        "click" to text.copy(click = Click.Remote(action = ActionId(value = "tap"))),
        "semantics" to text.copy(semantics = NodeSemantics(description = "text")),
    )
}

private fun scrollChanges(): Pair<DocumentNode, Map<String, DocumentNode>> {
    val scroll = DocumentNode.Scroll(
        id = 3,
        x = 0f,
        y = 0f,
        width = 100f,
        height = 40f,
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentWidth = 100f,
        contentHeight = 80f,
    )
    return scroll to mapOf(
        "id" to scroll.copy(id = 4),
        "x" to scroll.copy(x = 1f),
        "y" to scroll.copy(y = 1f),
        "width" to scroll.copy(width = 101f),
        "height" to scroll.copy(height = 41f),
        "orientation" to scroll.copy(orientation = DocumentNode.Scroll.Orientation.Horizontal),
        "contentWidth" to scroll.copy(contentWidth = 101f),
        "contentHeight" to scroll.copy(contentHeight = 81f),
        "children" to scroll.copy(children = listOf(row(id = FIRST_ROW_ID))),
    )
}

private fun switcherChanges(): Pair<DocumentNode, Map<String, DocumentNode>> {
    val switcher = DocumentNode.Switcher(
        id = 3,
        x = 0f,
        y = 0f,
        width = 100f,
        height = 40f,
        selected = 0,
        largestWidth = SIDE,
        largestHeight = SIDE,
        variants = listOf(emptyList(), emptyList()),
    )
    return switcher to mapOf(
        "id" to switcher.copy(id = 4),
        "x" to switcher.copy(x = 1f),
        "y" to switcher.copy(y = 1f),
        "width" to switcher.copy(width = 101f),
        "height" to switcher.copy(height = 41f),
        "selected" to switcher.copy(selected = 1),
        "largestWidth" to switcher.copy(largestWidth = SIDE + 1f),
        "largestHeight" to switcher.copy(largestHeight = SIDE + 1f),
        "variants" to switcher.copy(variants = listOf(emptyList(), listOf(row(id = FIRST_ROW_ID)), emptyList())),
    )
}

private fun componentChanges(): Pair<DocumentNode, Map<String, DocumentNode>> {
    val component = component()
    return component to mapOf(
        "id" to component.copy(id = 4),
        "x" to component.copy(x = 1f),
        "y" to component.copy(y = 1f),
        "width" to component.copy(width = 101f),
        "height" to component.copy(height = 41f),
        "maxWidth" to component.copy(maxWidth = null),
        "maxHeight" to component.copy(maxHeight = null),
        "name" to component.copy(name = "Other"),
        "values" to component.copy(values = mapOf("count" to DataValue.WholeNumber(value = 1L))),
        "callbacks" to component.copy(callbacks = mapOf("onClick" to ActionId(value = "tap"))),
        "slots" to component.copy(slots = mapOf("content" to slot(node = row(id = FIRST_ROW_ID)))),
        "minWidth" to component.copy(minWidth = 1f),
        "minHeight" to component.copy(minHeight = 1f),
        "measured" to component.copy(measured = false),
    )
}

private fun ScreenDocument.withPatch(patch: DocumentPatch): ScreenDocument =
    IndexedDocument.of(document = this).patched(patch = patch).indexed.document

private fun insertedIds(patch: DocumentPatch): List<Int> =
    patch.lists.flatMap { it.splices }.flatMap { it.insert }.map { it.id }

private fun slotOrders(document: ScreenDocument): List<List<String>> {
    val orders = mutableListOf<List<String>>()
    val pending = ArrayDeque<DocumentNode>(elements = listOf(document.root))
    while (pending.isNotEmpty()) {
        when (val node = pending.removeFirst()) {
            is DocumentNode.Box -> pending.addAll(elements = node.children)
            is DocumentNode.Scroll -> pending.addAll(elements = node.children)
            is DocumentNode.Switcher -> node.variants.forEach(pending::addAll)
            is DocumentNode.Component -> {
                orders += node.slots.keys.toList()
                node.slots.values.forEach { pending.addAll(elements = it.nodes) }
            }
            is DocumentNode.Text -> Unit
        }
    }
    return orders
}
